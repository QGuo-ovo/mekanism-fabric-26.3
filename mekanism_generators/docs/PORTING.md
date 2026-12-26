# Porting notes: Mekanism Generators

Mekanism Generators is its own Fabric mod (`mekanismgenerators`) that depends on the base mod, [Mekanism (Fabric Port)](https://github.com/joelyeen/mekanism_fabric) (`mekanism`).
The compat layer, registries, events and configs live in the base jar. See `README.md` for building and `BASE-CHANGES.md` for the hooks the base needs.

## Layout

- `ported/java/mekanism/generators/**`: **generated** from upstream `src/generators/java`. Committed so no Python is needed to build. Do not edit by hand.
- `src/main/java/io/github/joelyeen/mekanismgenerators`: glue.
  - `GeneratorsAddon` / `GeneratorsClientAddon`: the `mekanism_addon` / `mekanism_addon_client` entrypoints that the base calls; they construct the module.
  - `MekanismGeneratorsFabric` / `MekanismGeneratorsFabricClient`: regular entrypoints. They only verify later (at server / client start) that the base called the addon hooks, because Fabric does not guarantee the order of `main` entrypoints between mods.
  - `GeneratorsCtm`: registers the connected texture groups with the base.
  - `client/ModelYOffsetFix`: applies the model translation that NeoForge models carry and vanilla ignores (Advanced Solar Generator).
- `fabric.mod.json`: `depends: mekanism`, `"custom": {"mekanism:scan": true}` so the base scans this mod for Mekanism's annotations.
- `src/main/resources/assets/mekanism/items/module.json`: this mod's copy of the module item definition, which lists the two Generators MekaSuit modules (the base copy deliberately does not).

## Regenerating

```
python3 -I tools/port.py --upstream /path/to/Mekanism/checkout --out ported/java
tools/sync-generators.sh /path/to/Mekanism/checkout /path/to/mekanism_fabric
```

`/path/to/Mekanism/checkout` is the `mekanism` folder of upstream's `26.3` branch. `port.py` reads `tools/rewrites.json` (import rules, which must stay equal to the base's, plus the patches
for generators files) and `tools/overrides/java`. `sync-generators.sh` copies and converts the resources (assets, data, models, connected textures, the module item).

## Connected textures

See `generators-ctm-notes.md`. They need the base jar that has the addon CTM API (`BASE-CHANGES.md`).

## Known limits

- Recipe viewer integrations are ported: `GeneratorsJEI` (`jei_mod_plugin` entrypoint) and `GeneratorsEmi` (`emi` entrypoint, tested against the pf-emi fork). Hosts are optional at runtime (JEI requires MezzConfig).
- The wind generator mast and blades are drawn by a block entity renderer through the base OBJ support (no crumbling overlay, no ambient occlusion).
- Generator output numbers follow upstream's 26.3 branch, which differs from the 1.21 release.
