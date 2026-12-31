package io.github.joelyeen.mekanismfabric.compat.network;

import com.mojang.logging.LogUtils;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.slf4j.Logger;

/**
 * Bridges Fabric's configuration connection lifecycle to {@link RegisterConfigurationTasksEvent} on the mod bus.
 * Fabric's {@code CONFIGURE} event runs on the server thread before vanilla queues its own tasks and calls
 * {@code startNextTask()}, so posting directly via {@link MinecraftServer#execute(Runnable)} registers tasks synchronously
 * in time for initial scheduling (and safely on the server thread if invoked off-thread).
 */
public final class ConfigurationTaskBridge {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();

    private ConfigurationTaskBridge() {
    }

    public static void init() {
        if (INITIALIZED.compareAndSet(false, true)) {
            ServerConfigurationConnectionEvents.CONFIGURE.register((listener, server) ->
                  server.execute(() -> {
                      if (!listener.isAcceptingMessages()) {
                          return;
                      }
                      try {
                          CompatBootstrap.MOD_BUS.post(new RegisterConfigurationTasksEvent(listener));
                      } catch (RuntimeException e) {
                          // Never let a faulty listener leave the connection stuck on the configuration screen
                          LOGGER.error("Failed to register configuration tasks for connection {}", listener.getOwner(), e);
                          listener.disconnect(net.minecraft.network.chat.Component.literal("Failed to register configuration tasks"));
                      }
                  }));
        }
    }

    /** Ends the given task of a connection on the server thread, handling Fabric's early-task phase via completeTask. */
    public static void finishCurrentTask(ServerConfigurationPacketListener listener, ConfigurationTask.Type type) {
        if (listener instanceof ServerConfigurationPacketListenerImpl impl) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            Runnable finish = () -> {
                try {
                    if (impl.isAcceptingMessages()) {
                        impl.completeTask(type);
                    }
                } catch (IllegalStateException e) {
                    // Already finished or superseded by another task; never crash the server thread on a late finish
                    LOGGER.debug("Ignoring stale finishCurrentTask for {} ({})", type.id(), e.getMessage());
                }
            };
            if (server != null) {
                server.execute(finish);
            } else {
                finish.run();
            }
        }
    }
}
