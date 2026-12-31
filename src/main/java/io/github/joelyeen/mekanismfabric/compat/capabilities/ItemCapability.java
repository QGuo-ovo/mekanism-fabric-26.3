package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.minecraft.resources.Identifier;

/** A capability queried on an item stack, backed by a native Fabric {@link ItemApiLookup}. */
public final class ItemCapability<T, C> extends BaseCapability<T, C> {

    private static final Map<Identifier, BaseCapability<?, ?>> REGISTRY = BaseCapability.newRegistry();

    private final ItemApiLookup<T, C> lookup;

    public static <T, C> ItemCapability<T, C> create(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        return BaseCapability.intern(REGISTRY, name, typeClass, contextClass, ItemCapability::new);
    }

    public static <T> ItemCapability<T, Void> createVoid(Identifier name, Class<T> typeClass) {
        return create(name, typeClass, Void.class);
    }

    private ItemCapability(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        super(name, typeClass, contextClass);
        this.lookup = ItemApiLookup.get(name, typeClass, contextClass);
    }

    ItemApiLookup<T, C> lookup() {
        return lookup;
    }

    static List<ItemCapability<?, ?>> interned() {
        List<ItemCapability<?, ?>> result = new java.util.ArrayList<>(REGISTRY.size());
        for (BaseCapability<?, ?> cap : REGISTRY.values()) {
            result.add((ItemCapability<?, ?>) cap);
        }
        return result;
    }
}
