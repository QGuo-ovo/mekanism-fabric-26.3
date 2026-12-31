package io.github.joelyeen.mekanismfabric.compat.client.inject;

import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Position-aware model hooks backed by vanilla's {@link BlockStateModel} API. */
public interface IBlockStateModelExtension {

    default boolean hasMaterialFlag(BlockAndTintGetter level, BlockPos pos, BlockState state, int flag) {
        return ((BlockStateModel) this).hasMaterialFlag(flag);
    }

    default void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        ((BlockStateModel) this).collectParts(random, parts);
    }
}
