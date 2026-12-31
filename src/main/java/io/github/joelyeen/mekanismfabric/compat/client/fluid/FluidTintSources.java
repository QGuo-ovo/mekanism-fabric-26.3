package io.github.joelyeen.mekanismfabric.compat.client.fluid;

import net.minecraft.client.color.block.BlockTintSource;

/** Factory methods for fluid block tint sources. */
public final class FluidTintSources {

    private FluidTintSources() {
    }

    public static BlockTintSource constant(int color) {
        return state -> color & 0xFFFFFF;
    }
}
