#!/usr/bin/env bash
# Mekanism: Tools resources (separate Fabric mod, there is nothing to merge any more):
#   <upstream>/src/tools/resources/assets/mekanismtools               -> src/main/resources/assets/mekanismtools
#   <upstream>/src/datagen/generated/mekanismtools/assets/*           -> src/main/resources/assets/*   (mekanismtools + emi + minecraft)
#   <upstream>/src/datagen/generated/mekanismtools/data/*             -> src/main/resources/data/*     (mekanismtools + minecraft + c)
# The generated trees also contain files in OTHER namespaces (emi aliases/recipes, minecraft atlases/tags, c tags). They are kept at the
# same paths here: Fabric merges tag files of all mods and the base mod's DataMapLoader stacks data map files of all packs.
# Then the conversions that apply (ingredients, item models, composite models) run. The model conversion needs the BASE mod's assets/mekanism
# next to assets/mekanismtools (models may inherit from mekanism ones), so a scratch tree is built from the base project and only the
# assets/mekanismtools result is copied back. The base project's files are never modified.
# META-INF/neoforge.mods.toml is intentionally not used: fabric.mod.json is the mod description.
# Connected textures (convert-ctm.py) and MekaSuit module items (convert-module-item.py) are NOT needed: MekT has neither.
#
# Usage: tools/sync-tools.sh <upstream checkout> <base mekanism fabric project>
set -euo pipefail
PY="$(command -v python3 || command -v python)"
M="$1"; BASE="$2"; T="$(cd "$(dirname "$0")" && pwd)"; R="$T/../src/main/resources"
BASE_ASSETS="$BASE/src/main/resources/assets/mekanism"
[ -d "$BASE_ASSETS" ] || { echo "base project assets not found: $BASE_ASSETS" >&2; exit 1; }
mkdir -p "$R/assets/mekanismtools" "$R/data"
cp -r "$M/src/tools/resources/assets/mekanismtools/." "$R/assets/mekanismtools/"
cp -r "$M/src/datagen/generated/mekanismtools/assets/." "$R/assets/"
cp -r "$M/src/datagen/generated/mekanismtools/data/." "$R/data/"
cp "$M/src/datagen/generated/mekanismtools/pack.mcmeta" "$R/"
"$PY" -I "$T/convert-data.py" "$R/data"
# Persistent scratch: the base mod's assets/mekanism (~6450 files) is copied once and refreshed in place, while the
# much smaller assets/mekanismtools tree is rebuilt each run. Windows Python needs D:/... paths, hence cygpath -m.
# .sync-tools-scratch is a hidden local cache; add it to .gitignore (or delete it) before publishing.
S="$T/.sync-tools-scratch"
if command -v cygpath >/dev/null 2>&1; then S="$(cygpath -m "$S")"; fi
mkdir -p "$S/assets/mekanism"
cp -r "$BASE_ASSETS/." "$S/assets/mekanism/"
"$PY" -c "import shutil, sys; shutil.rmtree(sys.argv[1], ignore_errors=True)" "$S/assets/mekanismtools"
cp -r "$R/assets/mekanismtools" "$S/assets/mekanismtools"
"$PY" -I "$T/convert-assets.py" "$S/assets/mekanismtools"
"$PY" -I "$T/convert-models.py" "$S/assets/mekanismtools"
cp -r "$S/assets/mekanismtools/." "$R/assets/mekanismtools/"
