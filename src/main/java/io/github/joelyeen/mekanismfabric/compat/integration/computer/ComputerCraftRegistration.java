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

/// Loaded only when ComputerCraft is present.
public final class ComputerCraftRegistration {

    private static boolean initialized;

    private ComputerCraftRegistration() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        try {
            // Forward peripheral lookups on bounding blocks to their main multiblock tile
            CompatBootstrap.MOD_BUS.addListener(RegisterCapabilitiesEvent.class,
                  event -> TileEntityBoundingBlock.proxyCapability(event, ComputerCraftHelper.PERIPHERAL));

            // Bridge CC Fabric's PeripheralLookup into the compat capability registry (holds builder.with providers and caches)
            PeripheralLookup.get().registerFallback(
                  (level, pos, state, blockEntity, dir) -> CapabilityRegistry.queryBlock(level, ComputerCraftHelper.PERIPHERAL, pos, state, blockEntity, dir));

            // Expose Mekanism's filter helper Lua API
            ComputerCraftAPI.registerAPIFactory(CCApiObject.create(ComputerFilterHelper.class, "mekanismFilterHelper"));

            // Only mark as initialized once all registrations succeeded, so a partial failure can be retried
            initialized = true;
        } catch (RuntimeException | LinkageError ex) {
            Mekanism.logger.error("Failed to initialize ComputerCraft integration", ex);
        }
    }
}
