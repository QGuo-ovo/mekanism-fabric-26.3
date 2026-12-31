package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import io.github.joelyeen.mekanismfabric.compat.client.IItemDecorator;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.level.ItemLike;

/** Mod-bus event for registering per-item {@link IItemDecorator}s, applied through Fabric's item decoration extraction callback. */
public class RegisterItemDecorationsEvent extends Event implements IModBusEvent {

    public record Entry(ItemLike item, IItemDecorator decorator) {
        public Entry {
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(decorator, "decorator");
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void register(ItemLike item, IItemDecorator decorator) {
        entries.add(new Entry(item, decorator));
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }
}
