package io.github.joelyeen.mekanismfabric.compat.capabilities.inject;

import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityRegistry;
import io.github.joelyeen.mekanismfabric.compat.capabilities.EntityCapability;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** Injected into {@link Entity} for NeoForge-compatible entity capability queries. */
public interface ICapabilityEntity {

    @Nullable
    default <T, C> T getCapability(EntityCapability<T, C> capability, C context) {
        return CapabilityRegistry.queryEntity((Entity) this, capability, context);
    }

    @Nullable
    default <T> T getCapability(EntityCapability<T, Void> capability) {
        return getCapability(capability, null);
    }
}
