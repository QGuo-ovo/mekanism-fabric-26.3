package io.github.joelyeen.mekanismfabric.compat.integration.computer;

import java.util.function.BooleanSupplier;
import mekanism.common.integration.computer.IComputerTile;
import mekanism.common.integration.computer.computercraft.IComputerCraftHelper;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister.BlockEntityTypeBuilder;
import mekanism.common.tile.base.CapabilityTileEntity;
import net.fabricmc.loader.api.FabricLoader;

/**
 * ServiceLoader entry point for {@link IComputerCraftHelper}. Loading this class never links
 * ComputerCraft classes; the real implementation is held in a lazily initialized holder that is
 * only touched when ComputerCraft is installed and a computer capability is requested.
 */
public final class LazyComputerCraftHelper implements IComputerCraftHelper {

    @Override
    public <TILE extends CapabilityTileEntity & IComputerTile> void addCapability(BlockEntityTypeBuilder<TILE> builder, BooleanSupplier supportsComputer) {
        if (FabricLoader.getInstance().isModLoaded("computercraft")) {
            DelegateHolder.INSTANCE.addCapability(builder, supportsComputer);
        }
    }

    private static final class DelegateHolder {
        private static final IComputerCraftHelper INSTANCE = new mekanism.common.integration.computercraft.ComputerCraftHelper();
    }
}
