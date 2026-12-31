package io.github.joelyeen.mekanismfabric.compat.common.inject;

import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Extension methods on {@code Slot}. */
public interface ISlotExtension {

    default int getMaxStackSize(ItemStack stack) {
        Slot slot = (Slot) this;
        return Math.min(slot.getMaxStackSize(stack), stack.getMaxStackSize());
    }

    default boolean isSameInventory(Slot other) {
        return other != null && ((Slot) this).container == other.container;
    }

    default void setBackground(Identifier icon) {
        // Overridden at runtime by SlotExtensionsMixin, which stores the icon on the slot.
    }
}
