package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.lookup.v1.entity.EntityApiLookup;
import net.minecraft.resources.Identifier;

/** A capability queried on an entity, backed by a native Fabric {@link EntityApiLookup}. */
public final class EntityCapability<T, C> extends BaseCapability<T, C> {

    private static final Map<Identifier, BaseCapability<?, ?>> REGISTRY = BaseCapability.newRegistry();

    private final EntityApiLookup<T, C> lookup;

    public static <T, C> EntityCapability<T, C> create(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        return BaseCapability.intern(REGISTRY, name, typeClass, contextClass, EntityCapability::new);
    }

    public static <T> EntityCapability<T, Void> createVoid(Identifier name, Class<T> typeClass) {
        return create(name, typeClass, Void.class);
    }

    private EntityCapability(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        super(name, typeClass, contextClass);
        this.lookup = EntityApiLookup.get(name, typeClass, contextClass);
    }

    EntityApiLookup<T, C> lookup() {
        return lookup;
    }

    static List<EntityCapability<?, ?>> interned() {
        List<EntityCapability<?, ?>> result = new java.util.ArrayList<>(REGISTRY.size());
        for (BaseCapability<?, ?> cap : REGISTRY.values()) {
            result.add((EntityCapability<?, ?>) cap);
        }
        return result;
    }
}
