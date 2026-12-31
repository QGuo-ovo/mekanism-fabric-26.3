package io.github.joelyeen.mekanismfabric.compat.network;

import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import mekanism.common.integration.lookingat.ILookingAtElement;
import mekanism.common.integration.lookingat.LookingAtElementType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Client side bounded LRU cache and rate-limited requester for {@link LookingAtSync}. Only load this class on the client.
 * <p>
 * Responses are decoded once on the client main thread ({@code context.client().execute(...)}) into immutable element
 * lists. Hovering only reads the cache and rate-limits refresh requests (250ms per target), returning stale data while a
 * refresh is in flight to prevent tooltip flicker.
 */
public final class LookingAtClientSync {

    private static final long REQUEST_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    private static final int MAX_BLOCK_ENTRIES = 256;
    private static final int MAX_ENTITY_ENTRIES = 128;
    private static final int MAX_REQUEST_ENTRIES = 512;
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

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
        /** Immutable; empty means the server explicitly reported no elements. */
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
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        ClientPlayNetworking.registerGlobalReceiver(LookingAtSync.LookingAtResponsePayload.TYPE, (payload, context) -> {
            Minecraft client = context.client();
            client.execute(() -> {
                Level level = client.level;
                BlockPos pos = payload.pos();
                ResourceKey<Level> dimension = payload.dimension();
                byte[] data = payload.data();
                if (level == null || pos == null || dimension == null || data == null || data.length > MAX_RESPONSE_BYTES) {
                    return;
                }
                List<ILookingAtElement> decoded = decode(data, level.registryAccess());
                if (decoded != null) {
                    synchronized (CACHE) {
                        CACHE.put(new BlockKey(dimension, pos), new CacheEntry(System.nanoTime(), decoded));
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(LookingAtSync.LookingAtEntityResponsePayload.TYPE, (payload, context) -> {
            Minecraft client = context.client();
            client.execute(() -> {
                Level level = client.level;
                ResourceKey<Level> dimension = payload.dimension();
                Identifier entityType = payload.entityType();
                byte[] data = payload.data();
                if (level == null || dimension == null || entityType == null || data == null || data.length > MAX_RESPONSE_BYTES) {
                    return;
                }
                List<ILookingAtElement> decoded = decode(data, level.registryAccess());
                if (decoded != null) {
                    synchronized (ENTITY_CACHE) {
                        ENTITY_CACHE.put(new EntityKey(dimension, payload.entityId(), entityType), new CacheEntry(System.nanoTime(), decoded));
                    }
                }
            });
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    /** Drops all cached responses and throttle state. */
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
     * Returns the latest known elements for the block at {@code pos} and (rate-limited) asks the server for a fresh copy.
     * Returns {@code null} if nothing is known yet, the block is not a Mekanism block, or the server reported no elements.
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

    /** Returns the latest known elements for the given entity and (rate-limited) asks the server for a fresh copy. */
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
            request(LookingAtSync.LookingAtEntityRequestPayload.TYPE, key,
                  new LookingAtSync.LookingAtEntityRequestPayload(key.dimension(), key.entityId()), now);
        }
        return entry == null || entry.decoded.isEmpty() ? null : entry.decoded;
    }

    private static <T extends CustomPacketPayload> void request(CustomPacketPayload.Type<T> type, Object key, T payload, long now) {
        try {
            if (!ClientPlayNetworking.canSend(type)) {
                return;
            }
            synchronized (LAST_REQUEST) {
                Long last = LAST_REQUEST.get(key);
                if (last != null && now - last < REQUEST_INTERVAL_NANOS) {
                    return;
                }
                LAST_REQUEST.put(key, now);
            }
            ClientPlayNetworking.send(payload);
        } catch (RuntimeException ignored) {
            // Connection closing or channel not negotiated yet: do not fail the tooltip query
        }
    }

    private static @Nullable List<ILookingAtElement> decode(byte[] data, RegistryAccess registries) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), registries);
        try {
            List<ILookingAtElement> decoded = LookingAtElementType.ELEMENT_LIST_STREAM_CODEC.decode(buf);
            return decoded == null || decoded.isEmpty() ? List.of() : List.copyOf(decoded);
        } catch (RuntimeException e) {
            return null;
        } finally {
            buf.release();
        }
    }
}
