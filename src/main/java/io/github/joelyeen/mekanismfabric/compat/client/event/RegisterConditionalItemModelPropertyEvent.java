package io.github.joelyeen.mekanismfabric.compat.client.event;

import com.mojang.serialization.MapCodec;
import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

public class RegisterConditionalItemModelPropertyEvent extends Event implements IModBusEvent {

    public record Entry(Identifier id, MapCodec<?> codec) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public void register(Identifier id, MapCodec<?> codec) {
        entries.add(new Entry(id, codec));
    }

    public List<Entry> entries() {
        return entries;
    }
}
