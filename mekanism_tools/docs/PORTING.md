# Porting notes: Mekanism Tools

Mekanism Tools is its own Fabric mod (`mekanismtools`) that depends on the base mod, [Mekanism (Fabric Port)](https://github.com/joelyeen/mekanism_fabric) (`mekanism`).
The compat layer, registries, events and configs live in the base jar. See `README.md` for building and `BASE-CHANGES.md` for the hooks the base needs.

## Layout

- `ported/java/mekanism/tools/**`: **generated** from upstream `src/tools/java`. Committed so no Python is needed to build. Do not edit by hand.
- `src/main/java/io/github/joelyeen/mekanismtools`: glue.
  - `ToolsAddon` / `ToolsClientAddon`: the `mekanism_addon` / `mekanism_addon_client` entrypoints that the base calls; they construct the module.
  - `MekanismToolsFabric` / `MekanismToolsFabricClient`: regular entrypoints. They only verify later (at server / client start) that the base called the addon hooks, because Fabric does not guarantee the order of `main` entrypoints between mods.
- `fabric.mod.json`: `depends: mekanism`, `"custom": {"mekanism:scan": true}` so the base scans this mod for Mekanism's annotations, and the copied `loom:injected_interfaces` block.
- `src/main/resources/mekanismtools.accesswidener`: copy of the base `mekanism.accesswidener`.

## Regenerating

```
python3 -I tools/port.py --upstream /path/to/Mekanism/checkout --out ported/java
tools/sync-tools.sh /path/to/Mekanism/checkout /path/to/mekanism_fabric
```

`/path/to/Mekanism/checkout` is the upstream `26.3` root containing `src/tools/java`. `port.py` reads `tools/rewrites.json` (import rules, which must stay equal to the base's, plus the patches
for tools files) and `tools/overrides/java`. `sync-tools.sh` copies and converts the resources (assets, data, models).

## Known limits

- Recipe viewer integration: JEI is ported (`ToolsJEI` via `jei_mod_plugin` entrypoint; upstream Tools' JEI plugin mainly adds aliases). Upstream Mekanism Tools has no EMI plugin, so none is registered.
- `FinalizeSpawnEvent` (special mob spawning with Mekanism armor/tools) IS posted by the compat layer: `src/main/java/.../mixin/FinalizeSpawnMixin.java` injects `Mob.finalizeSpawn` and posts `new FinalizeSpawnEvent(...)` to `NeoForge.EVENT_BUS`.
