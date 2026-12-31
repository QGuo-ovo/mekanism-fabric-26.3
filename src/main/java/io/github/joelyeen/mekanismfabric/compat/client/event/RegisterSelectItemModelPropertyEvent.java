package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

public class RegisterSelectItemModelPropertyEvent extends Event implements IModBusEvent {

    public record Entry(Identifier id, Object type) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public void register(Identifier id, Object type) {
        entries.add(new Entry(id, type));
    }

    public List<Entry> entries() {
        return entries;
    }
}
