# What Tools needs from the base mod

Tools is built and run against the Mekanism (Fabric Port) jar (`libs/mekanism-<version>.jar`). The base mod provides the following hooks. They are already part of the base
project, so nothing has to be applied by hand; this page lists them for people who maintain a fork of the base.

## Addon entrypoints

Custom Fabric entrypoint keys, both `java.lang.Runnable`:

| Key | Called from | Implemented by |
|---|---|---|
| `mekanism_addon` | `Mekanism.onInitialize`, after Mekanism's own construction and before registration is fired | `io.github.joelyeen.mekanismtools.ToolsAddon` |
| `mekanism_addon_client` | `MekanismClient.onInitializeClient`, before `ClientBootstrap.init()` | `io.github.joelyeen.mekanismtools.client.ToolsClientAddon` |

Both are declared under `entrypoints` in this mod's `fabric.mod.json`. The addon constructs `MekanismTools` on the shared compat mod bus, so its registers fire together with Mekanism's.
If the base jar lacks the hook, the game stops when the server or client starts, with a message saying so.

## Annotation scan

`"custom": {"mekanism:scan": true}` in this mod's `fabric.mod.json` makes the base `ModList.getAllScanData()` scan this mod for Mekanism's annotations (`@SyncableX`, `@ComputerMethod`, ...).

## Injected interfaces and access widener

- Loom does not reliably read `loom:injected_interfaces` from a dependency jar in the unobfuscated setup, so the identical block is copied into this project's `fabric.mod.json`
  (compile time only). When the base adds an injected interface, copy the entry here too.
- `mekanismtools.accesswidener` is a copy of the base `mekanism.accesswidener`.

## Client registration

- `ToolsClient` registers the config screen and mod display info extension points on the addon's `ModContainer`.
- `ToolsClientRegistration` is registered on both `NeoForge.EVENT_BUS` and `CompatBootstrap.MOD_BUS` from `ToolsClientAddon.run()`
  (equivalent of the base's `AutoSubscribers.registerClient()` when Tools was bundled), before any client event is posted.

## Resources

- The base must not list ids of this mod in tags, data maps or item definitions: an unknown id makes the file fail to load. This mod ships its own files at the same paths and Fabric merges tags.
- Tools has no MekaSuit modules, so `assets/mekanism/items/module.json` does not need an override.
