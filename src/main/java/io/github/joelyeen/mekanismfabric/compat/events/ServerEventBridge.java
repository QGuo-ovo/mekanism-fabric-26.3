package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.Diag;
import mekanism.api.MekanismRegistries;
import mekanism.api.chemical.ChemicalResource;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server lifecycle callbacks that keep Mekanism registries consistent with server state.
 * Called once from {@code CompatBootstrap.fireRegistration()}.
 */
public final class ServerEventBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/ServerEventBridge");
    private static boolean done;

    private ServerEventBridge() {
    }

    public static void init() {
        synchronized (ServerEventBridge.class) {
            if (done) {
                return;
            }
            done = true;
        }
        //ServerStoppedEvent clears ChemicalResource.EMPTY's holder, and DeferredRegister#onBake only fires once per session.
        //Binding on server TAGS_LOADED restores it before SERVER_STARTING data-map loading and recipe/tag work on every world load and /reload.
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (!client) {
                updateEmptyChemical(registries);
            }
        });
        ServerLifecycleEvents.SERVER_STARTING.register(ServerEventBridge::updateEmptyChemical);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                updateEmptyChemical(server);
            }
        });
    }

    private static void updateEmptyChemical(MinecraftServer server) {
        updateEmptyChemical(server.registryAccess());
    }

    private static void updateEmptyChemical(RegistryAccess registries) {
        try {
            registries.lookup(MekanismRegistries.Keys.CHEMICAL).ifPresentOrElse(registry -> {
                ((ChemicalResource.EmptyChemicalResource) ChemicalResource.EMPTY).updateEmptyHolder(registry);
                Diag.log("empty-chemical", "empty chemical holder set from the server registry ({} chemicals)", registry.size());
            }, () -> LOGGER.debug("Chemical registry is not available yet to bind empty chemical holder"));
        } catch (RuntimeException e) {
            LOGGER.warn("Could not bind empty chemical holder from server registry", e);
        }
    }
}
