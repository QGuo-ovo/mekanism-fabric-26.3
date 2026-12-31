# Porting notes

How the Fabric port of Mekanism is put together and how to work on it.

## Layout

| Path | What it is |
|---|---|
| `ported/java` | **Generated** Java source: upstream Mekanism (`api` and `main` modules) with NeoForge imports rewritten and a few literal patches applied. Committed so the project builds without Python. Do not edit by hand. |
| `src/main/java/io/github/joelyeen/mekanismfabric` | Hand written Fabric glue: the entrypoints, mixins, the client rendering glue and the **compat layer** (`compat/**`) that mimics the NeoForge APIs Mekanism uses (event buses, deferred registers, capabilities, transfer and transactions, data maps, fluid types, config specs, networking, ...). |
| `src/main/resources` | Converted upstream assets and data, plus the Fabric metadata, mixin config and access widener. |
| `tools/port.py` | Generates `ported/java` from an upstream checkout. |
| `tools/rewrites.json` | Import rewrite rules, literal `patches` (file / find / replace / why) and file `excludes` used by `port.py`. |
| `tools/overrides/java` | Whole files that replace the upstream version of a class. |
| `tools/sync-resources.sh`, `convert-*.py` | Copy and convert upstream resources (blockstates, item definitions, models, connected textures, data). |
| `tools/at/` | Notes about the access widener. |

## Regenerating the Java source

```
python3 -I tools/port.py --upstream /path/to/Mekanism/checkout --out ported/java
```

`/path/to/Mekanism/checkout` is the `mekanism` folder of upstream's `26.3` branch (the one containing `src/api` and `src/main`). A summary of the NeoForge classes that
are still imported is written to `build/port-report.md` (not committed). Always change `rewrites.json` or `tools/overrides`, then regenerate; never edit `ported/java`.

`tools/port.py` writes LF (`\n`) line endings on all platforms and defaults `--out` to `ported/java`. Literal patches support an optional `"count"` key in `tools/rewrites.json`,
and `--strict` exits non-zero on any missed patch or `count` mismatch. **Caution:** upstream's `26.3` branch moves over time and the committed `ported/java` is pinned to an older
upstream snapshot; generating from a newer upstream tip only produces upstream drift (rebalanced config defaults, new `MathUtils.divideToLevel` call sites, new item abilities, ...)
plus any local edits, not lost port fixes. Do not overwrite committed `ported/java` from a newer upstream tip without first generating into a scratch `--out` directory and
reviewing the diff. See `docs/BUILDING.md` for full build, `compileOnly` dependency and offline/proxy instructions (the root `README.md` is a short author notice).

## Compat layer

`compat/**` is a NeoForge-shaped API on top of Fabric (fully rewritten on 2026-12-31 against `tools`/`ported` callers with strict signature preservation; `RecipeSyncNotifier` and sound overrides are kept in sync with `tools/overrides/java`):

- **Events**: `NeoForge.EVENT_BUS` (game bus) and `CompatBootstrap.MOD_BUS` (mod bus, both `SimpleEventBus`) with `@SubscribeEvent`; registration is filtered by `IModBusEvent` and bus identity so mod-bus and game-bus events never cross-fire on dual-registered subscribers. `EventBridge` and friends forward Fabric callbacks into them. Lifecycle hooks (`onLoad`/`onChunkUnloaded` for block entities via `BlockEntityLifecycleMixin`, `onAddedToLevel`/`onRemovedFromLevel` for entities via `PersistentEntitySectionManagerMixin` and `EntitySectionUnloadExtensionsMixin`) bridge into `IBlockEntityExtension`/`IEntityExtension`.
- **Registration**: `DeferredRegister` / `DeferredHolder` register to vanilla registries on the shared mod bus (`CompatBootstrap`).
- **Capabilities**: block, item and entity capabilities and `BlockCapabilityCache` (the cache never caches: every query reads the current state).
- **Transfer**: transactions, resource handlers for items, fluids, energy and Mekanism chemicals.
- **Config**: `ModConfigSpec`, a TOML reader/writer (`ConfigManager`), config files under `config/Mekanism`.
- **Network**: payload registration and `PacketDistributor` on top of the Fabric networking API.
- **Client**: GUI, model and rendering glue (OBJ models, connected textures in `ctm/`, transmitter contents rendering, armor models).

Vanilla classes get the NeoForge extension methods through Loom `injected_interfaces` (declared in `fabric.mod.json`). Loom only injects them at **compile time**, so every
injected interface has a matching `*ExtensionsMixin` in `mixin/` that implements it at runtime. When you add an injected interface, add the mixin too.

## Addon mods (Mekanism Generators and others)

The base exposes three hooks:

- `mekanism_addon` (custom Fabric entrypoint key, a `Runnable`): `Mekanism.onInitialize` calls `Mekanism.runAddons("mekanism_addon")` after Mekanism has been constructed and before
  registration is fired, so the addon's registers join the single shared mod bus.
