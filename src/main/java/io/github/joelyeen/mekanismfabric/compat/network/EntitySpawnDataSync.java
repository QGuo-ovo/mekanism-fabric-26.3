package io.github.joelyeen.mekanismfabric.compat.network;

import io.github.joelyeen.mekanismfabric.compat.entity.IEntityWithComplexSpawn;
import io.netty.buffer.Unpooled;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends {@link IEntityWithComplexSpawn} spawn data to players that start tracking an entity, complementing vanilla's
 * {@code ClientboundAddEntityPacket} (which has no extra-data buffer in 26.3).
 * <p>
 * Fabric's {@code EntityTrackingEvents.START_TRACKING} fires on the server thread after the spawn bundle has been queued to
 * the connection. On the client, {@link ClientPayloads} dispatches {@link #handleClient} on the client main thread, after
 * the entity's spawn packet was already processed, so the entity is present in the client's {@link Level}.
 */
public final class EntitySpawnDataSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/EntitySpawnDataSync");
    /** Upper bound for the serialized spawn data of one entity. */
    private static final int MAX_SPAWN_DATA_BYTES = 16 * 1024;
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();

    private EntitySpawnDataSync() {
    }

    /** Registers the payload type and server tracking hook. Safe to call more than once. */
    public static void init() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        PayloadRegistrar.registerType(PayloadTypeRegistry.clientboundPlay(), SpawnDataPayload.TYPE, SpawnDataPayload.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (!(entity instanceof IEntityWithComplexSpawn complexSpawn) || entity.isRemoved() || player.isRemoved()) {
                return;
            }
            if (!ServerPlayNetworking.canSend(player, SpawnDataPayload.TYPE)) {
                return;
            }
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
            try {
                complexSpawn.writeSpawnData(buffer);
                int length = buffer.readableBytes();
                if (length > MAX_SPAWN_DATA_BYTES) {
                    LOGGER.warn("Not sending spawn data for entity {} ({}): serialized data is {} bytes (limit {})",
                          entity.getId(), entity.getType(), length, MAX_SPAWN_DATA_BYTES);
                    return;
                }
                byte[] bytes = new byte[length];
                buffer.readBytes(bytes);
                ServerPlayNetworking.send(player, new SpawnDataPayload(entity.getId(), bytes));
            } catch (RuntimeException e) {
                LOGGER.error("Failed to send spawn data for entity {} ({}) to {}", entity.getId(), entity.getType(), player.getName().getString(), e);
            } finally {
                buffer.release();
            }
        });
    }

    /** Client side, applies spawn data to the client-side entity instance. Must be called on the client main thread. */
    public static void handleClient(SpawnDataPayload payload, Level level) {
        if (level == null) {
            return;
        }
        byte[] data = payload.data();
        if (data == null || data.length > MAX_SPAWN_DATA_BYTES) {
            LOGGER.warn("Ignoring spawn data for entity {} of invalid size {}", payload.entityId(), data == null ? -1 : data.length);
            return;
        }
        Entity entity = level.getEntity(payload.entityId());
        if (!(entity instanceof IEntityWithComplexSpawn complexSpawn)) {
            LOGGER.debug("Ignoring spawn data for missing or non-complex entity {}", payload.entityId());
            return;
        }
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), level.registryAccess());
        try {
            complexSpawn.readSpawnData(buffer);
            if (buffer.readableBytes() != 0) {
                LOGGER.debug("Spawn data for entity {} ({}) had {} trailing byte(s)", entity.getId(), entity.getType(), buffer.readableBytes());
            }
        } catch (RuntimeException e) {
            LOGGER.error("Failed to apply spawn data for entity {} ({})", entity.getId(), entity.getType(), e);
        } finally {
            buffer.release();
        }
    }

    /** Server to client: extra spawn data for the entity with the given network id. */
    public record SpawnDataPayload(int entityId, byte[] data) implements CustomPacketPayload {

        public static final Type<SpawnDataPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "entity_spawn_data"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SpawnDataPayload> CODEC = StreamCodec.composite(
              ByteBufCodecs.VAR_INT, SpawnDataPayload::entityId,
              ByteBufCodecs.BYTE_ARRAY, SpawnDataPayload::data,
              SpawnDataPayload::new);

        @Override
        public Type<SpawnDataPayload> type() {
            return TYPE;
        }
    }
}
