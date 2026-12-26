package io.github.joelyeen.mekanismtools.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * Regular {@code client} entrypoint, only checks that the base mod invoked {@link ToolsClientAddon}. Fabric does not guarantee that this runs after the
 * base mod's client initializer, so the check is made when the client has fully started.
 */
public final class MekanismToolsFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            if (!ToolsClientAddon.hasRun()) {
                throw new IllegalStateException("Mekanism Tools (Fabric Port) client was not initialized by Mekanism: the Mekanism jar in use does not support the "
                                                + "'mekanism_addon_client' entrypoint (docs/BASE-CHANGES.md).");
            }
        });
    }
}
