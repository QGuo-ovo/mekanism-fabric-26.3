package io.github.joelyeen.mekanismfabric.compat.integration.computer;

import java.util.function.BooleanSupplier;
import mekanism.common.integration.computer.IComputerTile;
import mekanism.common.integration.computer.computercraft.IComputerCraftHelper;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister.BlockEntityTypeBuilder;
import mekanism.common.tile.base.CapabilityTileEntity;

/// ServiceLoader shim for [IComputerCraftHelper] that does not reference any ComputerCraft types itself.
///
/// The real implementation ([mekanism.common.integration.computercraft.ComputerCraftHelper]) references CC classes directly, so instantiating it through ServiceLoader in
/// an environment without CC: Tweaked would fail with a [NoClassDefFoundError]. This shim is instantiated instead and only loads the real implementation when
/// [#addCapability] is actually called (which only happens when ComputerCraft is installed).
public final class LazyComputerCraftHelper implements IComputerCraftHelper {

    @Override
    public <TILE extends CapabilityTileEntity & IComputerTile> void addCapability(BlockEntityTypeBuilder<TILE> builder, BooleanSupplier supportsComputer) {
        DelegateHolder.INSTANCE.addCapability(builder, supportsComputer);
    }

    private static final class DelegateHolder {

        private static final IComputerCraftHelper INSTANCE = new mekanism.common.integration.computercraft.ComputerCraftHelper();
    }
}
