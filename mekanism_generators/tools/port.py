#!/usr/bin/env python3
"""
Port Mekanism: Generators (NeoForge) sources into Fabric-ready sources. Generators-only version of the base mod's tools/port.py.

What it does
  1. Copies upstream src/generators/java into the output folder (default: ported/java), i.e. ported/java/mekanism/generators/**.
  2. Rewrites NeoForge imports to the compat-layer classes (io.github.joelyeen.mekanismfabric.compat.*, which live in the BASE Mekanism jar)
     listed in tools/rewrites.json (rules identical to the base mod).
  3. Applies the literal patches of tools/rewrites.json and then copies the hand written replacements of tools/overrides/java/**.
  4. Writes a small gap report (default build/port-report.md) listing NeoForge classes that are still imported.

It never modifies the upstream checkout and is safe to re-run. The old output folder mekanism/generators is wiped first.

Usage
  python3 -I tools/port.py --upstream /path/to/Mekanism --out ported/java
  python3 -I tools/port.py --src /path/to/src/generators/java --out ported/java
"""
import argparse
import json
import re
import shutil
import sys
from collections import Counter, defaultdict
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent

IMPORT_RE = re.compile(r'^(\s*import\s+(?:static\s+)?)([A-Za-z0-9_.*]+)(\s*;.*)$')


def load_rules(path):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    rules = [(r["from"], r["to"]) for r in data["rules"]]
    rules.sort(key=lambda r: len(r[0]), reverse=True)
    return rules


def load_excludes(path):
    """Path prefixes (relative to a source root) that are not ported, e.g. data generation code."""
    return json.loads(Path(path).read_text(encoding="utf-8")).get("exclude", [])


def load_patches(path):
    """Literal source patches: {"file": "mekanism/x/Y.java", "find": "...", "replace": "...", "why": "..."}."""
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    return data.get("patches", [])


def apply_patches(rel, text, patches, missed):
    for patch in patches:
        if patch["file"] != rel:
            continue
        find = patch["find"]
        occurrences = text.count(find)
        if occurrences == 0:
            missed.append(f"{rel}: {patch['find'][:60]!r} (not found)")
            continue
        expected = patch.get("count")
        if expected is not None and occurrences != expected:
            missed.append(f"{rel}: {patch['find'][:60]!r} (expected {expected} matches, found {occurrences})")
            continue
        text = text.replace(find, patch["replace"])
    return text


def rewrite_import(target, rules):
    for src, dst in rules:
        if target == src or target.startswith(src + "."):
            return dst + target[len(src):], src
    return target, None


def top_level_class(fqcn):
    """net.neoforged.x.Foo.Bar -> net.neoforged.x.Foo"""
    parts = fqcn.split(".")
    for i, part in enumerate(parts):
        if part[:1].isupper():
            return ".".join(parts[: i + 1])
    return fqcn


def process_file(src_path, rules):
    text = src_path.read_text(encoding="utf-8")
    out_lines = []
    remaining = set()
    rewritten = Counter()
    for line in text.splitlines(keepends=True):
        stripped = line.rstrip("\r\n")
        match = IMPORT_RE.match(stripped)
        if match:
            prefix, target, suffix = match.groups()
            new_target, rule = rewrite_import(target, rules)
            if rule:
                rewritten[rule] += 1
                line = prefix + new_target + suffix + line[len(stripped):]
                target = new_target
            if target.startswith("net.neoforged."):
                remaining.add(top_level_class(target))
        out_lines.append(line)
    return "".join(out_lines), remaining, rewritten


GENERATORS_SRC = ("src", "generators", "java")


def collect_sources(args):
    roots = [Path(s) for s in args.src]
    if args.upstream:
        roots.append(Path(args.upstream).joinpath(*GENERATORS_SRC))
    roots = [r for r in roots if r.is_dir()]
    if not roots:
        sys.exit("No source roots found. Pass --upstream <Mekanism checkout> or --src <dir> (repeatable).")
    return roots


def group_of(cls):
    parts = cls.split(".")
    if parts[:3] == ["net", "neoforged", "neoforge"] and len(parts) > 4:
        return ".".join(parts[:4])
    return ".".join(parts[:3] + parts[3:4]) if len(parts) > 3 else cls