- `mekanism_addon_client` (same type): called before the client bootstrap.
- `"custom": {"mekanism:scan": true}` in an addon's `fabric.mod.json`: the addon is scanned for Mekanism's annotations (`@SyncableX`, `@ComputerMethod`, ...).

Fabric does not guarantee that an addon's regular `main` entrypoint runs after the base mod's, so an addon must not rely on that order.
Addon connected textures are registered with `CtmConnections.registerAddonGroups(...)` and a `ctm_specs.json` in the addon's own asset namespace.

The base mod must never list ids of addons (for example in item definitions): an unknown registry key makes the whole item definition fail to load.

## Diagnostics

`compat/Diag.java` writes rate limited `[mekanism-diag]` lines to the log. It is only active in a development environment or with `-Dmekanism.diag=true`.

## Known limits

- QIO frequencies and Robits are tied to the player UUID. A dev client that gets a new random name per launch loses ownership.
- NeoForge's custom block state models (energy cube, QIO redstone adapter, transmitter, QIO drive, holiday selector) are not ported; they are replaced by vanilla
  multipart/variant blockstates driven by block state properties (`BlockEnergyCube.SIDE_PROPERTIES`, transmitter connection properties).
- Not implemented: holiday variants, QIO per-slot and lit models, item entity fluid motion, CraftTweaker.
- Multiplayer recipes: `RecipeSync` is a legacy no-op compatibility shell; recipe syncing uses Fabric `fabric-recipe-api-v1` directly. `CompatBootstrap.syncRecipeSerializers()` opts every registered `RecipeSerializer` with a non-null `streamCodec()` into `RecipeSynchronization.synchronizeRecipeSerializer` (re-run on `SYNC_DATA_PACK_CONTENTS` default phase and on the client at `ClientConfigurationConnectionEvents.START`, before Fabric's `recipe_sync` phase and serializer negotiation). On the client, `client/ClientRecipeSyncBridge.java` listens to `ClientRecipeSynchronizedEvent` and builds a `RecipeMap` via `RegistrySetBuilder` → `RecipeMap.create`, then posts `RecipesReceivedEvent` on `NeoForge.EVENT_BUS` to fill `MekanismClient.clientRecipes()`. JEI listens to the same Fabric event (`ClientRecipeSynchronizedEvent`); do not reintroduce a custom JSON recipe payload or `ClientboundUpdateRecipesPacket` full-recipe assumptions (26.3 vanilla `ClientboundUpdateRecipesPacket` only carries item property sets and stonecutter recipes). `ConfigSync` sends `SYNCED` config values on login (restored to defaults on disconnect), and `OnDatapackSyncEvent` is posted on login and after `/reload`.
- Player sound threading: `PlayerSound` and `SoundHandler` are overridden via `tools/overrides/java/mekanism/client/sound/` (kept in sync with `ported/java/mekanism/client/sound/`). All sound map mutations and `SoundManager` playback calls are marshalled onto the client main thread, backed by `SoundManagerMainThreadMixin` and `SoundEngineSubtitleGuardMixin` so `SubtitleOverlay`'s `playedAt` list is never touched off the render thread.
- `EntitySpawnDataSync` (`compat/network/EntitySpawnDataSync.java`) sends `IEntityWithComplexSpawn` extra spawn data (e.g. flamethrower flame mode) on `EntityTrackingEvents.START_TRACKING`, since 26.3 `ClientboundAddEntityPacket` has no extra-data buffer.
- First person gear: `RenderArmEvent` is posted from `FirstPersonArmRenderMixin` (HEAD of `FirstPersonHandsAndItemsRenderer#renderPlayerHand`), so the MekaSuit arm replaces the vanilla arm.

## World generation (ores)

Upstream NeoForge uses `data/mekanism/neoforge/biome_modifier/*.json` to add the ore placed features to overworld biomes. Fabric ignores that folder, so the port ships the equivalent Fabric data-driven biome modifiers in `src/main/resources/data/mekanism/fabric/biome_modifier/{osmium,tin,lead,uranium,fluorite,salt}.json` (`"type": "fabric:add_features"`, biomes `#mekanism:spawn_ores`, step `underground_ores`). Note the `fabric/` path segment: Fabric's registry-sync mixin maps non-`minecraft` dynamic registry keys (`fabric:biome_modifier`) to `data/<namespace>/<registry_namespace>/<registry_path>/`, so files placed directly under `data/mekanism/biome_modifier/` are silently ignored. The ore `ConfiguredFeature`/`PlacedFeature` JSONs stay in `data/mekanism/worldgen/` and the retrogen command still uses `GenHandler`.

## Optional integrations (`src/main/java` + upstream `src/integration` sources)

Integration classes live in the main source set (`src/main/java/mekanism/...`, not `ported/java`, so `port.py` never overwrites the hand-ported Fabric adaptations). All third-party jars in `libs/` are declared with `compileOnly fileTree(dir: 'libs', include: ['*.jar'])` (and `../libs` for the two addons) and are never bundled or added to `depends`.

- **JEI**: `mekanism.client.recipe_viewer.jei` (core + Tools `mekanism.tools.client.recipe_viewer.jei.ToolsJEI` and Generators `mekanism.generators.client.recipe_viewer.jei.GeneratorsJEI` in their addon source sets). Registered with `jei_mod_plugin` in each mod's `fabric.mod.json` (JEI 31.25 `FabricPluginFinder` reads only `jei_mod_plugin`). Compat `FluidStack` is exposed via custom `MekanismJEI.FLUID_STACK_TYPE` + `FluidStackHelper`/`FluidStackRenderer` instead of `NeoForgeTypes.FLUID_STACK`. `MekanismJeiScreenHooks` uses Fabric `ScreenEvents.BEFORE_INIT` to set `switchingToRecipeViewer` when opening `IRecipesGui` from a Mekanism screen. `META-INF/services/mekanism.api.integration.jei.IMekanismJEIHelper` provides `MekanismJEIHelper`. JEI's recipes come exclusively from Fabric's `ClientRecipeSynchronizedEvent` (`Internal.setClientSyncedRecipes`), so serializer opt-in in `CompatBootstrap` covers all namespaces with a network codec, not only `mekanism:*` and `minecraft:*`. `RecipeSyncNotifier` is a no-op retained for binary compatibility.
- **EMI**: `mekanism.client.recipe_viewer.emi.MekanismEmi` (core) and `mekanism.generators.client.recipe_viewer.emi.GeneratorsEmi` registered under the `emi` entrypoint key (the entrypoint key `dev.emi.emi.VanillaPlugin` uses). Built against `pf-emi` 3.0.0 (`3.0.0+26.3+fabric`, mod id `emi`), replacing `NeoForgeEmiStack` with `FluidEmiStack` / custom chemical stacks and adapting MC 26.3 `GuiGraphics` rendering calls. `MekanismEmiScreenHooks` uses Fabric screen events. `META-INF/services/mekanism.api.integration.emi.IMekanismEmiHelper` provides `MekanismEmiHelper`. `tools/rewrites.json` no longer maps JEI/EMI types to the old empty shims (shim classes deleted); `IMekanismJEIHelper` and `IMekanismEmiHelper` in `ported/java` match `port.py` output with those rules removed.
- **Jade**: `mekanism.common.integration.lookingat.jade` (registered via `jade` entrypoint). `JadeTooltipRenderer` falls back to `LookingAtClientSync.getOrRequest(pos)` when `accessor.getData()` has no `mek_data` (server without Jade).
- **WTHIT**: `mekanism.common.integration.lookingat.wthit` (upstream 26.3 plugin) plus `src/main/resources/wthit_plugins.json` (`entrypoints.common` = `MekanismWTHITPlugin`, `entrypoints.client` = `MekanismWTHITClientPlugin`). `WTHITTooltipRenderer` falls back to `LookingAtClientSync.getOrRequest(accessor.getPosition())` when server WTHIT data is absent.
- **Own looking-at sync channel**: `compat/network/LookingAtSync.java` registers `mekanism:looking_at_request` / `mekanism:looking_at_response` payloads (`LookingAtSync.init()` in `Mekanism.onInitialize`, client receiver via `ClientPayloads` → `LookingAtClientSync.register()`). Server computes `LookingAtUtils.addInfoOrRedirect(helper, level, pos, state, tile, true, true)` with distance/chunk checks and rate limiting, so client-only Jade/WTHIT works even when the server runs Mekanism without Jade/WTHIT.
- **CC: Tweaked**: `mekanism.common.integration.computercraft` (upstream classes adapted to Fabric `PeripheralLookup`). `ComputerCraftHelper.PERIPHERAL` is a Mekanism `BlockCapability` (`PeripheralLookup.ID`); `compat/integration/computer/ComputerCraftCompat.init()` checks `isModLoaded("computercraft")` and delegates to `ComputerCraftRegistration` (registers bounding-block capability proxying on the mod bus before `fireRegistration()`, `PeripheralLookup.get().registerFallback` → `CapabilityRegistry.queryBlock`, and `ComputerCraftAPI.registerAPIFactory` for `mekanismFilterHelper`). `ComputerCraftHelper` is loaded via `META-INF/services/mekanism.common.integration.computer.computercraft.IComputerCraftHelper`.
- **Trinkets (replaces Curios)**: `MekanismHooks` is overridden via `tools/overrides/java/mekanism/common/integration/MekanismHooks.java` so `curios` integration reports loaded for `curios`, `trinkets`, or `trinkets_updated`, and `getCuriosInventory` falls back to `CuriosCompatBridge.getInventory(entity)`. `CuriosCompatHelper` (`META-INF/services/mekanism.common.integration.curios.ICuriosHelper`) isolates all `eu.pb4.trinkets.*` classes in `TrinketsCuriosImpl` so classloading/ServiceLoader never fails when Trinkets is absent. Default slot assignment uses non-replacing item tags `data/trinkets/tags/item/chest/back.json` (jetpacks) and `feet/shoes.json` (Free Runners), which Trinkets Updated's default slot validator checks (`trinkets:<slotId>`).
- About 30 NeoForge events are never posted by the compat layer.
