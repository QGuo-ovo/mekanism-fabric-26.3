package io.github.joelyeen.mekanismfabric.compat.bus;

/**
 * Root type of every event dispatched on an {@link IEventBus}.
 * Cancellation state is stored here and exposed through {@link ICancellableEvent}.
 */
public abstract class Event {

    boolean canceled;

    public Event() {
    }
}
