package io.github.joelyeen.mekanismfabric.compat.config;

import java.nio.charset.StandardCharsets;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Syncs {@link ModConfig.Type#SYNCED} configs from the server to clients when they join. NeoForge does this for every synced
 * config file; without it a client on a dedicated server or a LAN guest would keep using its own local defaults while the
 * server runs with different values (machine rates, gear spawn chances, world settings, ...). The client applies the values in
 * memory only and restores its defaults when disconnecting.
 */
public final class ConfigSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/ConfigSync");

    private ConfigSync() {
    }

    /** Registers the payload type and the login hook. Call once from the common entrypoint. */
    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(ConfigSyncPayload.TYPE, ConfigSyncPayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            try {
                String snapshot = ConfigManager.snapshotSynced();
                ServerPlayNetworking.send(handler.getPlayer(), new ConfigSyncPayload(snapshot.getBytes(StandardCharsets.UTF_8)));
            } catch (RuntimeException e) {
                LOGGER.error("Failed to sync server configs to {}", handler.getPlayer().getName().getString(), e);
            }
        });
    }

    /** Client side, from the payload receiver. {@code integratedServer} is true when server and client share the config objects. */
    public static void handleClient(ConfigSyncPayload payload, boolean integratedServer) {
        if (integratedServer) {
            return;
        }
        try {
            ConfigManager.applySynced(new String(payload.json(), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to apply synced server configs", e);
        }
    }
}
