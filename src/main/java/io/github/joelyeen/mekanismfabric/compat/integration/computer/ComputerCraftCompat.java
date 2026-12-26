package io.github.joelyeen.mekanismfabric.compat.integration.computer;

import net.fabricmc.loader.api.FabricLoader;

/// Entry point safe to call from main Mekanism initialization without CC loaded (no CC types in signatures or bytecode of init).
public final class ComputerCraftCompat {

    private ComputerCraftCompat() {
    }

    public static void init() {
        if (FabricLoader.getInstance().isModLoaded("computercraft")) {
            ComputerCraftRegistration.init();
        }
    }
}
