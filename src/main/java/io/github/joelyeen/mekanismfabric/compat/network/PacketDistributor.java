package io.github.joelyeen.mekanismfabric.compat.network;

import java.util.Collection;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

/**
 * Server to client sending helpers backed directly by Fabric's {@link ServerPlayNetworking} and {@link PlayerLookup}.
 * Only sends payloads whose channel has been negotiated with the recipient client (avoids disconnecting clients with
 * "unknown custom packet payload" or sending before channel registration has completed).
 */
public final class PacketDistributor {

    private PacketDistributor() {
    }

    private static void send(Collection<ServerPlayer> players, CustomPacketPayload payload, CustomPacketPayload... extra) {
        for (ServerPlayer player : players) {
            sendToPlayer(player, payload, extra);
        }
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload, CustomPacketPayload... extra) {
        if (player == null || player.isRemoved() || player.connection == null) {
            return;
        }
        if (payload != null && ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
        for (CustomPacketPayload other : extra) {
            if (other != null && ServerPlayNetworking.canSend(player, other.type())) {
                ServerPlayNetworking.send(player, other);
            }
        }
    }

    public static void sendToAllPlayers(CustomPacketPayload payload, CustomPacketPayload... extra) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            send(server.getPlayerList().getPlayers(), payload, extra);
        }
    }

    public static void sendToPlayersInDimension(ServerLevel level, CustomPacketPayload payload, CustomPacketPayload... extra) {
        send(level.players(), payload, extra);
    }

    public static void sendToPlayersTrackingChunk(ServerLevel level, ChunkPos pos, CustomPacketPayload payload, CustomPacketPayload... extra) {
        send(PlayerLookup.tracking(level, pos), payload, extra);
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload payload, CustomPacketPayload... extra) {
        send(PlayerLookup.tracking(entity), payload, extra);
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload payload, CustomPacketPayload... extra) {
        sendToPlayersTrackingEntity(entity, payload, extra);
        if (entity instanceof ServerPlayer player) {
            sendToPlayer(player, payload, extra);
        }
    }
}
