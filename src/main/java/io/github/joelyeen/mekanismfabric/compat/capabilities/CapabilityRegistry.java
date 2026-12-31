package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.lookup.v1.entity.EntityApiLookup;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Registry of capability providers bridged to Fabric's native {@link BlockApiLookup}, {@link ItemApiLookup} and
 * {@link EntityApiLookup}. Providers are consulted in registration order (block providers before block entity
 * providers) and the first non-null result wins. Providers registered through the event are exposed on the Fabric
 * lookups as ordered fallback providers so multiple providers per target are supported without losing later ones
 * to Fabric's one-provider-per-key map.
 */
public final class CapabilityRegistry {

    private static final Map<BlockCapability<?, ?>, Map<Block, List<IBlockCapabilityProvider<?, ?>>>> BLOCK_PROVIDERS = new IdentityHashMap<>();
    private static final Map<BlockCapability<?, ?>, Map<BlockEntityType<?>, List<ICapabilityProvider<?, ?, ?>>>> BLOCK_ENTITY_PROVIDERS = new IdentityHashMap<>();
    private static final Map<ItemCapability<?, ?>, Map<Item, List<ICapabilityProvider<ItemStack, ?, ?>>>> ITEM_PROVIDERS = new IdentityHashMap<>();
    private static final Map<EntityCapability<?, ?>, Map<EntityType<?>, List<ICapabilityProvider<Entity, ?, ?>>>> ENTITY_PROVIDERS = new IdentityHashMap<>();
    private static final Set<BlockCapability<?, ?>> PROXYABLE = Collections.newSetFromMap(new IdentityHashMap<>());

    private static volatile Snapshot snapshot;
    private static volatile boolean frozen;

    private CapabilityRegistry() {
    }

    // ---- registration ----

    private static void checkNotFrozen() {
        if (frozen) {
            throw new IllegalStateException("Capabilities have already been registered and frozen; register providers during RegisterCapabilitiesEvent only");
        }
    }

    static synchronized void addBlock(BlockCapability<?, ?> capability, IBlockCapabilityProvider<?, ?> provider, Block block) {
        checkNotFrozen();
        BLOCK_PROVIDERS.computeIfAbsent(capability, key -> new HashMap<>()).computeIfAbsent(block, key -> new ArrayList<>()).add(provider);
    }

    static synchronized void addBlockEntity(BlockCapability<?, ?> capability, ICapabilityProvider<?, ?, ?> provider, BlockEntityType<?> type) {
        checkNotFrozen();
        BLOCK_ENTITY_PROVIDERS.computeIfAbsent(capability, key -> new HashMap<>()).computeIfAbsent(type, key -> new ArrayList<>()).add(provider);
    }

    static synchronized void addItem(ItemCapability<?, ?> capability, ICapabilityProvider<ItemStack, ?, ?> provider, ItemLike item) {
        checkNotFrozen();
        ITEM_PROVIDERS.computeIfAbsent(capability, key -> new HashMap<>()).computeIfAbsent(item.asItem(), key -> new ArrayList<>()).add(provider);
    }

    static synchronized void addEntity(EntityCapability<?, ?> capability, ICapabilityProvider<Entity, ?, ?> provider, EntityType<?> type) {
        checkNotFrozen();
        ENTITY_PROVIDERS.computeIfAbsent(capability, key -> new HashMap<>()).computeIfAbsent(type, key -> new ArrayList<>()).add(provider);
    }

    static synchronized void markProxyable(BlockCapability<?, ?> capability) {
        checkNotFrozen();
        PROXYABLE.add(capability);
    }

