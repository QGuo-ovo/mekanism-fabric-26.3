# Mekanism 26.3 — Fabric Port (Core + Generators + Tools)

An unofficial Fabric port of [Mekanism](https://github.com/mekanism/Mekanism) (26.3 branch) and its Generators and Tools addons, packaged as three independent Fabric mods in one repository:

| Directory | Mod ID | Description |
|---|---|---|
| Root directory (`/`) | `mekanism` | Mekanism core — machines, energy, chemicals, fluids, MekaSuit, etc. |
| `mekanism_generators/` | `mekanismgenerators` | Generators — wind/solar/heat/bio/gas generators, turbine, fission & fusion reactors |
| `mekanism_tools/` | `mekanismtools` | Tools — Paxels, swords, spears, shields, armor (bronze/lapis/osmium/refined glowstone/refined obsidian/steel) |

- Minecraft: 26.3
- Java: 25
- Fabric Loader 0.20.1, Fabric API 0.167.0+26.3, Loom 1.19.7, Gradle 9.8.2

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

Both addons hook into the core through the `mekanism_addon` / `mekanism_addon_client` entrypoints and share the core's compat layer (see `docs/PORTING.md` and each addon's README).

## How the port works

Most Java source under `ported/java` is generated from upstream by `tools/port.py` (import rewrites, literal patches in `tools/rewrites.json`, hand-written overrides in `tools/overrides/java`). The Fabric glue — including a compat layer mimicking the NeoForge APIs Mekanism relies on (event buses, capabilities, transfers/transactions, data maps, fluid types, ...) — lives in `src/main/java/io/github/joelyeen/mekanismfabric`. Resources are converted from upstream by `tools/*.py` / `tools/sync-*.sh`.

Do not edit `ported/java` by hand. See `docs/PORTING.md` for the full workflow and design decisions.

## Status

- Core, Generators and Tools all build successfully with Gradle/Loom (Fabric Loader 0.20.1, MC 26.3).
- Server smoke test (Fabric 26.3 dedicated server, Java 25): all three mods load, Mixin phase passes, registries/datapacks load and the server reaches `Done (3.557s)!` with `mekanism`, `mekanismgenerators` and `mekanismtools` enabled.
- Multiplayer (dedicated server + remote client): joining works; the server syncs the full recipe map (`RecipeSync`, gzip-compressed JSON chunks) and the `SYNCED` configs (`ConfigSync`) to each player on login and after `/reload`, so recipe lookups and server-side settings work for LAN guests and dedicated-server players too.
- Jade integration (optional, compile-time only): ported upstream 26.3 `MekanismJadePlugin` (registered through Fabric's `jade` entrypoint) shows Mekanism energy (FE), fluid, chemical and progress information in Jade tooltips when Jade is installed. The Jade jar in `libs/` is a `compileOnly` dependency (CC-BY-NC-SA-4.0, Jade by Snownee) and is not bundled into the mod jar.
- Simplified Chinese (`zh_cn`) translations are complete for all three modules (100% of `en_us` keys, including config tooltips and Jade options).
- See each project's README and `docs/PORTING.md` for what has and has not been verified in-game. This is a port in progress, not a guaranteed-complete playable experience.

## Known issues / not done

- Not implemented: recipe viewer integrations (JEI/EMI), holiday variants, QIO per-slot and lit models, `RenderArmEvent`, item entity fluid motion, `IEntityWithComplexSpawn` spawn packets (flamethrower flame mode is not sent to remote clients on spawn).
- Refined Glowstone armor glow rendering is degraded (see `mekanism_tools` port notes).

## License and credits

Released under the MIT License (see `LICENSE`, `LICENSE.upstream`, `NOTICE.md`).
Mekanism is created by Aidan C. Brady and the Mekanism contributors. The original Fabric core and Generators ports are by [joelyeen](https://github.com/joelyeen/mekanism_fabric). Code ported from Mekanism remains under its original MIT license.

## AI Disclosure

This port was produced with the assistance of AI tools. It is an unofficial, personal build and is not affiliated with or endorsed by the Mekanism team; no PRs or issues were submitted to the upstream `mekanism/Mekanism` repository.
