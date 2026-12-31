package io.github.joelyeen.mekanismfabric.compat.bus;

/**
 * Implemented by events that listeners are allowed to cancel.
 */
public interface ICancellableEvent {

    default boolean isCanceled() {
        return ((Event) this).canceled;
    }

    default void setCanceled(boolean canceled) {
        ((Event) this).canceled = canceled;
    }
}
