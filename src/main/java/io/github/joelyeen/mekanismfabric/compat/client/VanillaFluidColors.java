package io.github.joelyeen.mekanismfabric.compat.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/** Resolves GUI-safe ARGB colours for vanilla fluids, including biome-dependent water. */
public final class VanillaFluidColors {

    public static final int DEFAULT_WATER = 0xFF3F76E4;

    private VanillaFluidColors() {
    }

    public static int color(Fluid fluid, BlockTintSource tintSource) {
        BlockState state = fluid.defaultFluidState().createLegacyBlock();
        int color = tintSource.color(state);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.player != null) {
            try {
                color = tintSource.colorInWorld(state, minecraft.level, minecraft.player.blockPosition());
            } catch (RuntimeException ignored) {
                // Use the state-only colour when biome tint resolution is unavailable.
            }
        }
        if ((color & 0xFFFFFF) == 0xFFFFFF && fluid.defaultFluidState().is(FluidTags.WATER)) {
            return DEFAULT_WATER;
        }
        return 0xFF000000 | (color & 0xFFFFFF);
    }
}
