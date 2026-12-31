package io.github.joelyeen.mekanismfabric.compat.integration.computer;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Safe entry point callable from common initialization. Never references CC types directly;
 * {@link ComputerCraftRegistration} is only loaded when the {@code computercraft} mod is present.
 */
public final class ComputerCraftCompat {

    private ComputerCraftCompat() {
    }

    public static void init() {
        if (FabricLoader.getInstance().isModLoaded("computercraft")) {
            ComputerCraftRegistration.init();
        }
    }
}
