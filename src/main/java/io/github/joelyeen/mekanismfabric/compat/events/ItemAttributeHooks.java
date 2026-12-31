package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jspecify.annotations.Nullable;

/** Entry point for {@code ItemStackAttributeMixin}; posts {@link ItemAttributeModifierEvent} with reentrancy protection. */
public final class ItemAttributeHooks {

    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ItemAttributeHooks() {
    }

    public static @Nullable ItemAttributeModifiers modify(ItemStack stack, @Nullable ItemAttributeModifiers current) {
        if (Boolean.TRUE.equals(ACTIVE.get()) || stack.isEmpty() || !NeoForge.hasListeners(ItemAttributeModifierEvent.class)) {
            return current;
        }
        ACTIVE.set(Boolean.TRUE);
        try {
            ItemAttributeModifierEvent event = NeoForge.EVENT_BUS.post(
                    new ItemAttributeModifierEvent(stack, current == null ? ItemAttributeModifiers.EMPTY : current));
            return event.isModified() ? event.getResult() : current;
        } finally {
            ACTIVE.set(Boolean.FALSE);
        }
    }
}
