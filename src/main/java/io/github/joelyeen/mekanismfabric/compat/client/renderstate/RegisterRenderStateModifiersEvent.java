package io.github.joelyeen.mekanismfabric.compat.client.renderstate;

import com.google.common.reflect.TypeToken;
import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** Registers modifiers that run after an entity render state is extracted. */
public class RegisterRenderStateModifiersEvent extends Event implements IModBusEvent {

    public record Entry(TypeToken<?> rendererType, BiConsumer<?, ?> modifier) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public <R, E, S> void registerEntityModifier(TypeToken<R> rendererType, BiConsumer<E, S> modifier) {
        entries.add(new Entry(rendererType, modifier));
    }

    public List<Entry> entries() {
        return entries;
    }
}
