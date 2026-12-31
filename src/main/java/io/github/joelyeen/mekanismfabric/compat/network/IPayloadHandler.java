package io.github.joelyeen.mekanismfabric.compat.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Payload handler. Always invoked on the logical main thread of the side that received the packet. */
@FunctionalInterface
public interface IPayloadHandler<T extends CustomPacketPayload> {

    void handle(T payload, IPayloadContext context);
}
