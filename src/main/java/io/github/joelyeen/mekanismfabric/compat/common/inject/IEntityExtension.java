package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.common.FakePlayer;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidPhysics;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import net.minecraft.world.entity.Entity;

/** Extension hooks on {@code Entity}. */
public interface IEntityExtension {

    default void onRemovedFromLevel() {
    }

    default void onAddedToLevel() {
    }

    default double getFluidHeight(FluidType type) {
        return FluidPhysics.getHeight((Entity) this, type);
    }

    default boolean isFakePlayer() {
        return this instanceof FakePlayer;
    }
}
