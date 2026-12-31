package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.common.ItemAbility;
import io.github.joelyeen.mekanismfabric.compat.common.ItemAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import org.jspecify.annotations.Nullable;

/** Extension hooks on {@code Item}. Items may override these to declare custom behavior. */
public interface IItemExtension {

    default boolean canPerformAction(ItemInstance instance, ItemAbility action) {
        if (instance instanceof ItemStack stack) {
            if (stack.getItem() instanceof ShearsItem) {
                return ItemAbilities.DEFAULT_SHEARS_ACTIONS.contains(action) || action.name().startsWith("shears_");
            }
            if (stack.is(Items.FLINT_AND_STEEL)) {
                return action == ItemAbilities.FIRESTARTER_LIGHT || "firestarter_light".equals(action.name());
            }
            if (stack.get(DataComponents.BLOCK_TRANSFORMER) != null) {
                String name = action.name();
                if (name.startsWith("shovel_") || name.startsWith("axe_") || name.startsWith("hoe_")) {
                    return true;
                }
            }
        }
        return false;
    }

    default boolean canWalkOnPowderedSnow(ItemStack stack, LivingEntity wearer) {
        return stack.is(Items.LEATHER_BOOTS);
    }

    default boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return enchantment.value().isSupportedItem(stack);
    }

    default int getEnchantmentLevel(ItemInstance instance, Holder<Enchantment> enchantment) {
        return instance instanceof ItemStack stack ? stack.getEnchantments().getLevel(enchantment) : 0;
    }

    default ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        return stack.getEnchantments();
    }

    default void onDestroyed(ItemEntity itemEntity, DamageSource damageSource) {
    }

    default boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return !ItemStack.isSameItem(oldStack, newStack);
    }

    default boolean isNotReplaceableByPickAction(ItemStack stack, Player player, int inventorySlot) {
        return false;
    }

    @Nullable
    default InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return null;
    }

    default void clientInventoryTick(ItemStack stack, Level level, Entity entity, @Nullable EquipmentSlot slot) {
    }

    default void onGlideDamage(ItemStack stack, LivingEntity entity, EquipmentSlot slot) {
    }

    default boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        return false;
    }

    default boolean isPiglinCurrency(ItemStack stack) {
        return stack.is(net.minecraft.tags.ItemTags.PIGLIN_LOVED);
    }

    default boolean canEquip(ItemStack stack, EquipmentSlot slot, LivingEntity entity) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        return equippable != null && equippable.slot() == slot;
    }

    @Nullable
    default String getCreatorModId(HolderLookup.Provider registries, ItemStack stack) {
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? null : key.getNamespace();
    }
}
