package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.common.damagesource.DamageContainer;

/** Extension hooks on {@code LivingEntity}. */
public interface ILivingEntityExtension {

    default void onDamageTaken(DamageContainer damageContainer) {
    }
}
