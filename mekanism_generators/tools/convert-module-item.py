#!/usr/bin/env python3
"""Item definition override for the MekaSuit module item (assets/mekanism/items/module.json) that knows the modules of this mod.

Upstream picks the module texture with the custom `mekanism:component_item` item model, which builds `<module namespace>:item/module/<module name>` from the module_type
component. That model type does not exist here (no NeoForge item model API), so the base mod uses a vanilla `minecraft:select` on the `mekanism:module_type`
component with one case per module. The `when` values are resolved against the module registry when the item definition is parsed, so the base mod cannot list modules
of this mod (an unknown key would break the whole item definition when this mod is not installed). This mod therefore ships a copy of the base item definition
extended with its own modules.

Resource pack order decides which copy is used: the Fabric mod packs are listed in mod load order, `mekanism` before `mekanismgenerators` (this mod depends on it), and a
later pack overrides an earlier one (the log line "Reloading ResourceManager: ..., mekanism, mekanismgenerators" shows it). So this copy wins whenever this mod is loaded.
The copy has to be regenerated whenever the base module.json changes (new modules), which sync-generators.sh does.

Cases added: one per textures/item/module/<name>.png of this mod (`mekanismgenerators:<name>` -> model mekanismgenerators:item/module/<name>, which must exist).
Usage: convert-module-item.py <base assets/mekanism/items/module.json> <assets/mekanismgenerators dir> <output module.json>
"""
import json, pathlib, sys

base_item, gen_root, out = (pathlib.Path(a) for a in sys.argv[1:4])
NS = "mekanismgenerators"

item = json.loads(base_item.read_text(encoding="utf-8"))
select = item["model"]
assert select["type"] == "minecraft:select" and select["component"] == "mekanism:module_type", "unexpected base module.json"
cases = [c for c in select["cases"] if not c["when"].startswith(NS + ":")]
base_count = len(cases)
names = sorted(p.stem for p in (gen_root / "textures" / "item" / "module").glob("*.png"))
for name in names:
    model = gen_root / "models" / "item" / "module" / (name + ".json")
    if not model.exists():
        raise SystemExit("missing item model " + str(model))
    textures = json.loads(model.read_text(encoding="utf-8"))["textures"]
    if textures.get("layer0") != "%s:item/module/%s" % (NS, name):
        raise SystemExit("unexpected texture %s in %s (namespace of the texture must be %s)" % (textures, model, NS))
    cases.append({"when": "%s:%s" % (NS, name), "model": {"type": "minecraft:model", "model": "%s:item/module/%s" % (NS, name)}})
select["cases"] = cases
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(item, indent=2) + "\n", encoding="utf-8", newline="\n")
print("convert-module-item: %d base cases + %d of %s -> %s" % (base_count, len(names), NS, out))
