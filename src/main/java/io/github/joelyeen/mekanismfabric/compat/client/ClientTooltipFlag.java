package io.github.joelyeen.mekanismfabric.compat.client;

import java.util.Objects;
import net.minecraft.world.item.TooltipFlag;

/** Client tooltip flag conversion helpers. */
public final class ClientTooltipFlag {

    private ClientTooltipFlag() {
    }

    public static TooltipFlag of(TooltipFlag.Default base) {
        return Objects.requireNonNull(base, "base");
    }
}
