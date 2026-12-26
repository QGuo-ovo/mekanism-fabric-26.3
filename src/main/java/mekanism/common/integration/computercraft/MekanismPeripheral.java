package mekanism.common.integration.computercraft;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IDynamicPeripheral;
import dan200.computercraft.api.peripheral.IPeripheral;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import mekanism.common.integration.computer.IComputerTile;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public class MekanismPeripheral<TILE extends BlockEntity & IComputerTile> extends CCMethodCaller implements IDynamicPeripheral {

    /// Only call this if the given tile actually has computer support as it won't be double-checked.
    public static <TILE extends BlockEntity & IComputerTile> MekanismPeripheral<TILE> create(TILE tile) {
        MekanismPeripheral<TILE> mekanismPeripheral = new MekanismPeripheral<>(tile);
        tile.getComputerMethods(mekanismPeripheral);
        return mekanismPeripheral;
    }

    private final String name;
    private final WeakReference<TILE> tile;

    private MekanismPeripheral(TILE tile) {
        this.tile = new WeakReference<>(tile);
        this.name = tile.getComputerName();
    }

    @Override
    public MethodResult callMethod(IComputerAccess computer, ILuaContext context, int method, IArguments arguments) throws LuaException {
        if (tile.get() == null) {
            throw new LuaException("Peripheral target no longer available");
        }
        return callMethod(context, method, arguments);
    }

    @Override
    public String getType() {
        return name;
    }

    @Override
    @Nullable
    public Object getTarget() {
        return tile.get();
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        if (other == this) {
            return true;
        }
        Object target = getTarget();
        // only will really be creating a single instance of this, and other instances of the same tile may
        // be invalid if it is not persistent such as for multiblocks
        // Note: compare the exposed method names instead of the #methods multimap, as the help method entries are bound to a per-holder instance subject
        return other instanceof MekanismPeripheral<?> otherP && target != null && target == otherP.getTarget() && name.equals(otherP.name)
              && Arrays.equals(methodNames.get(), otherP.methodNames.get());
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        return obj instanceof MekanismPeripheral<?> other && equals(other);
    }

    @Override
    public int hashCode() {
        int result = name.hashCode();
        TILE tileRef = tile.get();
        result = 31 * result + (tileRef == null ? 0 : System.identityHashCode(tileRef));
        result = 31 * result + Arrays.hashCode(methodNames.get());
        return result;
    }
}
