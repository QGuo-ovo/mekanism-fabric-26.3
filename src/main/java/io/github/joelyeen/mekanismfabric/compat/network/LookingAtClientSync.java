package io.github.joelyeen.mekanismfabric.compat.network;

import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mekanism.common.integration.lookingat.ILookingAtElement;
import mekanism.common.integration.lookingat.LookingAtElementType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.jspecify.annotations.Nullable;

/**
 * Client side cache and requester for {@link LookingAtSync}. Only load this class on the client.
 */
public final class LookingAtClientSync {

    private static final long REQUEST_INTERVAL_MS = 250;
    private static final long CACHE_TTL_MS = 10_000;
    private static final Map<BlockPos, CacheEntry> CACHE = new HashMap<>();
    private static final Map<BlockPos, Long> LAST_REQUEST = new HashMap<>();

    private record CacheEntry(byte[] data, long receivedAt) {
    }

    private LookingAtClientSync() {
    }

    /** Registers the clientbound receiver. Call from {@link ClientPayloads#registerAll()}. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LookingAtSync.LookingAtResponsePayload.TYPE, (payload, context) -> {
            long now = System.currentTimeMillis();
            synchronized (CACHE) {
                CACHE.put(payload.pos(), new CacheEntry(payload.data(), now));
                if (CACHE.size() > 256) {
                    CACHE.entrySet().removeIf(e -> now - e.getValue().receivedAt() > CACHE_TTL_MS);
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    private static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
        synchronized (LAST_REQUEST) {
            LAST_REQUEST.clear();
        }
    }

    /**
     * Returns the latest known elements for {@code pos} and (rate-limited) asks the server for a fresh copy so that
     * subsequent frames update. Returns {@code null} if nothing has been received yet or the server cannot handle it.
     */
    public static @Nullable List<ILookingAtElement> getOrRequest(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || pos == null) {
            return null;
        }
        request(pos);
        byte[] data;
        synchronized (CACHE) {
            CacheEntry entry = CACHE.get(pos);
            if (entry == null || System.currentTimeMillis() - entry.receivedAt() > CACHE_TTL_MS) {
                return null;
            }
            data = entry.data();
        }
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), mc.level.registryAccess());
        try {
            List<ILookingAtElement> decoded = LookingAtElementType.ELEMENT_LIST_STREAM_CODEC.decode(buf);
            return decoded == null || decoded.isEmpty() ? null : decoded;
        } catch (RuntimeException e) {
            return null;
        } finally {
            buf.release();
        }
    }

    private static void request(BlockPos pos) {
        try {
            if (!ClientPlayNetworking.canSend(LookingAtSync.LookingAtRequestPayload.TYPE)) {
                return;
            }
            long now = System.currentTimeMillis();
            synchronized (LAST_REQUEST) {
                Long last = LAST_REQUEST.get(pos);
                if (last != null && now - last < REQUEST_INTERVAL_MS) {
                    return;
                }
                LAST_REQUEST.put(pos, now);
                if (LAST_REQUEST.size() > 256) {
                    LAST_REQUEST.entrySet().removeIf(e -> now - e.getValue() > CACHE_TTL_MS);
                }
            }
            ClientPlayNetworking.send(new LookingAtSync.LookingAtRequestPayload(pos));
        } catch (RuntimeException ignored) {
            // Connection closing or channel not negotiated yet
        }
    }
}