    public static synchronized void freeze() {
        if (frozen) {
            return;
        }
        snapshot = new Snapshot(BLOCK_PROVIDERS, BLOCK_ENTITY_PROVIDERS, ITEM_PROVIDERS, ENTITY_PROVIDERS, PROXYABLE);
        //Expose every interned capability on its native Fabric lookup BEFORE marking the registry frozen,
        //so no thread can observe frozen lookups without their fallback providers installed.
        for (BlockCapability<?, ?> capability : BlockCapability.interned()) {
            registerBlockLookup(capability);
        }
        for (ItemCapability<?, ?> itemCapability : ItemCapability.interned()) {
            registerItemLookup(itemCapability);
        }
        for (EntityCapability<?, ?> entityCapability : EntityCapability.interned()) {
            registerEntityLookup(entityCapability);
        }
        frozen = true;
    }

    private static <T, C> void registerBlockLookup(BlockCapability<T, C> capability) {
        BlockApiLookup<T, C> lookup = capability.lookup();
        lookup.registerFallback((level, pos, state, blockEntity, context) -> queryBlockInternal(snapshot, level, capability, pos, state, blockEntity, context));
    }

    private static <T, C> void registerItemLookup(ItemCapability<T, C> capability) {
        ItemApiLookup<T, C> lookup = capability.lookup();
        lookup.registerFallback((stack, context) -> queryItemInternal(snapshot, stack, capability, context));
    }

    private static <T, C> void registerEntityLookup(EntityCapability<T, C> capability) {
        EntityApiLookup<T, C> lookup = capability.lookup();
        lookup.registerFallback((entity, context) -> queryEntityInternal(snapshot, entity, capability, context));
    }

    public static boolean isProxyable(BlockCapability<?, ?> capability) {
        Snapshot current = snapshot;
        if (current != null) {
            return current.proxyable.contains(capability);
        }
        synchronized (CapabilityRegistry.class) {
            return PROXYABLE.contains(capability);
        }
    }

    // ---- queries ----

    public static <T, C> T queryBlock(Level level, BlockCapability<T, C> capability, BlockPos pos, BlockState state, BlockEntity blockEntity, C context) {
        if (level == null || pos == null) {
            return null;
        }
        if (frozen) {
            //Native Fabric BlockApiLookup resolves missing state/block entity and runs our ordered fallback provider.
            return capability.lookup().find(level, pos, state, blockEntity, context);
        }
        Snapshot current = snapshot;
        if (state == null) {
            state = level.getBlockState(pos);
        }
        if (blockEntity == null && state.hasBlockEntity()) {
            blockEntity = level.getBlockEntity(pos);
        }
        return queryBlockInternal(current, level, capability, pos, state, blockEntity, context);
    }

    private static <T, C> T queryBlockInternal(Snapshot data, Level level, BlockCapability<T, C> capability, BlockPos pos, BlockState state,
          BlockEntity blockEntity, C context) {
        Map<Block, List<IBlockCapabilityProvider<?, ?>>> blockMap;
        Map<BlockEntityType<?>, List<ICapabilityProvider<?, ?, ?>>> beMap;
        if (data != null) {
            blockMap = data.blockProviders.get(capability);
            beMap = data.blockEntityProviders.get(capability);
        } else {
            synchronized (CapabilityRegistry.class) {
                blockMap = BLOCK_PROVIDERS.get(capability);
                beMap = BLOCK_ENTITY_PROVIDERS.get(capability);
                T preFreeze = queryBlockFromMaps(capability, blockMap, beMap, level, pos, state, blockEntity, context);
                return preFreeze;
            }
        }
        return queryBlockFromMaps(capability, blockMap, beMap, level, pos, state, blockEntity, context);
    }

    private static <T, C> T queryBlockFromMaps(BlockCapability<T, C> capability, Map<Block, List<IBlockCapabilityProvider<?, ?>>> blockMap,
          Map<BlockEntityType<?>, List<ICapabilityProvider<?, ?, ?>>> beMap, Level level, BlockPos pos, BlockState state, BlockEntity blockEntity, C context) {
        List<IBlockCapabilityProvider<?, ?>> blockProviders = blockMap == null ? List.of() : blockMap.getOrDefault(state.getBlock(), List.of());
        List<ICapabilityProvider<?, ?, ?>> beProviders = blockEntity == null || beMap == null
              ? List.of() : beMap.getOrDefault(blockEntity.getType(), List.of());

        T result = runBlockProviders(blockProviders, level, pos, state, blockEntity, context);
        if (result != null) {
            return result;
        }
        result = runBlockEntityProviders(beProviders, blockEntity, context);
        if (result != null) {
            return result;
        }
        boolean hasProviders = !blockProviders.isEmpty() || !beProviders.isEmpty();
        return hasProviders ? null : VanillaCapabilities.queryBlock(level, capability, pos, state, blockEntity, context);
    }

