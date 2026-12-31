package io.github.joelyeen.mekanismfabric.compat.client.extensions.common;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.item.Item;

/** Client-side item hooks and their per-item registration table. */
public interface IClientItemExtensions {

    IClientItemExtensions DEFAULT = new IClientItemExtensions() {
    };

    static IClientItemExtensions of(Item item) {
        return item == null ? DEFAULT : Registry.ITEMS.getOrDefault(item, DEFAULT);
    }

    static void register(Item item, IClientItemExtensions extensions) {
        if (item != null && extensions != null) {
            Registry.ITEMS.put(item, extensions);
        }
    }

    final class Registry {
        static final Map<Item, IClientItemExtensions> ITEMS = Collections.synchronizedMap(new IdentityHashMap<>());

        private Registry() {
        }
    }
}
