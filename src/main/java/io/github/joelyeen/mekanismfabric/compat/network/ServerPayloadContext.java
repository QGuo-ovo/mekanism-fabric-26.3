package io.github.joelyeen.mekanismfabric.compat.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Context for a play payload received by the server from a player. The handler itself runs on the server thread, and
 * {@link #reply} / {@link #disconnect} also marshal onto the server executor so they are safe from any calling thread.
 */
record ServerPayloadContext(ServerPlayNetworking.Context context) implements IPayloadContext {

    @Override
    public Player player() {
        return context.player();
    }

    @Override
    public void reply(CustomPacketPayload payload) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!player.isRemoved() && ServerPlayNetworking.canSend(player, payload.type())) {
                ServerPlayNetworking.send(player, payload);
            }
        });
    }

    @Override
    public void disconnect(Component reason) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            player.connection.disconnect(reason);
        });
    }
}
