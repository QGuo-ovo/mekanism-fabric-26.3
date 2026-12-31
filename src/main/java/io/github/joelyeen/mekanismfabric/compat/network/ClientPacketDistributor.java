package io.github.joelyeen.mekanismfabric.compat.network;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server sending helpers backed directly by Fabric's {@link ClientPlayNetworking}. Only load on the client. */
public final class ClientPacketDistributor {

    private ClientPacketDistributor() {
    }

    public static void sendToServer(CustomPacketPayload payload, CustomPacketPayload... extra) {
        try {
            if (payload != null && ClientPlayNetworking.canSend(payload.type())) {
                ClientPlayNetworking.send(payload);
            }
            for (CustomPacketPayload other : extra) {
                if (other != null && ClientPlayNetworking.canSend(other.type())) {
                    ClientPlayNetworking.send(other);
                }
            }
        } catch (IllegalStateException ignored) {
            // Not currently connected in the play phase (e.g. disconnecting or on the title screen)
        }
    }
}
