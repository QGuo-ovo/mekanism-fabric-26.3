package io.github.joelyeen.mekanismtools;

import net.fabricmc.api.ModInitializer;

/**
 * Regular {@code main} entrypoint of the Tools mod. The real initialization is done by {@link ToolsAddon}, which the base Mekanism mod calls
 * from inside its own initializer (all registries are fired at the end of the base initializer, so Tools must have added its listeners to the
 * shared mod bus before that).
 * <p>
 * Fabric does NOT guarantee that this mod's {@code main} runs after the base mod's, so the check that the addon hook
 * exists cannot be done here: it is done when a server starts, by which time every {@code main} entrypoint has run.
 */
public final class MekanismToolsFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            if (!ToolsAddon.hasRun()) {
                throw new IllegalStateException("Mekanism Tools (Fabric Port) was not initialized by Mekanism: the Mekanism jar in use does not support the "
                                                + "'mekanism_addon' entrypoint. Use a Mekanism (Fabric Port) build that includes it (docs/BASE-CHANGES.md).");
            }
        });
    }
}
