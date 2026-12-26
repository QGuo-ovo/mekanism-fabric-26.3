package io.github.joelyeen.mekanismfabric.compat.network;

import io.github.joelyeen.mekanismfabric.compat.entity.IEntityWithComplexSpawn;
import io.netty.buffer.Unpooled;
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
 * Sends {@link IEntityWithComplexSpawn} spawn data to players that start tracking an entity. Vanilla's
 * {@code ClientboundAddEntityPacket} has no extra-data buffer in 26.3, and Fabric's data attachment API only syncs
 * non-synced attachments on later changes (not on initial tracking), so attachments like the flamethrower flame mode
 * would otherwise stay at their default on remote clients.
 * <p>
 * Fabric's {@code EntityTrackingEvents.START_TRACKING} fires at the tail of {@code ServerEntity.addPairing}, after the
 * spawn bundle (which contains {@code ClientboundAddEntityPacket}) has been queued to the same connection. Because TCP
 * packets are processed in order on the client main thread, the client entity is already in its {@code Level} when the
 * payload is handled.
 */
public final class EntitySpawnDataSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/EntitySpawnDataSync");
    /** Upper bound for the serialized spawn data of one entity (only a few small fields exist today). */
    private static final int MAX_SPAWN_DATA_BYTES = 16 * 1024;

    private EntitySpawnDataSync() {
    }

    /** Registers the payload type and server tracking hook. Call once from the common entrypoint. */
    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(SpawnDataPayload.TYPE, SpawnDataPayload.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (!(entity instanceof IEntityWithComplexSpawn complexSpawn) || entity.isRemoved()) {
                return;
            }
            if (!ServerPlayNetworking.canSend(player, SpawnDataPayload.TYPE)) {
                return;
            }
            try {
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
                } finally {
                    buffer.release();
                }
            } catch (RuntimeException e) {
                LOGGER.error("Failed to send spawn data for entity {} ({}) to {}", entity.getId(), entity.getType(), player.getName().getString(), e);
            }
        });
    }

    /** Client side, applies the spawn data to the client-side entity instance (called on the client main thread). */
    public static void handleClient(SpawnDataPayload payload, Level level) {
        Entity entity = level.getEntity(payload.entityId());
        if (!(entity instanceof IEntityWithComplexSpawn complexSpawn)) {
            LOGGER.debug("Ignoring spawn data for missing or non-complex entity {}", payload.entityId());
            return;
        }
        byte[] data = payload.data();
        if (data == null || data.length > MAX_SPAWN_DATA_BYTES) {
            LOGGER.warn("Ignoring spawn data for entity {} of invalid size {}", payload.entityId(), data == null ? -1 : data.length);
            return;
        }
        try {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), level.registryAccess());
            try {
                complexSpawn.readSpawnData(buffer);
                if (buffer.readableBytes() != 0) {
                    LOGGER.warn("Spawn data for entity {} ({}) had {} trailing byte(s)", entity.getId(), entity.getType(), buffer.readableBytes());
                }
            } finally {
                buffer.release();
            }
        } catch (RuntimeException e) {
            LOGGER.error("Failed to apply spawn data for entity {} ({})", entity.getId(), entity.getType(), e);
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
