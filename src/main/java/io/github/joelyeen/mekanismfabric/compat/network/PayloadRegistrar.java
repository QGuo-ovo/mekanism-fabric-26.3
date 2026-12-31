package io.github.joelyeen.mekanismfabric.compat.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.PayloadTypeRegistryImpl;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.api.EnvType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.entity.player.Player;

/**
 * Registers payload types and handlers directly on Fabric's native networking API.
 * <p>
 * Type registration is idempotent (both against our own callers and types already present in Fabric's registry), because
 * {@code PayloadTypeRegistry.register} throws on duplicate ids. Fabric global receivers fire on the Netty I/O thread, so
 * every receiver registered here immediately schedules the {@link IPayloadHandler#handle} call onto the corresponding
 * logical main thread ({@code server.execute(...)} on the server, {@code client.execute(...)} on the client). Payloads are
 * already decoded into plain Java objects before the receiver runs. Client receivers are only attached on a physical
 * client so server-side execution never class-loads client-only classes.
 */
public final class PayloadRegistrar {

    private static final Object TYPE_LOCK = new Object();
    static final List<Runnable> CLIENT_RECEIVERS = Collections.synchronizedList(new ArrayList<>());

    private final String version;

    public PayloadRegistrar(String version) {
        this.version = version;
    }

    public String version() {
        return version;
    }

    static boolean isClientEnvironment() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
    }

    static <T extends CustomPacketPayload> boolean isTypeRegistered(PayloadTypeRegistry<?> registry, CustomPacketPayload.Type<T> type) {
        if (registry instanceof PayloadTypeRegistryImpl<?> impl) {
            synchronized (TYPE_LOCK) {
                return impl.get(type.id()) != null;
            }
        }
        return false;
    }

    /** Idempotently registers a payload type in Fabric's registry (safe across threads and repeated calls). */
    public static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerType(PayloadTypeRegistry<B> registry,
          CustomPacketPayload.Type<T> type, StreamCodec<? super B, T> codec) {
        synchronized (TYPE_LOCK) {
            if (registry instanceof PayloadTypeRegistryImpl<?> impl && impl.get(type.id()) != null) {
                return;
            }
            registry.register(type, codec);
        }
    }

    /** Idempotently registers a large clientbound payload type with a splitting size limit. */
    public static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerLargeType(PayloadTypeRegistry<B> registry,
          CustomPacketPayload.Type<T> type, StreamCodec<? super B, T> codec, int maxSize) {
        synchronized (TYPE_LOCK) {
            if (registry instanceof PayloadTypeRegistryImpl<?> impl && impl.get(type.id()) != null) {
                return;
            }
            registry.registerLarge(type, codec, maxSize);
        }
    }

    static <T extends CustomPacketPayload> void runClientRegistration(Runnable registration) {
        if (!isClientEnvironment()) {
            return;
        }
        synchronized (CLIENT_RECEIVERS) {
            CLIENT_RECEIVERS.add(registration);
            if (ClientPayloads.isRegistered()) {
                CLIENT_RECEIVERS.remove(registration);
                registration.run();
            }
        }
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToServer(CustomPacketPayload.Type<T> type,
          StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        registerType(PayloadTypeRegistry.serverboundPlay(), type, codec);
        if (!ServerPlayNetworking.getGlobalReceivers().contains(type.id())) {
            ServerPlayNetworking.registerGlobalReceiver(type, (payload, context) ->
                  context.server().execute(() -> handler.handle(payload, new ServerPayloadContext(context))));
        }
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToClient(CustomPacketPayload.Type<T> type,
          StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        registerType(PayloadTypeRegistry.clientboundPlay(), type, codec);
        runClientRegistration(() -> ClientPayloads.registerPlay(type, handler));
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar configurationToServer(CustomPacketPayload.Type<T> type,
          StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        registerType(PayloadTypeRegistry.serverboundConfiguration(), type, codec);
        if (!ServerConfigurationNetworking.getGlobalReceivers().contains(type.id())) {
            ServerConfigurationNetworking.registerGlobalReceiver(type, (payload, context) -> {
                IPayloadContext ctx = new IPayloadContext() {
                    @Override
                    public Player player() {
                        throw new UnsupportedOperationException("There is no Player entity during the server configuration phase");
                    }

                    @Override
                    public void reply(CustomPacketPayload reply) {
                        context.server().execute(() -> {
                            try {
                                ServerConfigurationPacketListenerImpl listener = context.packetListener();
                                if (listener.isAcceptingMessages() && ServerConfigurationNetworking.canSend(listener, reply.type())) {
                                    ServerConfigurationNetworking.send(listener, reply);
                                }
                            } catch (IllegalStateException ignored) {
                                // Connection already left the configuration phase
                            }
                        });
                    }

                    @Override
                    public void disconnect(Component reason) {
                        context.server().execute(() -> context.responseSender().disconnect(reason));
                    }
                };
                context.server().execute(() -> handler.handle(payload, ctx));
            });
        }
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar configurationToClient(CustomPacketPayload.Type<T> type,
          StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        registerType(PayloadTypeRegistry.clientboundConfiguration(), type, codec);
        runClientRegistration(() -> ClientPayloads.registerConfiguration(type, handler));
        return this;
    }
}
