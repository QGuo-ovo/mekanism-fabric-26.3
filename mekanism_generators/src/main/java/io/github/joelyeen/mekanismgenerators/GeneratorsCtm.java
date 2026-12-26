package io.github.joelyeen.mekanismgenerators;

import io.github.joelyeen.mekanismfabric.ctm.CtmConnections;
import java.util.List;
import mekanism.common.content.blocktype.BlockType;
import mekanism.generators.common.registries.GeneratorsBlockTypes;

/**
 * Connected textures of the generators multiblocks (replacement for the Connected Textures Mod upstream relies on), on top of the base mod's {@link CtmConnections}.
 * <p>
 * The groups are the {@code connect_to} lists of the upstream {@code textures/block/*.png.mcmeta} files (a texture without a list only connects to its own block) and
 * are mirrored by {@code GROUPS} in {@code tools/convert-ctm.py}, which fails when the mcmeta files and that table disagree. A block that is in a group gets the six
 * {@code ctm_*} block state properties (added by the base mod's {@code BlockStateHelper} while the block is constructed, so this must be registered before the first
 * generators block is constructed: it is called from {@link GeneratorsAddon}, i.e. before registration fires). The generated blockstates, per mask models and
 * {@code assets/mekanismgenerators/ctm_specs.json} come from {@code tools/convert-ctm.py}; {@code ctm.client.CtmClient} of the base mod reads the specs of every namespace.
 * <p>
 * Not connected (no CTM upstream): turbine rotor and blades, rotational complex, fission fuel assembly, control rod assembly, all simple generators.
 */
final class GeneratorsCtm {

    private GeneratorsCtm() {
    }

    static void register() {
        //The supplier runs lazily (first block construction), when the block type constants may be touched
        CtmConnections.registerAddonGroups(() -> List.of(
              //Industrial turbine
              List.<BlockType>of(GeneratorsBlockTypes.TURBINE_CASING, GeneratorsBlockTypes.TURBINE_VALVE, GeneratorsBlockTypes.TURBINE_VENT),
              //Fission reactor
              List.<BlockType>of(GeneratorsBlockTypes.FISSION_REACTOR_CASING, GeneratorsBlockTypes.FISSION_REACTOR_PORT, GeneratorsBlockTypes.FISSION_REACTOR_LOGIC_ADAPTER),
              //Fusion reactor
              List.<BlockType>of(GeneratorsBlockTypes.FUSION_REACTOR_FRAME, GeneratorsBlockTypes.FUSION_REACTOR_CONTROLLER, GeneratorsBlockTypes.FUSION_REACTOR_LOGIC_ADAPTER,
                    GeneratorsBlockTypes.FUSION_REACTOR_PORT),
              //Reactor glass and laser focus matrix connect to each other (translucent)
              List.<BlockType>of(GeneratorsBlockTypes.REACTOR_GLASS, GeneratorsBlockTypes.LASER_FOCUS_MATRIX),
              //No connect_to upstream: only connect to themselves
              List.<BlockType>of(GeneratorsBlockTypes.ELECTROMAGNETIC_COIL),
              List.<BlockType>of(GeneratorsBlockTypes.SATURATING_CONDENSER)
        ));
    }
}
