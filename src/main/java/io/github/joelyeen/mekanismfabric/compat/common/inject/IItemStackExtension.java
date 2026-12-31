package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityRegistry;
import io.github.joelyeen.mekanismfabric.compat.capabilities.ItemCapability;
import io.github.joelyeen.mekanismfabric.compat.common.ItemAbility;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Extension methods on {@code ItemStack}. */
public interface IItemStackExtension {

    default boolean canPerformAction(ItemAbility action) {
        ItemStack stack = (ItemStack) this;
        return ((IItemExtension) stack.getItem()).canPerformAction(stack, action);
    }

    default <T> T set(Supplier<? extends DataComponentType<T>> type, T value) {
        return ((ItemStack) this).set(type.get(), value);
    }

    default <T> T remove(Supplier<? extends DataComponentType<? extends T>> type) {
        return ((ItemStack) this).remove(type.get());
    }

    default boolean canEquip(EquipmentSlot slot, LivingEntity entity) {
        ItemStack stack = (ItemStack) this;
        return ((IItemExtension) stack.getItem()).canEquip(stack, slot, entity);
    }

    default <T, C> @Nullable T getCapability(ItemCapability<T, C> capability, C context) {
        return CapabilityRegistry.queryItem((ItemStack) this, capability, context);
    }

    default <T> @Nullable T getCapability(ItemCapability<T, Void> capability) {
        return CapabilityRegistry.queryItem((ItemStack) this, capability, null);
    }

    default boolean isComponentsPatchEmpty() {
        return ((ItemStack) this).getComponentsPatch().isEmpty();
    }
}
