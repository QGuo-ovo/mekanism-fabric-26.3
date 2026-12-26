package io.github.joelyeen.mekanismgenerators.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * Regular {@code client} entrypoint, only checks that the base mod invoked {@link GeneratorsClientAddon}. Fabric does not guarantee that this runs after the
 * base mod's client initializer, so the check is made when the client has fully started (see {@code MekanismGeneratorsFabric}).
 */
public final class MekanismGeneratorsFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            if (!GeneratorsClientAddon.hasRun()) {
                throw new IllegalStateException("Mekanism Generators (Fabric Port) client was not initialized by Mekanism: the Mekanism jar in use does not support the "
                                                + "'mekanism_addon_client' entrypoint (docs/BASE-CHANGES.md).");
            }
        });
    }
}
