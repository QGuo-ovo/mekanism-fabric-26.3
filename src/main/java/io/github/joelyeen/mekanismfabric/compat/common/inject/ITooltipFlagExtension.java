package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.function.BooleanSupplier;

/** Extension methods on {@code TooltipFlag}. Client startup may replace {@link #SHIFT_DOWN}[0] with a shift-key query. */
public interface ITooltipFlagExtension {

    BooleanSupplier[] SHIFT_DOWN = {() -> false};

    default boolean hasShiftDown() {
        BooleanSupplier supplier = SHIFT_DOWN[0];
        return supplier != null && supplier.getAsBoolean();
    }
}
