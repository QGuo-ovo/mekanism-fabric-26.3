package mekanism.generators.client.model;

import io.github.joelyeen.mekanismfabric.compat.client.model.obj.ObjArmorModels;
import mekanism.client.model.BaseModelCache;
import mekanism.generators.common.MekanismGenerators;
import net.minecraft.resources.Identifier;

/**
 * Fabric port: the wind generator mast and blades are OBJ models (NeoForge's {@code neoforge:obj} loader). They are not registered as baked
 * standalone models here (vanilla would bake an empty model from the json); the OBJ files are read by
 * {@link ObjArmorModels#getBlock(Identifier)} and drawn as custom geometry by {@code RenderWindGenerator}/{@code RenderWindGeneratorItem}.
 */
public class GeneratorsModelCache extends BaseModelCache {

    private static final Identifier WIND_GENERATOR_BLADES_ID = MekanismGenerators.rl("block/wind_generator_blades");
    /// Json written by tools/convert-models.py from the OBJ child of the composite {@code block/wind_generator} model.
    private static final Identifier WIND_GENERATOR_MAST_ID = MekanismGenerators.rl("block/wind_generator_mast");

    public static final GeneratorsModelCache INSTANCE = new GeneratorsModelCache();

    private GeneratorsModelCache() {
        super(MekanismGenerators.MODID);
    }

    /// The rotating blades, centred on the hub (offset {@code RenderWindGenerator.BLADE_OFFSET} from the block corner), facing north.
    public ObjArmorModels.Model windGeneratorBlades() {
        return ObjArmorModels.getBlock(WIND_GENERATOR_BLADES_ID);
    }

    /// The mast (the part of the block model above the base), in block space for a generator facing north.
    public ObjArmorModels.Model windGeneratorMast() {
        return ObjArmorModels.getBlock(WIND_GENERATOR_MAST_ID);
    }
}
