package io.github.joelyeen.mekanismfabric.compat.fml;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.Objects;

/** Posted on the client after mod construction and registration. */
public class FMLClientSetupEvent extends Event implements IModBusEvent {

    public void enqueueWork(Runnable work) {
        Objects.requireNonNull(work, "work").run();
    }
}
