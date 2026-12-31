package io.github.joelyeen.mekanismfabric.compat.capabilities;

import org.jspecify.annotations.Nullable;

/** Supplies a capability for a block entity, item stack or entity and context; {@code null} means unavailable. */
@FunctionalInterface
public interface ICapabilityProvider<T, C, CAP> {

    @Nullable
    CAP getCapability(T object, C context);
}
