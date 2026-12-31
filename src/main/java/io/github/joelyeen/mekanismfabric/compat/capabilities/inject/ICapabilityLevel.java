package io.github.joelyeen.mekanismfabric.compat.capabilities.inject;

import io.github.joelyeen.mekanismfabric.compat.capabilities.BlockCapability;
import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityInvalidation;
import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Injected into {@link Level} for NeoForge-compatible block capability queries and invalidation. */
public interface ICapabilityLevel {

    @Nullable
    default <T, C> T getCapability(BlockCapability<T, C> capability, BlockPos pos, BlockState state, BlockEntity blockEntity, C context) {
        return CapabilityRegistry.queryBlock((Level) this, capability, pos, state, blockEntity, context);
    }

    @Nullable
    default <T, C> T getCapability(BlockCapability<T, C> capability, BlockPos pos, C context) {
        return getCapability(capability, pos, null, null, context);
    }

    default void invalidateCapabilities(BlockPos pos) {
        CapabilityInvalidation.invalidate((Level) this, pos);
    }
}
