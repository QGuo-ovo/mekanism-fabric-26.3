package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/** A capability queried on a block position, backed by a native Fabric {@link BlockApiLookup}. */
public final class BlockCapability<T, C> extends BaseCapability<T, C> {

    private static final Map<Identifier, BaseCapability<?, ?>> REGISTRY = BaseCapability.newRegistry();

    private final BlockApiLookup<T, C> lookup;

    public static <T, C> BlockCapability<T, C> create(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        return BaseCapability.intern(REGISTRY, name, typeClass, contextClass, BlockCapability::new);
    }

    public static <T> BlockCapability<T, Void> createVoid(Identifier name, Class<T> typeClass) {
        return create(name, typeClass, Void.class);
    }

    public static <T> BlockCapability<T, Direction> createSided(Identifier name, Class<T> typeClass) {
        return create(name, typeClass, Direction.class);
    }

    private BlockCapability(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        super(name, typeClass, contextClass);
        this.lookup = BlockApiLookup.get(name, typeClass, contextClass);
    }

    BlockApiLookup<T, C> lookup() {
        return lookup;
    }

    static List<BlockCapability<?, ?>> interned() {
        List<BlockCapability<?, ?>> result = new java.util.ArrayList<>(REGISTRY.size());
        for (BaseCapability<?, ?> cap : REGISTRY.values()) {
            result.add((BlockCapability<?, ?>) cap);
        }
        return result;
    }
}
