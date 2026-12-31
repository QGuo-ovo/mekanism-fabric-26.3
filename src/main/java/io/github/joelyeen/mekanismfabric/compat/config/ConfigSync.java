package io.github.joelyeen.mekanismfabric.compat.config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Syncs {@link ModConfig.Type#SYNCED} configs from the server to clients when they join. NeoForge does this for every synced
 * config file; without it a client on a dedicated server or a LAN guest would keep using its own local defaults while the
 * server runs with different values (machine rates, gear spawn chances, world settings, ...). The client applies the values in
 * memory only and restores its defaults when disconnecting.
 * <p>
 * The encoded (gzip-compressed) snapshot is cached by {@link ConfigManager} per config revision, so joining players only
 * receive the cached bytes instead of re-formatting all synced configs each time. Clients that do not advertise the payload
 * (e.g. vanilla clients) are skipped via {@link ServerPlayNetworking#canSend}.
 */
public final class ConfigSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/ConfigSync");
    /** Maximum accepted compressed payload size on the client. */
    private static final int MAX_COMPRESSED_BYTES = 1024 * 1024;
    /** Maximum decompressed size on the client (zip bomb protection). */
    private static final int MAX_DECOMPRESSED_BYTES = 4 * 1024 * 1024;

    private static boolean initialized;

    private ConfigSync() {
    }

    /** Registers the payload type and the login hook. Call once from the common entrypoint. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        PayloadTypeRegistry.clientboundPlay().register(ConfigSyncPayload.TYPE, ConfigSyncPayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (!ServerPlayNetworking.canSend(player, ConfigSyncPayload.TYPE)) {
                return;
            }
            try {
                ServerPlayNetworking.send(player, new ConfigSyncPayload(ConfigManager.snapshotSyncedGzipBytes()));
            } catch (RuntimeException e) {
                LOGGER.error("Failed to sync server configs to {}", player.getName().getString(), e);
            }
        });
    }

    /** Client side, from the payload receiver. {@code integratedServer} is true when server and client share the config objects. */
    public static void handleClient(ConfigSyncPayload payload, boolean integratedServer) {
        if (integratedServer) {
            return;
        }
        try {
            byte[] data = payload.data();
            if (data == null || data.length > MAX_COMPRESSED_BYTES) {
                LOGGER.warn("Ignoring synced configs payload of invalid size {}", data == null ? -1 : data.length);
                return;
            }
            ConfigManager.applySynced(new String(gunzip(data), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to apply synced server configs", e);
        }
    }

    /** Compresses the UTF-8 JSON snapshot for the network payload. */
    static byte[] gzip(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Decompresses the payload with a hard upper bound so a broken/malicious stream cannot exhaust the client heap. */
    private static byte[] gunzip(byte[] data) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(data))) {
            byte[] out = gzip.readNBytes(MAX_DECOMPRESSED_BYTES + 1);
            if (out.length > MAX_DECOMPRESSED_BYTES) {
                throw new IllegalStateException("Synced configs are larger than " + MAX_DECOMPRESSED_BYTES + " bytes decompressed");
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
