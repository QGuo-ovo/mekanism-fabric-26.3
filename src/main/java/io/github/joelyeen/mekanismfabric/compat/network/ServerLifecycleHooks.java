package io.github.joelyeen.mekanismfabric.compat.network;

import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Tracks the running {@link MinecraftServer} via Fabric lifecycle events. The reference is volatile for cross-thread readers. */
public final class ServerLifecycleHooks {

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();
    private static volatile @Nullable MinecraftServer server;

    private ServerLifecycleHooks() {
    }

    /** Hooks the lifecycle events. Idempotent; only the first call registers callbacks. */
    public static void init() {
        if (INITIALIZED.compareAndSet(false, true)) {
            // SERVER_STARTING fires inside initServer() before worlds and attachment NBT are loaded, so registry-aware
            // self-serializing attachments can already resolve server.registryAccess() during initial deserialization.
            ServerLifecycleEvents.SERVER_STARTING.register(starting -> server = starting);
            ServerLifecycleEvents.SERVER_STARTED.register(started -> server = started);
            ServerLifecycleEvents.SERVER_STOPPING.register(stopping -> {
                if (server == stopping) {
                    server = null;
                }
            });
            ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> {
                if (server == stopped) {
                    server = null;
                }
            });
        }
    }

    public static @Nullable MinecraftServer getCurrentServer() {
        return server;
    }

    public static MinecraftServer require() {
        MinecraftServer current = server;
        if (current == null) {
            throw new IllegalStateException("No server is running");
        }
        return current;
    }
}
