package io.github.joelyeen.mekanismfabric.compat;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IEventBus;
import io.github.joelyeen.mekanismfabric.compat.bus.SimpleEventBus;

/**
 * Holder of the global NeoForge-style game event bus.
 * Use {@code CompatBootstrap.MOD_BUS} for mod lifecycle / registration bus events.
 */
public final class NeoForge {

    public static final IEventBus EVENT_BUS = new SimpleEventBus();

    private NeoForge() {
    }

    /** Cached, allocation-free check for hot call sites that want to skip constructing an event nobody subscribes to. */
    public static boolean hasListeners(Class<? extends Event> eventClass) {
        return !(EVENT_BUS instanceof SimpleEventBus bus) || bus.hasListeners(eventClass);
    }
}
