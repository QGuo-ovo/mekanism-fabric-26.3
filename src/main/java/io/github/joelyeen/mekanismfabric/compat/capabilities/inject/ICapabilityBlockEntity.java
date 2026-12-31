package io.github.joelyeen.mekanismfabric.compat.capabilities.inject;

import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityInvalidation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Injected into {@link BlockEntity} for NeoForge-compatible capability invalidation. */
public interface ICapabilityBlockEntity {

    default void invalidateCapabilities() {
        BlockEntity self = (BlockEntity) this;
        Level level = self.getLevel();
        if (level != null) {
            CapabilityInvalidation.invalidate(level, self.getBlockPos());
        }
    }
}