    @SuppressWarnings("unchecked")
    private static <T, C> T runBlockProviders(List<IBlockCapabilityProvider<?, ?>> providers, Level level, BlockPos pos, BlockState state,
          BlockEntity blockEntity, C context) {
        for (IBlockCapabilityProvider<?, ?> provider : providers) {
            T result = ((IBlockCapabilityProvider<T, C>) provider).getCapability(level, pos, state, blockEntity, context);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T, C> T runBlockEntityProviders(List<ICapabilityProvider<?, ?, ?>> providers, BlockEntity blockEntity, C context) {
        for (ICapabilityProvider<?, ?, ?> provider : providers) {
            T result = ((ICapabilityProvider<BlockEntity, C, T>) provider).getCapability(blockEntity, context);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    public static <T, C> T queryEntity(Entity entity, EntityCapability<T, C> capability, C context) {
        if (entity == null) {
            return null;
        }
        if (frozen) {
            return capability.lookup().find(entity, context);
        }
        return queryEntityInternal(snapshot, entity, capability, context);
    }

    private static <T, C> T queryEntityInternal(Snapshot data, Entity entity, EntityCapability<T, C> capability, C context) {
        Map<EntityType<?>, List<ICapabilityProvider<Entity, ?, ?>>> byType;
        List<ICapabilityProvider<Entity, ?, ?>> providers;
        if (data != null) {
            byType = data.entityProviders.get(capability);
            providers = byType == null ? List.of() : byType.getOrDefault(entity.getType(), List.of());
        } else {
            synchronized (CapabilityRegistry.class) {
                byType = ENTITY_PROVIDERS.get(capability);
                providers = byType == null ? List.of() : List.copyOf(byType.getOrDefault(entity.getType(), List.of()));
            }
        }
        T result = runEntityProviders(providers, entity, context);
        return result != null ? result : VanillaCapabilities.queryEntity(entity, capability, context);
    }

    @SuppressWarnings("unchecked")
    private static <T, C> T runEntityProviders(List<ICapabilityProvider<Entity, ?, ?>> providers, Entity entity, C context) {
        for (ICapabilityProvider<Entity, ?, ?> provider : providers) {
            T result = ((ICapabilityProvider<Entity, C, T>) provider).getCapability(entity, context);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    public static <T, C> T queryItem(ItemStack stack, ItemCapability<T, C> capability, C context) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (frozen) {
            return capability.lookup().find(stack, context);
        }
        return queryItemInternal(snapshot, stack, capability, context);
    }

    private static <T, C> T queryItemInternal(Snapshot data, ItemStack stack, ItemCapability<T, C> capability, C context) {
        List<ICapabilityProvider<ItemStack, ?, ?>> providers;
        if (data != null) {
            Map<Item, List<ICapabilityProvider<ItemStack, ?, ?>>> byItem = data.itemProviders.get(capability);
            providers = byItem == null ? List.of() : byItem.getOrDefault(stack.getItem(), List.of());
        } else {
            synchronized (CapabilityRegistry.class) {
                Map<Item, List<ICapabilityProvider<ItemStack, ?, ?>>> byItem = ITEM_PROVIDERS.get(capability);
                List<ICapabilityProvider<ItemStack, ?, ?>> found = byItem == null ? List.of() : byItem.get(stack.getItem());
                providers = found == null ? List.of() : List.copyOf(found);
            }
        }
        T result = runItemProviders(providers, stack, context);
        return result != null ? result : VanillaCapabilities.queryItem(stack, capability, context);
    }

    @SuppressWarnings("unchecked")
    private static <T, C> T runItemProviders(List<ICapabilityProvider<ItemStack, ?, ?>> providers, ItemStack stack, C context) {
        for (ICapabilityProvider<ItemStack, ?, ?> provider : providers) {
            T result = ((ICapabilityProvider<ItemStack, C, T>) provider).getCapability(stack, context);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    /** One-time summary of chemical handler providers, called by bootstrap after capability registration. */
    public static void logChemicalSummary() {
        int types = 0;
        StringBuilder interesting = new StringBuilder();
        synchronized (CapabilityRegistry.class) {
            for (Map.Entry<BlockCapability<?, ?>, Map<BlockEntityType<?>, List<ICapabilityProvider<?, ?, ?>>>> entry : BLOCK_ENTITY_PROVIDERS.entrySet()) {
                if (!"chemical_handler".equals(entry.getKey().name().getPath())) {
                    continue;
                }
                types += entry.getValue().size();
                for (BlockEntityType<?> type : entry.getValue().keySet()) {
                    String id = String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type));
                    if (id.contains("chemical_tank") || id.contains("pressurized_tube") || id.contains("isotopic_centrifuge")) {
                        interesting.append(id).append(' ');
                    }
                }
            }
        }
        io.github.joelyeen.mekanismfabric.compat.Diag.log("cap-chem-summary",
              "chemical handler providers registered for {} block entity types; tanks/tubes/centrifuge among them: {}", types, interesting);
    }

    /** Immutable snapshot of the frozen provider tables for lock-free lookup. */
    private static final class Snapshot {

        final Map<BlockCapability<?, ?>, Map<Block, List<IBlockCapabilityProvider<?, ?>>>> blockProviders;
        final Map<BlockCapability<?, ?>, Map<BlockEntityType<?>, List<ICapabilityProvider<?, ?, ?>>>> blockEntityProviders;
        final Map<ItemCapability<?, ?>, Map<Item, List<ICapabilityProvider<ItemStack, ?, ?>>>> itemProviders;
        final Map<EntityCapability<?, ?>, Map<EntityType<?>, List<ICapabilityProvider<Entity, ?, ?>>>> entityProviders;
        final Set<BlockCapability<?, ?>> proxyable;

        Snapshot(Map<BlockCapability<?, ?>, Map<Block, List<IBlockCapabilityProvider<?, ?>>>> block,
                 Map<BlockCapability<?, ?>, Map<BlockEntityType<?>, List<ICapabilityProvider<?, ?, ?>>>> blockEntity,
                 Map<ItemCapability<?, ?>, Map<Item, List<ICapabilityProvider<ItemStack, ?, ?>>>> item,
                 Map<EntityCapability<?, ?>, Map<EntityType<?>, List<ICapabilityProvider<Entity, ?, ?>>>> entity,
                 Set<BlockCapability<?, ?>> proxyableSet) {
            this.blockProviders = freezeMap(block);
            this.blockEntityProviders = freezeMap(blockEntity);
            this.itemProviders = freezeMap(item);
            this.entityProviders = freezeMap(entity);
            this.proxyable = Set.copyOf(proxyableSet);
        }

        private static <C, K, P> Map<C, Map<K, List<P>>> freezeMap(Map<C, Map<K, List<P>>> source) {
            Map<C, Map<K, List<P>>> outer = new IdentityHashMap<>(source.size());
            for (Map.Entry<C, Map<K, List<P>>> entry : source.entrySet()) {
                Map<K, List<P>> inner = new HashMap<>(entry.getValue().size());
                for (Map.Entry<K, List<P>> innerEntry : entry.getValue().entrySet()) {
                    inner.put(innerEntry.getKey(), List.copyOf(innerEntry.getValue()));
                }
                outer.put(entry.getKey(), Collections.unmodifiableMap(inner));
            }
            return Collections.unmodifiableMap(outer);
        }
    }
}
