package io.github.joelyeen.mekanismfabric.compat.capabilities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Supplies a capability for a block position; returns {@code null} when it does not apply. */
@FunctionalInterface
public interface IBlockCapabilityProvider<CAP, C> {

    @Nullable
    CAP getCapability(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity, C context);
}
