package io.github.joelyeen.mekanismfabric.compat.integration.computer;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.peripheral.PeripheralLookup;
import mekanism.common.Mekanism;
import mekanism.common.integration.computer.ComputerFilterHelper;
import mekanism.common.integration.computercraft.CCApiObject;
import mekanism.common.integration.computercraft.ComputerCraftHelper;
import mekanism.common.tile.TileEntityBoundingBlock;
import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityRegistry;
import io.github.joelyeen.mekanismfabric.compat.capabilities.RegisterCapabilitiesEvent;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import net.fabricmc.loader.api.FabricLoader;

/**
 * ComputerCraft integration registration. Loaded exclusively through {@link ComputerCraftCompat}
 * (or after checking that ComputerCraft is installed), keeping all CC API linkage isolated here.
 */
public final class ComputerCraftRegistration {

    private static volatile boolean initialized;

    private ComputerCraftRegistration() {
    }

    public static synchronized void init() {
        if (initialized || !FabricLoader.getInstance().isModLoaded("computercraft")) {
            return;
        }
        try {
            CompatBootstrap.MOD_BUS.addListener(RegisterCapabilitiesEvent.class,
                  event -> TileEntityBoundingBlock.proxyCapability(event, ComputerCraftHelper.PERIPHERAL));

            PeripheralLookup.get().registerFallback((level, pos, state, blockEntity, direction) ->
                  CapabilityRegistry.queryBlock(level, ComputerCraftHelper.PERIPHERAL, pos, state, blockEntity, direction));

            ComputerCraftAPI.registerAPIFactory(CCApiObject.create(ComputerFilterHelper.class, "mekanismFilterHelper"));
            initialized = true;
        } catch (RuntimeException | LinkageError error) {
            Mekanism.logger.error("Failed to initialize ComputerCraft integration", error);
        }
    }
}
