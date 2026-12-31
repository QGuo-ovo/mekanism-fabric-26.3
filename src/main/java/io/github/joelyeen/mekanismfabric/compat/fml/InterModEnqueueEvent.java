package io.github.joelyeen.mekanismfabric.compat.fml;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.Objects;

/** Mod bus event after common setup for sending {@link InterModComms} messages; enqueued work runs immediately. */
public class InterModEnqueueEvent extends Event implements IModBusEvent {

    public void enqueueWork(Runnable work) {
        Objects.requireNonNull(work, "work").run();
    }
}
