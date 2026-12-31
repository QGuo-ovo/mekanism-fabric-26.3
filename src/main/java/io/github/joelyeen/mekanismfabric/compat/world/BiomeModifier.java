package io.github.joelyeen.mekanismfabric.compat.world;

import com.mojang.serialization.MapCodec;

/**
 * A biome modifier with a serializable {@link #codec()}. Mekanism's own ore generation uses native Fabric datapack
 * biome modifier JSONs; use {@link BiomeModifiers#apply(BiomeModifier)} only for programmatic modifiers that are not
 * already backed by datapack JSONs.
 */
public interface BiomeModifier {

    MapCodec<? extends BiomeModifier> codec();
}
