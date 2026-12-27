#!/usr/bin/env python3
"""Download the pinned compileOnly integration jars into libs/ (never bundled into mod jars).

Why this exists:
- The mod integrates optionally with JEI, EMI, Jade, WTHIT, CC: Tweaked and Trinkets.
- Their jars are compileOnly: never committed to git, never shaded into the output jars,
  and not required in fabric.mod.json.
- build.gradle already falls back to Modrinth Maven for any jar missing from libs/.
  Use this script to pre-fetch all jars into libs/ (for --offline builds or faster/verified
  downloads), or pass --check to verify an existing libs/ directory.

Examples:
  python tools/fetch-libs.py            # download only missing or hash-mismatched jars
  python tools/fetch-libs.py --check    # verify libs/ without network access
  HTTPS_PROXY=http://127.0.0.1:7890 python tools/fetch-libs.py

Standard library only; respects HTTPS_PROXY / https_proxy environment variables.
"""
import argparse
import concurrent.futures
import hashlib
import http.client
import json
import os
import sys
import threading
import time
import uuid
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

# (project_id, version_id, url_filename, local_filename, sha256, size_in_bytes)
# url_filename is the exact filename on the Modrinth CDN (pf-emi's CDN filename has no "pf-emi-" prefix);
# local_filename is the pinned name saved under libs/ (matching build.gradle's per-jar lookup).
ARTIFACTS = [
    ("nvQzSEkH", "71CTWqdE", "Jade-mc26.3-Fabric-26.3.5.jar", "Jade-mc26.3-Fabric-26.3.5.jar", "4899d6c60afa2af859b3a7e0824d0ef6b404f26458f831e3d877faa36be9af1c", 1092685),
    ("u6dRKJwZ", "E9rh5OqA", "jei-26.3-fabric-31.25.0.136.jar", "jei-26.3-fabric-31.25.0.136.jar", "7665547a829a2a4dc81c642e8b700e8c02e0029d7484853c1313991d112a0cce", 7158502),
    ("7tEfOcA7", "MzGKWwYI", "mezz_config-26.3-fabric-0.7.6.jar", "mezz_config-26.3-fabric-0.7.6.jar", "e2000edde218440568ea913cefda165cbed1c6fe6a799b2ab37f0a31b1196f6a", 390536),
    ("BOHUKqOz", "xqPWqfQf", "mezz_config_gui-26.3-fabric-mc26.3-0.6.6.jar", "mezz_config_gui-26.3-fabric-mc26.3-0.6.6.jar", "b8d0bd95e43a5c419104faf22778b84420a2b09cfd264eca7b8a0858ddbab519", 803415),
    ("TfSvU3a3", "fszSA6dU", "3.0.0+26.3+fabric.jar", "pf-emi-3.0.0+26.3+fabric.jar", "a065fc77be329620aeb11947be7aab3855d1d61dfb2cf9880cbb4d797fd007dd", 1223311),
    ("6AQIaxuO", "egNmrjRn", "wthit-26.3-fabric-21.1.0.jar", "wthit-26.3-fabric-21.1.0.jar", "47ca68892959178bd59cdfbcd7b66be4e292f48292373339bca0398d5505ed89", 921987),
    ("ftdbN0KK", "1Gg68vyY", "badpackets-fabric-0.12.3.jar", "badpackets-fabric-0.12.3.jar", "5fdd802e3cb2120395db47e0730cadb6de0338b4cdf9684ac03e1680df8fd363", 54465),
    ("gu7yAYhd", "6Vr5Iwam", "cc-tweaked-26.3-fabric-1.122.0.jar", "cc-tweaked-26.3-fabric-1.122.0.jar", "bc4ffd94f056985f21098a74a2b1a9841250562671464b9d74e8bf242ba2025f", 3121475),
    ("XaT8sLP6", "lVR1OKgV", "trinkets-4.2.1+26.3.jar", "trinkets-4.2.1+26.3.jar", "ded1231c616a9af0a181238ffe041727101179c8df0c52b3054d4d04403e3033", 663821),
]

USER_AGENT = "mekanism-fabric-port-fetch-libs/1.0 (+https://github.com/QGuo-ovo/mekanism-fabric-26.3)"


def artifact_url(project_id, version_id, url_filename):
    return "https://cdn.modrinth.com/data/{}/versions/{}/{}".format(
        project_id, version_id, urllib.parse.quote(url_filename)
    )


def resolve_official_url(version_id):
    """Fallback lookup via Modrinth version metadata if a hardcoded CDN URL ever 404s."""
    api = "https://api.modrinth.com/v2/version/{}".format(version_id)
    req = urllib.request.Request(api, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            meta = json.load(resp)
    except (urllib.error.URLError, OSError, http.client.HTTPException, TimeoutError, ValueError):
        # Bad JSON or a network error just means "no fallback URL"; the download loop reports the real failure
        return None
    if not isinstance(meta, dict):
        return None
    files = meta.get("files", [])
    if not files:
        return None
    primary = [f for f in files if f.get("primary")]
    return (primary[0] if primary else files[0]).get("url")


def file_ok(path, expected_sha256, expected_size):
    if not path.is_file():
        return False, "missing"
    size = path.stat().st_size
    if size != expected_size:
        return False, "size {} != {}".format(size, expected_size)
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 256), b""):
            h.update(chunk)
    if h.hexdigest() != expected_sha256:
        return False, "sha256 mismatch"
    return True, "ok"


