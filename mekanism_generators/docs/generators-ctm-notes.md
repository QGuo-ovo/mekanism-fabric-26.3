# Generators: connected textures

Implemented the same way as the base mod's multiblocks (replacement for the Connected Textures Mod): block state properties `ctm_down .. ctm_east` that track the neighbours of
the same connection group, per mask fallback models, and the dynamic client model `CtmBlockStateModel` (base) that reads the diagonals from the world and picks the tile.

## Pieces

| What | Where |
|---|---|
| Upstream data | `textures/block/<name>.png.mcmeta` (`ctm` section, `type` `CTM`, `connect_to`) and the 32x32 compact sheets `textures/ctm/<name>.png` (18 textures, copied by `tools/sync-generators.sh`) |
| Conversion | `tools/convert-ctm.py <assets/mekanismgenerators>` (called by `tools/sync-generators.sh` in the scratch tree that also holds the base `assets/mekanism` for the `mekanism:block/machine` parent). Writes `blockstates/<block>.json` (variants for every `ctm_*` combination), `models/block/ctm/**` (64 fallback/item/particle models per original model, wiped on each run) and `ctm_specs.json` |
| Checks in the script | `GROUPS` (block groups) must equal the groups derived from the mcmeta `connect_to` lists (none = the block itself), every CTM mcmeta must be used by a model of `BLOCKS` |
| Block properties | `GeneratorsCtm` (`src/main/java/io/github/joelyeen/mekanismgenerators`) registers the groups (`BlockType` based) through the base's `CtmConnections.registerAddonGroups`, called from `GeneratorsAddon.run()`; the base `BlockStateHelper` then adds the properties to those blocks |
| Client model | the base's `CtmClient` loads `/assets/mekanismgenerators/ctm_specs.json` (BASE-CHANGES.md sections 7 and 8) |
| Atlas | the sheets are `mekanismgenerators:ctm/<name>`, the unconnected base textures `mekanismgenerators:block/<name>`. The block atlas already covers `block/` for every namespace; `assets/minecraft/atlases/blocks.json` (this mod) adds the `ctm/` directory source (the base has the same one, merging the same source twice is harmless) so the sheets are in the atlas even without the base's entry |

## Groups (`mekanismgenerators:`)

| Group | Blocks | Textures |
|---|---|---|
| Turbine | `turbine_casing`, `turbine_valve`, `turbine_vent` | `turbine_casing`, `turbine_valve`, `turbine_vent` |
| Fission reactor | `fission_reactor_casing`, `fission_reactor_port` (modes input / output_coolant / output_waste), `fission_reactor_logic_adapter` | `fission_reactor_casing`, `..._port_input`, `..._port_output_coolant`, `..._port_output_waste`, `..._logic_adapter` |
| Fusion reactor | `fusion_reactor_frame`, `fusion_reactor_controller` (active), `fusion_reactor_logic_adapter`, `fusion_reactor_port` (active) | `reactor_frame`, `reactor_controller`, `reactor_controller_on`, `reactor_logic_adapter`, `reactor_port`, `reactor_port_output` |
| Reactor glass | `reactor_glass`, `laser_focus_matrix` (translucent sheets; the render layer follows the sprite transparency) | `reactor_glass`, `laser_focus_matrix` |
| Self only | `electromagnetic_coil`; `saturating_condenser` | `electromagnetic_coil`; `saturating_condenser` |

Not CTM upstream (plain models, no `ctm_*` properties): `turbine_rotor`, `fission_fuel_assembly`, `control_rod_assembly`, `rotational_complex`, all simple generators.

## Known limits

- Item models of the blocks keep the plain texture (like the base mod).
- The converter ignores the `rotation: 180` of the `up` face of `mekanism:block/machine` (fusion controller top), as the base's converter does for its machine style blocks.
- `BlockReactorGlass` / `BlockLaserFocusMatrix` still hide faces between each other through `skipRendering` (upstream behaviour).
- Adding a CTM block upstream: add it to `BLOCKS` and `GROUPS` in `tools/convert-ctm.py` and to `GeneratorsCtm`; the script fails if the mcmeta data disagrees.
