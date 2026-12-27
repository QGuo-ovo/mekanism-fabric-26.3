#!/usr/bin/env python3
"""Validate repository metadata, resources, workflows and optional release jars.

This script is intentionally standard-library only so it can run in CI before any
network access. Examples:
  python3 tools/validate_project.py
  python3 tools/validate_project.py --jars build/libs/mekanism-1.1.0.jar
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODULES = {
    "mekanism": ROOT,
    "mekanismgenerators": ROOT / "mekanism_generators",
    "mekanismtools": ROOT / "mekanism_tools",
}
TEXT_SUFFIXES = {
    ".json", ".json5", ".mcmeta", ".accesswidener", ".txt", ".md", ".toml",
    ".properties", ".bbmodel", ".obj", ".mtl", ".fsh", ".vsh", ".glsl", ".zs", ".csv",
}
FORBIDDEN_TRACKED_PREFIXES = ("HANDOFF.md", ".work/", ".workbuddy/", ".workbuddy-ai/", "build/", "jar/")
SEMVER = re.compile(r"^\d+\.\d+\.\d+(?:[-+][0-9A-Za-z.-]+)?$")


def fail(errors: list[str], message: str) -> None:
    errors.append(message)


def read_properties(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith(("#", "!")) or "=" not in line:
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()
    return props


def validate_versions(errors: list[str]) -> str:
    versions: dict[str, str] = {}
    for mod_id, module_dir in MODULES.items():
        props = read_properties(module_dir / "gradle.properties")
        version = props.get("version", "")
        versions[mod_id] = version
        if not SEMVER.fullmatch(version):
            fail(errors, f"{mod_id}: invalid version {version!r}")
        metadata = json.loads((module_dir / "src/main/resources/fabric.mod.json").read_text(encoding="utf-8"))
        if metadata.get("id") != mod_id:
            fail(errors, f"{mod_id}: fabric.mod.json id mismatch: {metadata.get('id')!r}")
        if metadata.get("version") != "${version}":
            fail(errors, f"{mod_id}: fabric.mod.json must use the ${{version}} placeholder")
        if mod_id != "mekanism":
            expected_jar = f"libs/mekanism-{version}.jar"
            if props.get("mekanism_jar") != expected_jar:
                fail(errors, f"{mod_id}: mekanism_jar must be {expected_jar}")
            if not props.get("mekanism_coordinates", "").endswith(":" + version):
                fail(errors, f"{mod_id}: mekanism_coordinates version drift")
            required = metadata.get("depends", {}).get("mekanism", "")
            if required != ">=" + version:
                fail(errors, f"{mod_id}: depends.mekanism must be >={version}, got {required!r}")
    if len(set(versions.values())) != 1:
        fail(errors, f"module versions differ: {versions}")
    return next(iter(versions.values()))


def validate_json_resources(errors: list[str]) -> int:
    count = 0
    for mod_id, module_dir in MODULES.items():
        resources = module_dir / "src/main/resources"
        for path in sorted(resources.rglob("*")):
            if not path.is_file() or path.suffix.lower() not in {".json", ".mcmeta", ".bbmodel"}:
                continue
            count += 1
            try:
                json.loads(path.read_text(encoding="utf-8"))
            except (OSError, UnicodeError, json.JSONDecodeError) as exc:
                fail(errors, f"{mod_id}: invalid JSON {path.relative_to(ROOT)}: {exc}")
    return count


def validate_languages(errors: list[str]) -> None:
    for mod_id, module_dir in MODULES.items():
        lang_dir = module_dir / "src/main/resources/assets" / mod_id / "lang"
        en_path = lang_dir / "en_us.json"
        zh_path = lang_dir / "zh_cn.json"
        if not en_path.is_file() or not zh_path.is_file():
            fail(errors, f"{mod_id}: missing en_us.json or zh_cn.json")
            continue
        en = json.loads(en_path.read_text(encoding="utf-8"))
        zh = json.loads(zh_path.read_text(encoding="utf-8"))
        missing = sorted(set(en) - set(zh))
        if missing:
            fail(errors, f"{mod_id}: {len(missing)} missing zh_cn keys, first: {missing[:8]}")


def validate_workflows(errors: list[str]) -> None:
    workflow_dir = ROOT / ".github/workflows"
    if not workflow_dir.is_dir():
        fail(errors, "missing .github/workflows")
        return
    for path in sorted(workflow_dir.glob("*.yml")):
        text = path.read_text(encoding="utf-8")
        for match in re.finditer(r"uses:\s*([^\s#]+)", text):
            ref = match.group(1)
            if "@" not in ref or not re.fullmatch(r"[0-9a-f]{40}", ref.rsplit("@", 1)[1]):
                fail(errors, f"{path.name}: action is not pinned to a full commit SHA: {ref}")
        if "timeout-minutes:" not in text:
            fail(errors, f"{path.name}: missing timeout-minutes")
        if "concurrency:" not in text:
            fail(errors, f"{path.name}: missing concurrency control")


def validate_git_hygiene(errors: list[str]) -> None:
    tracked = subprocess.run(
        ["git", "ls-files"], cwd=ROOT, check=True, capture_output=True, text=True
    ).stdout.splitlines()
    for path in tracked:
        if path == "HANDOFF.md" or path.startswith(FORBIDDEN_TRACKED_PREFIXES[1:]):
            fail(errors, f"forbidden local/build file is tracked: {path}")
    ignored = subprocess.run(
        ["git", "ls-files", "-ci", "--exclude-standard"], cwd=ROOT, check=True,
        capture_output=True, text=True,
    ).stdout.splitlines()
    if ignored:
        fail(errors, f"ignored files are still tracked: {ignored[:8]}")


def validate_jar(path: Path, expected_version: str, errors: list[str]) -> None:
    label = str(path.relative_to(ROOT)) if path.is_relative_to(ROOT) else str(path)
    try:
        with zipfile.ZipFile(path) as jar:
            bad = jar.testzip()
            if bad:
                fail(errors, f"{label}: corrupt zip entry {bad}")
                return
            names = set(jar.namelist())
            if any(name.startswith("META-INF/jars/") and name.endswith(".jar") for name in names):
                fail(errors, f"{label}: nested third-party jars found in META-INF/jars")
            if "fabric.mod.json" not in names:
                fail(errors, f"{label}: missing fabric.mod.json")
                return
            metadata = json.loads(jar.read("fabric.mod.json"))
            mod_id = metadata.get("id", "")
            project_name = mod_id
            if metadata.get("version") != expected_version:
                fail(errors, f"{label}: fabric.mod.json version {metadata.get('version')!r} != {expected_version}")
            for legal in (
                f"LICENSE_{project_name}",
                f"LICENSE.upstream_{project_name}",
                f"NOTICE_{project_name}.md",
            ):
                if legal not in names:
                    fail(errors, f"{label}: missing legal file {legal}")
            access_widener = metadata.get("accessWidener")
            if access_widener and access_widener not in names:
                fail(errors, f"{label}: missing access widener {access_widener}")
            for mixin_config in metadata.get("mixins", []):
                if mixin_config not in names:
                    fail(errors, f"{label}: missing mixin config {mixin_config}")
            for entrypoints in metadata.get("entrypoints", {}).values():
                for class_name in entrypoints:
                    if class_name.replace(".", "/") + ".class" not in names:
                        fail(errors, f"{label}: missing entrypoint class {class_name}")
            for name in names:
                suffix = Path(name).suffix.lower()
                if suffix not in TEXT_SUFFIXES and not name.endswith(".accesswidener"):
                    continue
                data = jar.read(name)
                if b"\r\n" in data:
                    fail(errors, f"{label}: CRLF line endings in packaged text {name}")
                if suffix in {".json", ".mcmeta", ".bbmodel"}:
                    try:
                        json.loads(data.decode("utf-8"))
                    except (UnicodeError, json.JSONDecodeError) as exc:
                        fail(errors, f"{label}: invalid packaged JSON {name}: {exc}")
    except (OSError, zipfile.BadZipFile, KeyError, json.JSONDecodeError) as exc:
        fail(errors, f"{label}: {exc}")


def validate_checksums(path: Path, errors: list[str]) -> None:
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except OSError as exc:
        fail(errors, f"cannot read {path}: {exc}")
        return
    seen: set[str] = set()
    for line in lines:
        if not line.strip():
            continue
        parts = line.split(None, 1)
        if len(parts) != 2 or not re.fullmatch(r"[0-9a-f]{64}", parts[0]):
            fail(errors, f"{path.name}: malformed checksum line {line!r}")
            continue
        digest, name = parts[0], parts[1].lstrip("*")
        seen.add(name)
        asset = path.parent / name
        if not asset.is_file():
            fail(errors, f"{path.name}: missing asset {name}")
            continue
        actual = hashlib.sha256(asset.read_bytes()).hexdigest()
        if actual != digest:
            fail(errors, f"{path.name}: checksum mismatch for {name}")
    if not seen:
        fail(errors, f"{path.name}: no checksums found")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jars", nargs="*", type=Path, help="release jars to validate")
    parser.add_argument("--checksums", type=Path, help="SHA256SUMS.txt to validate")
    args = parser.parse_args()

    errors: list[str] = []
    version = validate_versions(errors)
    json_count = validate_json_resources(errors)
    validate_languages(errors)
    validate_workflows(errors)
    validate_git_hygiene(errors)
    for jar in args.jars or []:
        validate_jar(jar.resolve(), version, errors)
    if args.checksums:
        validate_checksums(args.checksums.resolve(), errors)

    if errors:
        print(f"validation failed with {len(errors)} error(s):", file=sys.stderr)
        for error in errors:
            print(f"  - {error}", file=sys.stderr)
        return 1
    print(
        f"validation passed: version={version}, modules={len(MODULES)}, "
        f"json_resources={json_count}, jars={len(args.jars or [])}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