def write_report(path, total, clean, per_file_remaining, class_imports, class_files, rewritten_total, roots):
    buckets = Counter()
    for remaining in per_file_remaining.values():
        n = len(remaining)
        buckets["0 (already clean)" if n == 0 else "1" if n == 1 else "2" if n == 2 else "3-5" if n <= 5 else "6+"] += 1
    order = ["0 (already clean)", "1", "2", "3-5", "6+"]

    groups = defaultdict(lambda: [0, 0])
    for cls, count in class_imports.items():
        groups[group_of(cls)][0] += count
        groups[group_of(cls)][1] += 1

    lines = []
    lines.append("# Generators port report\n")
    lines.append("Generated by `tools/port.py` (generators only). Imports of the compat layer resolve against the base Mekanism jar in libs/.\n")
    lines.append("## Summary\n")
    lines.append(f"- Source roots: {', '.join(str(r) for r in roots)}")
    lines.append(f"- Java files processed: **{total}**")
    lines.append(f"- Files with no NeoForge imports left: **{clean}** ({100 * clean // max(total, 1)}%)")
    lines.append(f"- Imports rewritten to compat classes: **{sum(rewritten_total.values())}**")
    lines.append(f"- Distinct NeoForge classes still imported: **{len(class_imports)}** "
                 f"({sum(class_imports.values())} import lines)\n")
    lines.append("## Files by number of remaining NeoForge classes\n")
    lines.append("| Remaining classes | Files |\n|---|---|")
    for key in order:
        lines.append(f"| {key} | {buckets.get(key, 0)} |")
    lines.append("\n## Rewrites applied\n")
    lines.append("| From | Imports rewritten |\n|---|---|")
    for rule, count in sorted(rewritten_total.items(), key=lambda kv: -kv[1]):
        lines.append(f"| `{rule}` | {count} |")
    lines.append("\n## Remaining NeoForge packages\n")
    lines.append("| Package | Import lines | Distinct classes |\n|---|---|---|")
    for grp, (count, classes) in sorted(groups.items(), key=lambda kv: -kv[1][0]):
        lines.append(f"| `{grp}` | {count} | {classes} |")
    lines.append("\n## Remaining NeoForge classes (by import count)\n")
    lines.append("| Class | Import lines | Files |\n|---|---|---|")
    for cls, count in class_imports.most_common():
        lines.append(f"| `{cls}` | {count} | {len(class_files[cls])} |")
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--upstream", help="Mekanism checkout root (uses src/generators/java)")
    ap.add_argument("--src", action="append", default=[], help="extra/explicit source root (repeatable)")
    ap.add_argument("--out", default=str(ROOT / "ported" / "java"))
    ap.add_argument("--rules", default=str(HERE / "rewrites.json"))
    ap.add_argument("--report", default=str(ROOT / "build" / "port-report.md"))
    ap.add_argument("--report-only", action="store_true", help="do not write ported sources, only the report")
    ap.add_argument("--strict", action="store_true", help="exit non-zero if any literal patch misses or count mismatches")
    args = ap.parse_args()

    rules = load_rules(args.rules)
    patches = load_patches(args.rules)
    excludes = load_excludes(args.rules)
    missed_patches = []
    roots = collect_sources(args)
    out_root = Path(args.out)

    if not args.report_only:
        shutil.rmtree(out_root / "mekanism" / "generators", ignore_errors=True)

    total = 0
    per_file_remaining = {}
    class_imports = Counter()
    class_files = defaultdict(set)
    rewritten_total = Counter()
    clean_files = []

    for root in roots:
        for src_path in sorted(root.rglob("*.java")):
            rel = src_path.relative_to(root)
            if any(str(rel).replace("\\", "/").startswith(prefix) for prefix in excludes):
                continue
            new_text, remaining, rewritten = process_file(src_path, rules)
            new_text = apply_patches(str(rel).replace("\\", "/"), new_text, patches, missed_patches)
            total += 1
            per_file_remaining[str(rel)] = remaining
            rewritten_total.update(rewritten)
            for cls in remaining:
                class_files[cls].add(str(rel))
            if not remaining:
                clean_files.append(str(rel))
            if not args.report_only:
                dest = out_root / rel
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_text(new_text, encoding="utf-8", newline="\n")

    # hand-written replacements win over generated files
    overrides = HERE / "overrides" / "java"
    if overrides.is_dir() and not args.report_only:
        for ov in sorted(overrides.rglob("*.java")):
            dest = out_root / ov.relative_to(overrides)
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_text(ov.read_text(encoding="utf-8"), encoding="utf-8", newline="\n")

    for remaining in per_file_remaining.values():
        for cls in remaining:
            class_imports[cls] += 1

    write_report(args.report, total, len(clean_files), per_file_remaining, class_imports, class_files, rewritten_total, roots)

    print(f"Processed {total} generators files from {len(roots)} root(s).")
    print(f"Rewrote {sum(rewritten_total.values())} imports; {len(clean_files)} files have no NeoForge imports left.")
    for miss in missed_patches:
        print(f"WARNING: patch did not apply: {miss}")
    if missed_patches and args.strict:
        sys.exit(f"port.py --strict: {len(missed_patches)} patch(es) did not apply cleanly")
    print(f"Report: {args.report}")


if __name__ == "__main__":
    main()
