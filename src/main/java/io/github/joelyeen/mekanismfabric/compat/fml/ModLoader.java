package io.github.joelyeen.mekanismfabric.compat.fml;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;

/** Helper for posting events to the appropriate compat bus and accessing the loading mod list. */
public final class ModLoader {

    private ModLoader() {
    }

    /** Posts {@link IModBusEvent}s to the mod bus (where mod registration listeners live) and game events to the game bus. */
    public static <T extends Event> void postEvent(T event) {
        if (event instanceof IModBusEvent) {
            CompatBootstrap.MOD_BUS.post(event);
        } else {
            NeoForge.EVENT_BUS.post(event);
        }
    }

    public static ModList getLoadingModList() {
        return ModList.get();
    }
}
