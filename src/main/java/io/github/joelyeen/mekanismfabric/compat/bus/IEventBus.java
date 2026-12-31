package io.github.joelyeen.mekanismfabric.compat.bus;

import java.util.function.Consumer;

/**
 * Synchronous event bus contract shared by the game bus and the mod bus.
 */
public interface IEventBus {

    <T extends Event> void addListener(Class<T> eventType, Consumer<T> listener);

    <T extends Event> void addListener(EventPriority priority, Class<T> eventType, Consumer<T> listener);

    /**
     * Registers a class (its static {@link SubscribeEvent} methods) or an object instance
     * (its instance {@link SubscribeEvent} methods).
     */
    void register(Object target);

    /** Dispatches {@code event} to matching listeners and returns it (possibly cancelled or mutated). */
    <T extends Event> T post(T event);
}
