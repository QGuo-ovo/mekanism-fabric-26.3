package io.github.joelyeen.mekanismfabric.compat.events;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** Thread-local position of the block for which break speed is currently being computed. */
public final class BreakSpeedContext {

    private static final ThreadLocal<BlockPos> POS = new ThreadLocal<>();

    private BreakSpeedContext() {
    }

    public static @Nullable BlockPos get() {
        return POS.get();
    }

    public static void set(@Nullable BlockPos pos) {
        if (pos == null) {
            POS.remove();
        } else {
            POS.set(pos);
        }
    }
}
