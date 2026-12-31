package io.github.joelyeen.mekanismfabric.compat.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads and saves config files, and posts the load events. */
public final class ConfigManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/Config");
    private static final Gson GSON = new Gson();
    private static final Type SYNCED_MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();
    private static final List<ModConfig> CONFIGS = new CopyOnWriteArrayList<>();
    private static volatile @Nullable Path serverConfigDir;
    /** Bumped whenever any config value may have changed; the cached synced snapshot is only valid for the revision it was built at. */
    private static final AtomicLong SYNCED_REVISION = new AtomicLong();
    private static volatile @Nullable SyncedSnapshot syncedSnapshot;
    private static boolean initialized;
    /** Only true on a client that has applied remote-synced config values from a non-integrated server. */
    private static volatile boolean remoteSyncedApplied;

    private static final class SyncedSnapshot {

        final long revision;
        final byte[] plain;
        volatile byte[] gzipped;

        SyncedSnapshot(long revision, byte[] plain) {
            this.revision = revision;
            this.plain = plain;
        }
    }

    private ConfigManager() {
    }

    /** Hooks per world configs to the server lifecycle. Call once from the common entrypoint. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            serverConfigDir = server.getWorldPath(LevelResource.ROOT).resolve("serverconfig");
            for (ModConfig config : CONFIGS) {
                if (isPerWorld(config)) {
                    load(config);
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            for (ModConfig config : CONFIGS) {
                if (isPerWorld(config) && config.getSpec().isLoaded()) {
                    config.getSpec().setLoaded(false);
                    CompatBootstrap.MOD_BUS.post(new ModConfigEvent.Unloading(config));
                    for (ModConfigSpec.ConfigValue<?> entry : config.getSpec().entries) {
                        entry.reset();
                    }
                }
            }
            serverConfigDir = null;
            invalidateSyncedSnapshot();
        });
    }

    /** Invalidates the cached encoded {@code SYNCED} config snapshot; call after any config value (re)load/apply/reset/save. */
    private static void invalidateSyncedSnapshot() {
        SYNCED_REVISION.incrementAndGet();
        syncedSnapshot = null;
    }

    private static boolean isPerWorld(ModConfig config) {
        return config.getType() == ModConfig.Type.SERVER || config.getType() == ModConfig.Type.SYNCED || config.getType() == ModConfig.Type.LOCAL;
    }

    static void register(ModConfig config) {
        config.getSpec().attach(config);
        CONFIGS.add(config);
        boolean clientConfigOnServer = config.getType() == ModConfig.Type.CLIENT && FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER;
        if (!isPerWorld(config) && !clientConfigOnServer) {
            load(config);
        }
    }

    private static void load(ModConfig config) {
        Path path = config.path(serverConfigDir);
        if (path == null) {
            return;
        }
        ModConfigSpec spec = config.getSpec();
        boolean corrected = false;
        Map<List<String>, Object> raw = Map.of();
        if (Files.exists(path)) {
            try {
                raw = Toml.read(Files.readAllLines(path, StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                LOGGER.error("Failed to parse config {}, using defaults", path, e);
                corrected = true;
            }
        } else {
            corrected = true;
        }
        for (ModConfigSpec.ConfigValue<?> entry : spec.entries) {
            Object value = raw.get(entry.path);
            if (!entry.accept(value)) {
                if (value != null) {
                    LOGGER.warn("Invalid value for {} in {}, resetting it to the default", String.join(".", entry.path), path.getFileName());
                }
                corrected = true;
            }
        }
        boolean wasLoaded = spec.isLoaded();
        spec.setLoaded(true);
        if (corrected) {
            write(config, path);
        }
        invalidateSyncedSnapshot();
        CompatBootstrap.MOD_BUS.post(wasLoaded ? new ModConfigEvent.Reloading(config) : new ModConfigEvent.Loading(config));
    }

    //----------------------------------------------------------------------------------------------------------------------------------- synced configs

    /** Encodes the current values of all loaded {@code SYNCED} configs as JSON map: config file name to TOML text. */
    static String snapshotSynced() {
        Map<String, String> snapshot = new java.util.LinkedHashMap<>();
        for (ModConfig config : CONFIGS) {
            if (config.getType() == ModConfig.Type.SYNCED && config.getSpec().isLoaded()) {
                snapshot.put(config.getFileName(), toToml(config));
            }
        }
        return GSON.toJson(snapshot);
    }

    /**
     * UTF-8 encoded {@link #snapshotSynced()}, cached per {@link #SYNCED_REVISION}. Building the snapshot is relatively
     * expensive (all synced entries formatted as TOML plus JSON encoding) while it only changes on load/apply/reset/save,
     * so every player joining reuses the same byte array instead of recomputing it.
     */
    public static byte[] snapshotSyncedBytes() {
        return syncedSnapshot().plain;
    }

    /**
     * Gzip-compressed form of {@link #snapshotSyncedBytes()} for the network payload, cached on the same snapshot so it is
     * only compressed once per revision even when many players join.
     */
    public static byte[] snapshotSyncedGzipBytes() {
        SyncedSnapshot snapshot = syncedSnapshot();
        byte[] gzipped = snapshot.gzipped;
        if (gzipped != null) {
            return gzipped;
        }
        synchronized (ConfigManager.class) {
            gzipped = snapshot.gzipped;
            if (gzipped == null) {
                gzipped = ConfigSync.gzip(snapshot.plain);
                snapshot.gzipped = gzipped;
            }
            return gzipped;
        }
    }

    private static SyncedSnapshot syncedSnapshot() {
        long revision = SYNCED_REVISION.get();
        SyncedSnapshot cached = syncedSnapshot;
        if (cached != null && cached.revision == revision) {
            return cached;
        }
        synchronized (ConfigManager.class) {
            revision = SYNCED_REVISION.get();
            cached = syncedSnapshot;
            if (cached != null && cached.revision == revision) {
                return cached;
            }
            byte[] bytes = snapshotSynced().getBytes(StandardCharsets.UTF_8);
            cached = new SyncedSnapshot(revision, bytes);
            syncedSnapshot = cached;
            return cached;
        }
    }

    private static String toToml(ModConfig config) {
        List<String> lines = new ArrayList<>();
        List<String> table = List.of();
        for (ModConfigSpec.ConfigValue<?> entry : config.getSpec().entries) {
            List<String> entryTable = entry.path.subList(0, entry.path.size() - 1);
            if (!entryTable.equals(table)) {
                if (!lines.isEmpty()) {
                    lines.add("");
                }
                if (!entryTable.isEmpty()) {
                    lines.add("[" + String.join(".", entryTable) + "]");
                }
                table = entryTable;
            }
            lines.add(entry.path.getLast() + " = " + Toml.format(entry.rawValue()));
        }
        return String.join("\n", lines);
    }

    /** Client side: applies the synced values sent by the server to the in-memory configs without writing them to disk. */
    static synchronized void applySynced(String json) {
        Map<String, String> snapshot;
        try {
            snapshot = GSON.fromJson(json, SYNCED_MAP_TYPE);
        } catch (RuntimeException e) {
            LOGGER.error("Failed to decode synced config JSON", e);
            return;
        }
        if (snapshot == null) {
            return;
        }
        for (ModConfig config : CONFIGS) {
            if (config.getType() != ModConfig.Type.SYNCED) {
                continue;
            }
            String toml = snapshot.get(config.getFileName());
            if (toml == null) {
                continue;
            }
            try {
                Map<List<String>, Object> raw = Toml.read(java.util.Arrays.asList(toml.split("\n", -1)));
                ModConfigSpec spec = config.getSpec();
                for (ModConfigSpec.ConfigValue<?> entry : spec.entries) {
                    entry.accept(raw.get(entry.path));
                }
                boolean wasLoaded = spec.isLoaded();
                spec.setLoaded(true);
                CompatBootstrap.MOD_BUS.post(wasLoaded ? new ModConfigEvent.Reloading(config) : new ModConfigEvent.Loading(config));
            } catch (RuntimeException e) {
                LOGGER.error("Failed to apply synced config {}", config.getFileName(), e);
            }
        }
        remoteSyncedApplied = true;
        invalidateSyncedSnapshot();
    }

    /**
     * Client side: restores the defaults of remotely-synced {@code SYNCED} configs after leaving a server.
     * A no-op on integrated servers where the client shares the server's live config specs.
     */
    public static synchronized void resetSynced() {
        if (!remoteSyncedApplied) {
            return;
        }
        remoteSyncedApplied = false;
        for (ModConfig config : CONFIGS) {
            if (config.getType() != ModConfig.Type.SYNCED) {
                continue;
            }
            ModConfigSpec spec = config.getSpec();
            if (!spec.isLoaded()) {
                continue;
            }
            for (ModConfigSpec.ConfigValue<?> entry : spec.entries) {
                entry.reset();
            }
            spec.setLoaded(false);
            CompatBootstrap.MOD_BUS.post(new ModConfigEvent.Unloading(config));
        }
        invalidateSyncedSnapshot();
    }

    static void save(ModConfig config) {
        Path path = config.path(serverConfigDir);
        if (path != null) {
            write(config, path);
        }
    }

    private static synchronized void write(ModConfig config, Path path) {
        List<String> lines = new ArrayList<>();
        List<String> table = List.of();
        for (ModConfigSpec.ConfigValue<?> entry : config.getSpec().entries) {
            List<String> entryTable = entry.path.subList(0, entry.path.size() - 1);
            if (!entryTable.equals(table)) {
                if (!lines.isEmpty()) {
                    lines.add("");
                }
                if (!entryTable.isEmpty()) {
                    lines.add("[" + String.join(".", entryTable) + "]");
                }
                table = entryTable;
            }
            for (String commentLine : entry.comment) {
                lines.add("\t#" + commentLine);
            }
            if (entry.rangeDescription != null) {
                lines.add("\t#Range: " + entry.rangeDescription);
            }
            lines.add("\t#Default: " + Toml.format(entry.getDefault()));
            lines.add("\t" + entry.path.getLast() + " = " + Toml.format(entry.rawValue()));
            lines.add("");
        }
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(path, lines, StandardCharsets.UTF_8);
            invalidateSyncedSnapshot();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException("Failed to write config " + path, e);
        }
    }
}
