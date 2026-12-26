package mekanism.common.integration.computercraft;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralLookup;
import java.util.function.BooleanSupplier;
import mekanism.common.capabilities.resolver.BasicCapabilityResolver;
import mekanism.common.integration.computer.IComputerTile;
import mekanism.common.integration.computer.computercraft.IComputerCraftHelper;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister.BlockEntityTypeBuilder;
import mekanism.common.tile.base.CapabilityTileEntity;
import net.minecraft.core.Direction;
import io.github.joelyeen.mekanismfabric.compat.capabilities.BlockCapability;
import io.github.joelyeen.mekanismfabric.compat.capabilities.ICapabilityProvider;
import org.jspecify.annotations.Nullable;

public class ComputerCraftHelper implements IComputerCraftHelper {

    /// Compat block capability mirroring CC Fabric's {@link PeripheralLookup}; bridged into CC via PeripheralLookup.registerFallback.
    public static final BlockCapability<IPeripheral, @Nullable Direction> PERIPHERAL = BlockCapability.createSided(PeripheralLookup.ID, IPeripheral.class);

    private static final ICapabilityProvider<?, @Nullable Direction, IPeripheral> PROVIDER = getProvider();

    private static <TILE extends CapabilityTileEntity & IComputerTile> ICapabilityProvider<TILE, @Nullable Direction, IPeripheral> getProvider() {
        return CapabilityTileEntity.capabilityProvider(PERIPHERAL, (tile, cap) -> {
            if (tile.isComputerCapabilityPersistent()) {
                return BasicCapabilityResolver.persistent(cap, () -> MekanismPeripheral.create(tile));
            }
            return BasicCapabilityResolver.create(cap, () -> MekanismPeripheral.create(tile));
        });
    }

    @Override
    @SuppressWarnings("unchecked")
    public <TILE extends CapabilityTileEntity & IComputerTile> void addCapability(BlockEntityTypeBuilder<TILE> builder, BooleanSupplier supportsComputer) {
        builder.with(PERIPHERAL, (ICapabilityProvider<? super TILE, @Nullable Direction, IPeripheral>) PROVIDER, supportsComputer);
    }
}
