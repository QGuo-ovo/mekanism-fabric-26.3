# Mekanism 26.3 — Fabric Port (Core + Generators + Tools)

An unofficial Fabric port of [Mekanism](https://github.com/mekanism/Mekanism) (26.3 branch) and its Generators and Tools addons, packaged as three independent Fabric mods in one repository:

| Directory | Mod ID | Description |
|---|---|---|
| Root directory (`/`) | `mekanism` | Mekanism core — machines, energy, chemicals, fluids, MekaSuit, etc. |
| `mekanism_generators/` | `mekanismgenerators` | Generators — wind/solar/heat/bio/gas generators, turbine, fission & fusion reactors |
| `mekanism_tools/` | `mekanismtools` | Tools — Paxels, swords, spears, shields, armor (bronze/lapis/osmium/refined glowstone/refined obsidian/steel) |

- Minecraft: 26.3
- Java: 25
- Fabric Loader 0.20.1, Fabric API 0.167.0+26.3, Loom 1.19-SNAPSHOT, Gradle 9.8.2

## Building

Build in order — the two addons depend on the core jar in their `libs/` folder:

```bash
# 1. Core
./gradlew build
cp build/libs/mekanism-1.0.0.jar mekanism_generators/libs/mekanism-1.0.0.jar
cp build/libs/mekanism-1.0.0.jar mekanism_tools/libs/mekanism-1.0.0.jar

# 2. Generators
cd mekanism_generators && ./gradlew build

# 3. Tools
cd ../mekanism_tools && ./gradlew build
```

Outputs: `build/libs/mekanism-1.0.0.jar`, `mekanism_generators/build/libs/mekanismgenerators-1.0.0.jar`, `mekanism_tools/build/libs/mekanismtools-1.0.0.jar`.

Both addons hook into the core through the `mekanism_addon` / `mekanism_addon_client` entrypoints and share the core's compat layer (see `docs/PORTING.md` and `mekanism_generators/README.md`; `mekanism_tools` has no separate README).

## How the port works

Most Java source under `ported/java` is generated from upstream by `tools/port.py` (import rewrites, literal patches in `tools/rewrites.json`, hand-written overrides in `tools/overrides/java`). The Fabric glue — including a compat layer mimicking the NeoForge APIs Mekanism relies on (event buses, capabilities, transfers/transactions, data maps, fluid types, ...) — lives in `src/main/java/io/github/joelyeen/mekanismfabric`. Resources are converted from upstream by `tools/*.py` / `tools/sync-*.sh`.

Do not edit `ported/java` by hand. See `docs/PORTING.md` for the full workflow and design decisions.

## Status

- Core, Generators and Tools all build successfully with Gradle/Loom (Fabric Loader 0.20.1, MC 26.3).
- Server smoke test (Fabric 26.3 dedicated server, Java 25): all three mods load, Mixin phase passes, registries/datapacks load and the server reaches `Done (3.557s)!` with `mekanism`, `mekanismgenerators` and `mekanismtools` enabled.
- Multiplayer (dedicated server + remote client): joining works; the server syncs the full recipe map (`RecipeSync`, gzip-compressed JSON chunks) and the `SYNCED` configs (`ConfigSync`) to each player on login and after `/reload`, so recipe lookups and server-side settings work for LAN guests and dedicated-server players too.
- Jade integration (optional, compile-time only): ported upstream 26.3 `MekanismJadePlugin` (registered through Fabric's `jade` entrypoint) shows Mekanism energy (FE), fluid, chemical and progress information in Jade tooltips when Jade is installed. The Jade jar in `libs/` is a `compileOnly` dependency (CC-BY-NC-SA-4.0, Jade by Snownee) and is not bundled into the mod jar.
- Ore generation works: osmium, tin, lead, uranium, fluorite and salt placed features are attached to overworld biomes through Fabric data-driven biome modifiers (`data/mekanism/fabric/biome_modifier/`), replacing the NeoForge-only `neoforge/biome_modifier` files.
- Simplified Chinese (`zh_cn`) translations are complete for all three modules (100% of `en_us` keys, including config tooltips and Jade options).

### Optional ecosystem integrations

All third-party jars in `libs/` are `compileOnly` only (never bundled, never required in `fabric.mod.json` `depends`). None of the integrations require the host mod on the server except where noted:

- **JEI (`jei`)**: ported upstream JEI plugin (`MekanismJEI` for core, `GeneratorsJEI` for Generators, `ToolsJEI` for Tools), registered via Fabric's `jei_mod_plugin` entrypoint. Mekanism fluid gauges are exposed through a dedicated compat-`FluidStack` `IIngredientType` (`FluidStackHelper` / `FluidStackRenderer`). Note: JEI 31.25 on 26.3 also requires `mezz_config` at runtime.
- **EMI (`emi`)**: ported upstream EMI plugin for core (`MekanismEmi`) and Generators (`GeneratorsEmi`), registered via Fabric's `emi` entrypoint. Tested against the community 26.3 Fabric port **pf-emi** (`3.0.0+26.3+fabric`); upstream Mekanism Tools has no EMI plugin (its JEI entry only adds aliases), and Mekanism Additions is not part of this port.
- **Jade (`jade`) and WTHIT (`wthit`)**: Jade uses `MekanismJadePlugin`; WTHIT is registered through `wthit_plugins.json` (`MekanismWTHITPlugin` common + `MekanismWTHITClientPlugin` client). Both show energy, fluid and chemical tooltips. When the **server does not have Jade/WTHIT installed** (only Mekanism on server and client + Jade/WTHIT on client), a fallback channel (`LookingAtSync` / `LookingAtClientSync`, Mekanism's own payloads) supplies the same `LookingAtElement` list. Note: WTHIT 21.1.0 itself declares a dependency on `badpackets`.
- **CC: Tweaked (`computercraft`)**: `ComputerCraftCompat` (invoked from `Mekanism.onInitialize` only when `computercraft` is loaded) bridges Mekanism's computer-capable tile capabilities to Fabric's `PeripheralLookup` (including multiblock bounding blocks and side/capability cache checks) and registers the upstream `mekanismFilterHelper` Lua API factory. Machines that expose `@ComputerMethod` work as peripherals with no server-side config change beyond enabling computers as upstream.
- **Trinkets (`trinkets_updated` / `trinkets`)**: supports [Trinkets Updated](https://modrinth.com/mod/trinkets-updated) (package `eu.pb4.trinkets`, mod id `trinkets_updated`; legacy mod id `trinkets` also detected) in place of Curios. Jetpacks go into `#trinkets:chest/back` and Free Runners into `#trinkets:feet/shoes` via non-replacing tag JSONs, and packs assigning Mekanism gear to custom slots via Trinkets tags work natively. Flight, Free Runners step/fall effects, keybind mode switching, HUD indicator, charge pads, MekaSuit charge distribution and radiation resistance all read/write trinket inventories. Limitation: a Trinket 3D worn model renderer is not registered yet (gear functions correctly in trinket slots, but its 3D body model is not drawn on the player).

For reproducible offline/Gradle compilation of the `compileOnly` integration sources, place the following jars into `libs/` (gitignored, never pushed):

| Jar | Modrinth download |
| --- | --- |
| `Jade-mc26.3-Fabric-26.3.5.jar` | https://modrinth.com/mod/jade/version/26.3.5 (Fabric) |
| `jei-26.3-fabric-31.25.0.136.jar` | https://cdn.modrinth.com/data/u6dRKJwZ/versions/E9rh5OqA/jei-26.3-fabric-31.25.0.136.jar |
| `mezz_config-26.3-fabric-0.7.6.jar` | https://cdn.modrinth.com/data/7tEfOcA7/versions/MzGKWwYI/mezz_config-26.3-fabric-0.7.6.jar |
| `pf-emi-3.0.0+26.3+fabric.jar` | https://cdn.modrinth.com/data/TfSvU3a3/versions/fszSA6dU/3.0.0%2B26.3%2Bfabric.jar |
| `wthit-26.3-fabric-21.1.0.jar` | https://cdn.modrinth.com/data/6AQIaxuO/versions/egNmrjRn/wthit-26.3-fabric-21.1.0.jar |
| `badpackets-fabric-0.12.3.jar` | https://modrinth.com/mod/badpackets (version `1Gg68vyY`) |
| `cc-tweaked-26.3-fabric-1.122.0.jar` | https://cdn.modrinth.com/data/gu7yAYhd/versions/6Vr5Iwam/cc-tweaked-26.3-fabric-1.122.0.jar |
| `trinkets-4.2.1+26.3.jar` | https://cdn.modrinth.com/data/XaT8sLP6/versions/lVR1OKgV/trinkets-4.2.1%2B26.3.jar |

- See `mekanism_generators/README.md` and `docs/PORTING.md` for what has and has not been verified in-game. This is a port in progress, not a guaranteed-complete playable experience.

## Known issues / not done

- CraftTweaker integration is intentionally not ported (no 26.3 Fabric CraftTweaker host exists; omitted from scope).
- Not implemented: holiday variants, QIO per-slot and lit models, `RenderArmEvent`, item entity fluid motion.
- Trinket 3D worn model rendering on the player body is not registered yet (gear works functionally in Trinkets slots).
- Refined Glowstone armor glow rendering is degraded (see `mekanism_tools` port notes).

## License and credits

Released under the MIT License (see `LICENSE`, `LICENSE.upstream`, `NOTICE.md`).
Mekanism is created by Aidan C. Brady and the Mekanism contributors. The original Fabric core and Generators ports are by [joelyeen](https://github.com/joelyeen/mekanism_fabric). Code ported from Mekanism remains under its original MIT license.

## AI Disclosure

This port was produced with the assistance of AI tools. It is an unofficial, personal build and is not affiliated with or endorsed by the Mekanism team; no PRs or issues were submitted to the upstream `mekanism/Mekanism` repository.
