package io.github.joelyeen.mekanismfabric.compat.datamaps;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;

/** Posted on the mod bus so data map types can register themselves into {@link DataMapStore}. */
public class RegisterDataMapTypesEvent extends Event {

    public void register(DataMapType<?, ?> type) {
        DataMapStore.registerType(type);
    }
}
