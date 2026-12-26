package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Fabric lifecycle callbacks that become NeoForge style events: {@link OnDatapackSyncEvent}. Called from CompatBootstrap. */
public final class ServerEventBridge {

    private static boolean done;

    private ServerEventBridge() {
    }

    public static void init() {
        if (done) {
            return;
        }
        done = true;
        //NeoForge calls the chemical registry's onBake (EmptyChemicalResource#updateEmptyHolder) when the registry is built, nothing does that here, so the empty chemical's
        // holder was only ever set by the client receiving tags: ChemicalStack.EMPTY.typeHolder() threw on a server before that (and on dedicated servers always)
        ServerLifecycleEvents.SERVER_STARTING.register(ServerEventBridge::updateEmptyChemical);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> updateEmptyChemical(server));
        //OnDatapackSyncEvent is posted exactly once per trigger by EventBridge (per joining player, and once for all players
        //on a successful data pack reload). Fabric's SYNC_DATA_PACK_CONTENTS callback and a second END_DATA_PACK_RELOAD hook
        //used to post a duplicate event, running every listener (Mekanism's recipe type requests, IncompleteRecipeScanner)
        //twice; those duplicate posts were removed here. EventBridge also invokes RecipeSync.sync for its event.
    }

    private static void updateEmptyChemical(net.minecraft.server.MinecraftServer server) {
        try {
            server.registryAccess().lookup(mekanism.api.MekanismRegistries.Keys.CHEMICAL).ifPresentOrElse(registry -> {
                ((mekanism.api.chemical.ChemicalResource.EmptyChemicalResource) mekanism.api.chemical.ChemicalResource.EMPTY).updateEmptyHolder(registry);
                io.github.joelyeen.mekanismfabric.compat.Diag.log("empty-chemical", "empty chemical holder set from the server registry ({} chemicals)", registry.size());
            }, () -> io.github.joelyeen.mekanismfabric.compat.Diag.log("empty-chemical-missing", "server has no chemical registry yet"));
        } catch (RuntimeException e) {
            io.github.joelyeen.mekanismfabric.compat.Diag.log("empty-chemical-error", "could not set the empty chemical holder: {}", e.toString());
        }
    }
}
