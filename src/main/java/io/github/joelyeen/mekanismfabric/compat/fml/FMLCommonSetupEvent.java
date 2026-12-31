package io.github.joelyeen.mekanismfabric.compat.fml;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.Objects;

/** Posted after all registration completes; enqueued work runs synchronously on the calling (main) thread. */
public class FMLCommonSetupEvent extends Event implements IModBusEvent {

    public void enqueueWork(Runnable work) {
        Objects.requireNonNull(work, "work").run();
    }
}
