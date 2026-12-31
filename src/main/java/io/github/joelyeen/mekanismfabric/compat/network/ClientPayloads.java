package io.github.joelyeen.mekanismfabric.compat.network;

import io.github.joelyeen.mekanismfabric.compat.config.ConfigSync;
import io.github.joelyeen.mekanismfabric.compat.config.ConfigSyncPayload;
import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapLoader;
import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapStore;
import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapSyncPayload;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;

/**
 * Client side payload receivers built on Fabric's client networking API. Only load this class on the client: call
 * {@link #registerAll()} from the client entrypoint after the common entrypoint has registered payload types.
 * <p>
 * Every receiver (built-in and mod-registered, play and configuration) schedules its work onto the client main thread via
 * {@link Minecraft#execute(Runnable)}. A receiver is only attached when its payload type is actually registered with
 * Fabric, because {@code registerGlobalReceiver} throws for unregistered payload types.
 */
public final class ClientPayloads {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private ClientPayloads() {
    }

    static boolean isRegistered() {
        return REGISTERED.get();
    }

    public static void registerAll() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }

        if (PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundPlay(), MenuDataPayload.TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(MenuDataPayload.TYPE, (payload, context) -> {
                Minecraft client = context.client();
                client.execute(() -> MenuDataPayload.handle(payload));
            });
        }
        if (PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundPlay(), EntitySpawnDataSync.SpawnDataPayload.TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(EntitySpawnDataSync.SpawnDataPayload.TYPE, (payload, context) -> {
                Minecraft client = context.client();
                client.execute(() -> {
                    if (client.level != null) {
                        EntitySpawnDataSync.handleClient(payload, client.level);
                    }
                });
            });
        }
        if (PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundPlay(), DataMapSyncPayload.TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(DataMapSyncPayload.TYPE, (payload, context) -> {
                Minecraft client = context.client();
                client.execute(() -> {
                    ClientPacketListener connection = client.getConnection();
                    if (connection != null) {
                        DataMapLoader.handleClient(payload, connection.registryAccess(), client.hasSingleplayerServer());
                    }
                });
            });
        }
        // Legacy recipe sync is disabled by default (its payload type is not registered unless someone explicitly calls
        // RecipeSync.init()), so only attach a receiver if the type exists. handleClient is a safe no-op either way.
        if (PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundPlay(), RecipeSync.RecipeSyncPayload.TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(RecipeSync.RecipeSyncPayload.TYPE, (payload, context) -> {
                Minecraft client = context.client();
                client.execute(() -> {
                    ClientPacketListener connection = client.getConnection();
                    if (connection != null) {
                        RecipeSync.handleClient(payload, connection.registryAccess(), client.hasSingleplayerServer());
                    }
                });
            });
        }
        if (PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundPlay(), ConfigSyncPayload.TYPE)) {
            ClientPlayNetworking.registerGlobalReceiver(ConfigSyncPayload.TYPE, (payload, context) -> {
                Minecraft client = context.client();
                client.execute(() -> ConfigSync.handleClient(payload, client.hasSingleplayerServer()));
            });
        }
        LookingAtClientSync.register();

        // Start every connection with clean client-side sync state (Fabric fires these events on the client main thread).
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            MenuDataPayload.clear();
            RecipeSync.resetClient();
            if (!client.hasSingleplayerServer()) {
                DataMapStore.clear();
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            MenuDataPayload.clear();
            RecipeSync.resetClient();
            if (!client.hasSingleplayerServer()) {
                DataMapStore.clear();
            }
        });

        synchronized (PayloadRegistrar.CLIENT_RECEIVERS) {
            for (Runnable registration : PayloadRegistrar.CLIENT_RECEIVERS) {
                registration.run();
            }
            PayloadRegistrar.CLIENT_RECEIVERS.clear();
        }
    }

    static <T extends CustomPacketPayload> void registerPlay(CustomPacketPayload.Type<T> type, IPayloadHandler<T> handler) {
        if (!PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundPlay(), type)
              || ClientPlayNetworking.getGlobalReceivers().contains(type.id())) {
            return;
        }
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> {
            Minecraft client = context.client();
            client.execute(() -> {
                ClientPacketListener connection = client.getConnection();
                if (connection == null) {
                    return;
                }
                handler.handle(payload, new IPayloadContext() {
                    @Override
                    public Player player() {
                        Player current = client.player;
                        return current != null ? current : context.player();
                    }

                    @Override
                    public void reply(CustomPacketPayload reply) {
                        client.execute(() -> {
                            try {
                                if (ClientPlayNetworking.canSend(reply.type())) {
                                    ClientPlayNetworking.send(reply);
                                }
                            } catch (IllegalStateException ignored) {
                                // Connection closed or left play phase before reply executed
                            }
                        });
                    }

                    @Override
                    public void disconnect(Component reason) {
                        client.execute(() -> {
                            ClientPacketListener current = client.getConnection();
                            if (current != null) {
                                current.getConnection().disconnect(reason);
                            }
                        });
                    }
                });
            });
        });
    }

    static <T extends CustomPacketPayload> void registerConfiguration(CustomPacketPayload.Type<T> type, IPayloadHandler<T> handler) {
        if (!PayloadRegistrar.isTypeRegistered(PayloadTypeRegistry.clientboundConfiguration(), type)
              || ClientConfigurationNetworking.getGlobalReceivers().contains(type.id())) {
            return;
        }
        ClientConfigurationNetworking.registerGlobalReceiver(type, (payload, context) -> {
            Minecraft client = context.client();
            IPayloadContext ctx = new IPayloadContext() {
                @Override
                public Player player() {
                    throw new UnsupportedOperationException("There is no player during the configuration phase");
                }

                @Override
                public void reply(CustomPacketPayload reply) {
                    client.execute(() -> {
                        try {
                            context.responseSender().sendPacket(reply);
                        } catch (RuntimeException ignored) {
                            // Connection no longer configuring or already disconnected
                        }
                    });
                }

                @Override
                public void disconnect(Component reason) {
                    client.execute(() -> context.responseSender().disconnect(reason));
                }
            };
            client.execute(() -> handler.handle(payload, ctx));
        });
    }
}