def download_one(artifact, target_dir, retries, timeout):
    project_id, version_id, url_filename, filename, expected_sha256, expected_size = artifact
    target = target_dir / filename
    ok, reason = file_ok(target, expected_sha256, expected_size)
    if ok:
        return True, filename, "already present (sha256 verified)"

    urls = [artifact_url(project_id, version_id, url_filename)]
    # Unique scratch name so two concurrent runs (or leftover files from a crashed run) never clobber each other
    part = target_dir / (filename + ".part.{}.{}.{}".format(os.getpid(), threading.get_ident(), uuid.uuid4().hex[:8]))
    last_error = None
    for attempt in range(1, retries + 1):
        try:
            cur_url = urls[0]
            if attempt >= 3:
                if len(urls) < 2:
                    fallback = resolve_official_url(version_id)
                    if fallback:
                        urls.append(fallback)
                if len(urls) > 1:
                    cur_url = urls[(attempt - 1) % len(urls)]
            req = urllib.request.Request(cur_url, headers={"User-Agent": USER_AGENT})
            h = hashlib.sha256()
            written = 0
            with urllib.request.urlopen(req, timeout=timeout) as resp, part.open("wb") as out:
                while True:
                    chunk = resp.read(1024 * 128)
                    if not chunk:
                        break
                    out.write(chunk)
                    h.update(chunk)
                    written += len(chunk)
                    if written > expected_size:
                        raise IOError("download larger than expected: > {} bytes".format(expected_size))
            if written != expected_size:
                raise IOError("incomplete download: {} != {} bytes".format(written, expected_size))
            if h.hexdigest() != expected_sha256:
                raise IOError("sha256 mismatch after download: {}".format(h.hexdigest()))
            os.replace(str(part), str(target))
            return True, filename, "downloaded {} bytes (sha256 verified)".format(written)
        except (urllib.error.URLError, OSError, IOError, http.client.HTTPException, TimeoutError) as exc:
            last_error = exc
            try:
                if part.exists():
                    part.unlink()
            except OSError:
                pass
            if attempt < retries:
                time.sleep(min(2 ** attempt, 15))
    # Do not leave a corrupt file behind for Gradle's libs/*.jar fileTree to pick up: a file that failed verification is useless
    try:
        if target.exists():
            target.unlink()
    except OSError:
        pass
    return False, filename, "FAILED after {} attempts: {}".format(retries, last_error)


def main():
    default_dir = Path(__file__).resolve().parent.parent / "libs"
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--dir", type=Path, default=default_dir, help="target libs directory (default: <repo>/libs)")
    parser.add_argument("--check", action="store_true", help="verify existing files only, do not download")
    parser.add_argument("--retries", type=int, default=5, help="download attempts per file (default: 5)")
    parser.add_argument("--timeout", type=float, default=120.0, help="per-connection timeout seconds (default: 120)")
    parser.add_argument("--jobs", type=int, default=4, help="parallel downloads (default: 4)")
    args = parser.parse_args()

    target_dir = args.dir.resolve()
    failures = 0

    if args.check:
        # Pure read-only verification: never create or modify anything
        for _project_id, _version_id, _url_name, local_name, expected_sha256, expected_size in ARTIFACTS:
            ok, reason = file_ok(target_dir / local_name, expected_sha256, expected_size)
            print("[{}] {} ({})".format("OK" if ok else "FAIL", local_name, reason), flush=True)
            if not ok:
                failures += 1
        # Extra jars in libs/ end up on the compileOnly classpath (build.gradle uses libs/*.jar): report them as a warning
        pinned = {a[3] for a in ARTIFACTS}
        if target_dir.is_dir():
            extra = sorted(p.name for p in target_dir.glob("*.jar") if p.name not in pinned)
            for name in extra:
                print("[WARN] {} is not a pinned jar and will also be on the compileOnly classpath".format(name), flush=True)
    else:
        target_dir.mkdir(parents=True, exist_ok=True)
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.jobs)) as pool:
            futures = [pool.submit(download_one, a, target_dir, max(1, args.retries), args.timeout) for a in ARTIFACTS]
            for fut in futures:
                try:
                    ok, name, msg = fut.result()
                except Exception as exc:  # never let one worker abort the summary
                    ok, name, msg = False, "<worker>", "unexpected error: {!r}".format(exc)
                print("[{}] {}: {}".format("OK" if ok else "FAIL", name, msg), flush=True)
                if not ok:
                    failures += 1

    if failures:
        print("fetch-libs: {} of {} files failed verification/download.".format(failures, len(ARTIFACTS)), file=sys.stderr)
        return 1
    print("fetch-libs: all {} compileOnly jars verified in {}".format(len(ARTIFACTS), target_dir), flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
