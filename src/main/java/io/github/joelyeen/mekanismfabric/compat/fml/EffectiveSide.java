package io.github.joelyeen.mekanismfabric.compat.fml;

import io.github.joelyeen.mekanismfabric.compat.network.ServerLifecycleHooks;
import net.minecraft.server.MinecraftServer;

/** Logical side of the calling thread: SERVER on server threads, CLIENT on the client render thread. */
public final class EffectiveSide {

    private EffectiveSide() {
    }

    public static LogicalSide get() {
        if (FMLEnvironment.getDist() == Dist.DEDICATED_SERVER) {
            return LogicalSide.SERVER;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            return LogicalSide.SERVER;
        }
        Thread current = Thread.currentThread();
        if (current.getName().equals("Render thread") || current.getName().equals("Client thread")) {
            return LogicalSide.CLIENT;
        }
        return server != null ? LogicalSide.SERVER : LogicalSide.CLIENT;
    }
}
