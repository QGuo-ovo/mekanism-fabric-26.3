package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import net.minecraft.world.item.ItemStack;

/** Helpers for copying data component patches between stacks in place. */
final class StackComponents {

    private StackComponents() {
    }

    /** Applies the source's component patch to the target so removals and additions both match the source. */
    static void assign(ItemStack target, ItemStack source) {
        target.applyComponents(source.getComponentsPatch());
    }
}
