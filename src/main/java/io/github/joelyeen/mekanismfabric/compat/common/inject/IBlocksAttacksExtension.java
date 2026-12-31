package io.github.joelyeen.mekanismfabric.compat.common.inject;

import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Extension methods on {@code BlocksAttacks}. */
public interface IBlocksAttacksExtension {

    default void hurtBlockingItem(Level level, ItemStack stack, LivingEntity entity, InteractionHand hand, float damageBlocked, float shieldDamage) {
        if (stack.isEmpty() || level.isClientSide()) {
            return;
        }
        if (entity instanceof Player player) {
            player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        }
        if (shieldDamage > 0) {
            stack.hurtAndBreak(Math.max(1, Math.round(shieldDamage)), entity, hand.asEquipmentSlot());
        }
    }
}
