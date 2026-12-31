package io.github.joelyeen.mekanismfabric.compat.network;

import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Carries a menu's client-side extra data (tile position, etc.) to the client just before the vanilla open screen packet,
 * and lets {@link IContainerFactory} retrieve it by container id. The receiver runs on the client main thread. Bytes are
 * copied on receipt and buffered only in memory (never a live Netty buffer), so no buffer leaks or cross-thread reads.
 */
public record MenuDataPayload(int containerId, byte[] data) implements CustomPacketPayload {

    public static final Type<MenuDataPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "menu_data"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MenuDataPayload> CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, MenuDataPayload::containerId,
          ByteBufCodecs.BYTE_ARRAY, MenuDataPayload::data,
          MenuDataPayload::new);

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/MenuDataPayload");
    private static final int MAX_PENDING = 64;
    private static final int MAX_MENU_DATA_BYTES = 256 * 1024;
    private static final Map<Integer, byte[]> PENDING = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> eldest) {
            return size() > MAX_PENDING;
        }
    };
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    @Override
    public Type<MenuDataPayload> type() {
        return TYPE;
    }

    public static void register() {
        if (REGISTERED.compareAndSet(false, true)) {
            PayloadRegistrar.registerType(PayloadTypeRegistry.clientboundPlay(), TYPE, CODEC);
        }
    }

    /** Server side. Call after the menu has been created and before the open screen packet is sent. */
    public static void send(ServerPlayer player, MenuProvider provider, AbstractContainerMenu menu) {
        if (player == null || menu == null || !ServerPlayNetworking.canSend(player, TYPE)) {
            return;
        }
        byte[] bytes;
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        try {
            provider.writeClientSideData(player, menu, buf);
            int length = buf.readableBytes();
            if (length > MAX_MENU_DATA_BYTES) {
                LOGGER.warn("Menu {} wrote {} bytes of client side data (limit {}), skipping menu data payload",
                      menu.getType(), length, MAX_MENU_DATA_BYTES);
                return;
            }
            bytes = new byte[length];
            buf.readBytes(bytes);
        } catch (RuntimeException e) {
            // A broken writeClientSideData must never abort the actual vanilla menu opening
            LOGGER.error("Failed to write client side data for menu {}", menu.getType(), e);
            return;
        } finally {
            buf.release();
        }
        ServerPlayNetworking.send(player, new MenuDataPayload(menu.containerId, bytes));
    }

    /** Client side receiver; runs on the client main thread. */
    public static void handle(MenuDataPayload payload) {
        byte[] data = payload.data();
        if (data == null || data.length > MAX_MENU_DATA_BYTES) {
            return;
        }
        byte[] copy = data.clone();
        synchronized (PENDING) {
            PENDING.put(payload.containerId(), copy);
        }
    }

    /** Client side: drops all pending menu data (called when joining or leaving a server). */
    public static void clear() {
        synchronized (PENDING) {
            PENDING.clear();
        }
    }

    /** Client side: the buffer for the menu being created, or null when none was sent. Caller releases the buffer. */
    static @Nullable RegistryFriendlyByteBuf take(int containerId, Inventory inventory) {
        byte[] bytes;
        synchronized (PENDING) {
            bytes = PENDING.remove(containerId);
        }
        if (bytes == null || inventory.player == null) {
            return null;
        }
        return new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), inventory.player.registryAccess());
    }
}
