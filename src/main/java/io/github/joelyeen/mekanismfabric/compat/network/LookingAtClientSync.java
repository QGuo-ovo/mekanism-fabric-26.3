package io.github.joelyeen.mekanismfabric.compat.network;

import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import mekanism.common.integration.lookingat.ILookingAtElement;
import mekanism.common.integration.lookingat.LookingAtElementType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Client side cache and requester for {@link LookingAtSync}. Only load this class on the client.
 * <p>
 * Both caches are bounded LRUs. A response is decoded exactly once when it arrives and the immutable element list is
 * cached, so hovering a block only does a hash lookup per frame instead of re-decoding the payload. Stale entries keep
 * being returned while a refresh request is in flight (the request is rate limited per target), so the tooltip does not
 * flicker when the data ages. Entries are keyed by dimension + position (or entity type + id) and dropped on join/leave.
 */
public final class LookingAtClientSync {

    private static final long REQUEST_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    /** Responses larger than this are ignored (the server caps them at the same value). */
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    private static final int MAX_BLOCK_ENTRIES = 256;
    private static final int MAX_ENTITY_ENTRIES = 128;
    private static final int MAX_REQUEST_ENTRIES = 512;

    private static final Map<BlockKey, CacheEntry> CACHE = newLru(MAX_BLOCK_ENTRIES);
    private static final Map<EntityKey, CacheEntry> ENTITY_CACHE = newLru(MAX_ENTITY_ENTRIES);
    /** Last request time per {@link BlockKey} or {@link EntityKey}. */
    private static final Map<Object, Long> LAST_REQUEST = newLru(MAX_REQUEST_ENTRIES);

    private record BlockKey(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private record EntityKey(ResourceKey<Level> dimension, int entityId, Identifier type) {
    }

    private static final class CacheEntry {

        final long receivedAtNanos;
        /** Immutable; empty means the server explicitly reported no elements (nothing to show). */
        final List<ILookingAtElement> decoded;

        CacheEntry(long receivedAtNanos, List<ILookingAtElement> decoded) {
            this.receivedAtNanos = receivedAtNanos;
            this.decoded = decoded;
        }
    }

    private LookingAtClientSync() {
    }

    private static <K, V> Map<K, V> newLru(int maxEntries) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxEntries;
            }
        };
    }

    /** Registers the clientbound receivers. Call from {@link ClientPayloads#registerAll()}. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LookingAtSync.LookingAtResponsePayload.TYPE, (payload, context) -> {
            Minecraft client = context.client();
            BlockPos pos = payload.pos();
            ResourceKey<Level> dimension = payload.dimension();
            byte[] data = payload.data();
            Level level = client.level;
            if (level == null || pos == null || dimension == null || data == null || data.length > MAX_RESPONSE_BYTES) {
                return;
            }
            List<ILookingAtElement> decoded = decode(data, level.registryAccess());
            synchronized (CACHE) {
                CACHE.put(new BlockKey(dimension, pos), new CacheEntry(System.nanoTime(), decoded));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(LookingAtSync.LookingAtEntityResponsePayload.TYPE, (payload, context) -> {
            Minecraft client = context.client();
            ResourceKey<Level> dimension = payload.dimension();
            Identifier entityType = payload.entityType();
            byte[] data = payload.data();
            Level level = client.level;
            if (level == null || dimension == null || entityType == null || data == null || data.length > MAX_RESPONSE_BYTES) {
                return;
            }
            List<ILookingAtElement> decoded = decode(data, level.registryAccess());
            synchronized (ENTITY_CACHE) {
                ENTITY_CACHE.put(new EntityKey(dimension, payload.entityId(), entityType), new CacheEntry(System.nanoTime(), decoded));
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    /** Drops all cached responses and throttle state (on new connections, disconnects and when leaving a dimension). */
    public static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
        synchronized (ENTITY_CACHE) {
            ENTITY_CACHE.clear();
        }
        synchronized (LAST_REQUEST) {
            LAST_REQUEST.clear();
        }
    }

    /**
     * Returns the latest known elements for the block at {@code pos} and (rate-limited) asks the server for a fresh copy
     * once the cached copy is older than the refresh interval. Returns {@code null} if nothing is known yet, the target is
     * not a Mekanism block (no request is sent for other blocks), or the server reported no elements.
     */
    public static @Nullable List<ILookingAtElement> getOrRequest(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || pos == null) {
            return null;
        }
        BlockKey key = new BlockKey(level.dimension(), pos);
        BlockState state = level.getBlockState(pos);
        BlockEntity tile = level.getBlockEntity(pos);
        if (!LookingAtSync.isMekanismTarget(state, tile)) {
            // Not owned by Mekanism (any more): never request, and drop a stale entry left by a replaced block
            synchronized (CACHE) {
                CACHE.remove(key);
            }
            return null;
        }
        long now = System.nanoTime();
        CacheEntry entry;
        synchronized (CACHE) {
            entry = CACHE.get(key);
        }
        if (entry == null || now - entry.receivedAtNanos >= REQUEST_INTERVAL_NANOS) {
            request(LookingAtSync.LookingAtRequestPayload.TYPE, key, new LookingAtSync.LookingAtRequestPayload(key.dimension(), pos), now);
        }
        return entry == null || entry.decoded.isEmpty() ? null : entry.decoded;
    }

    /**
     * Returns the latest known elements for the given entity and (rate-limited) asks the server for a fresh copy. Only
     * meaningful for entities Mekanism knows how to describe (the Robit); other entities simply resolve to {@code null}.
     */
    public static @Nullable List<ILookingAtElement> getOrRequestEntity(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || entity == null || entity.getId() < 0) {
            return null;
        }
        Identifier entityType = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (entityType == null) {
            return null;
        }
        EntityKey key = new EntityKey(level.dimension(), entity.getId(), entityType);
        long now = System.nanoTime();
        CacheEntry entry;
        synchronized (ENTITY_CACHE) {
            entry = ENTITY_CACHE.get(key);
        }
        if (entry == null || now - entry.receivedAtNanos >= REQUEST_INTERVAL_NANOS) {
            request(LookingAtSync.LookingAtEntityRequestPayload.TYPE, key, new LookingAtSync.LookingAtEntityRequestPayload(key.dimension(), key.entityId()), now);
        }
        return entry == null || entry.decoded.isEmpty() ? null : entry.decoded;
    }

    private static <T extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> void request(
          net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<T> type, Object key, T payload, long now) {
        try {
            if (!ClientPlayNetworking.canSend(type)) {
                return;
            }
            synchronized (LAST_REQUEST) {
                Long last = LAST_REQUEST.get(key);
                if (last != null && now - last < REQUEST_INTERVAL_NANOS) {
                    return;
                }
            }
            ClientPlayNetworking.send(payload);
            synchronized (LAST_REQUEST) {
                LAST_REQUEST.put(key, now);
            }
        } catch (RuntimeException ignored) {
            // Connection closing or channel not negotiated yet: do not consume the throttle window
        }
    }

    private static List<ILookingAtElement> decode(byte[] data, RegistryAccess registries) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), registries);
        try {
            List<ILookingAtElement> decoded = LookingAtElementType.ELEMENT_LIST_STREAM_CODEC.decode(buf);
            if (decoded == null || decoded.isEmpty()) {
                return List.of();
            }
            return List.copyOf(decoded);
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            buf.release();
        }
    }
}
