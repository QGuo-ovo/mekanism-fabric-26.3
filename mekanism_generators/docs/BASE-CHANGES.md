# What Generators needs from the base mod

Generators is built and run against the Mekanism (Fabric Port) jar (`libs/mekanism-<version>.jar`). The base mod provides the following hooks. They are already part of the base
project, so nothing has to be applied by hand; this page lists them for people who maintain a fork of the base.

## Addon entrypoints

Custom Fabric entrypoint keys, both `java.lang.Runnable`:

| Key | Called from | Implemented by |
|---|---|---|
| `mekanism_addon` | `Mekanism.onInitialize`, after Mekanism's own construction and before registration is fired | `io.github.joelyeen.mekanismgenerators.GeneratorsAddon` |
| `mekanism_addon_client` | `MekanismClient.onInitializeClient`, before `ClientBootstrap.init()` | `io.github.joelyeen.mekanismgenerators.client.GeneratorsClientAddon` |

Both are declared under `entrypoints` in this mod's `fabric.mod.json`. The addon constructs `MekanismGenerators` on the shared compat mod bus, so its registers fire together with Mekanism's.
If the base jar lacks the hook, the game stops when the server or client starts, with a message saying so.

## Annotation scan

`"custom": {"mekanism:scan": true}` in this mod's `fabric.mod.json` makes the base `ModList.getAllScanData()` scan this mod for Mekanism's annotations (`@SyncableX`, `@ComputerMethod`, ...).

## Injected interfaces and access widener

- Loom does not reliably read `loom:injected_interfaces` from a dependency jar in the unobfuscated setup, so the identical block is copied into this project's `fabric.mod.json`
  (compile time only). When the base adds an injected interface, copy the entry here too.
- `mekanismgenerators.accesswidener` is a copy of the base `mekanism.accesswidener`.

## Connected textures

- `CtmConnections.registerAddonGroups(Supplier<List<List<BlockType>>>)`: each inner list is a group of block types that connect to each other. The supplier runs lazily; blocks of the registered
  types get the six `ctm_*` properties through the base's existing block hooks. Called from `GeneratorsAddon.run()` (`GeneratorsCtm`).
- `CtmClient` loads `assets/<namespace>/ctm_specs.json` of every namespace that has one, so this mod's specs (`assets/mekanismgenerators/ctm_specs.json`) are picked up.

## Resources

- The base must not list ids of this mod in tags, data maps or item definitions: an unknown id makes the file fail to load. This mod ships its own files at the same paths and Fabric merges tags.
- `assets/mekanism/items/module.json` of this mod adds the two Generators MekaSuit modules (`mekanismgenerators:solar_recharging_unit`, `mekanismgenerators:geothermal_generator_unit`).
  The base copy deliberately does not list them. Fabric loads the dependent mod's resource pack after the base, so this copy wins. When the base module list changes, run
  `tools/convert-module-item.py` (or `tools/sync-generators.sh`) again.
