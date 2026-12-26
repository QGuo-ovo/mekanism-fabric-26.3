package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import java.util.Optional;
import java.util.function.Predicate;
import mekanism.common.integration.curios.ICuriosHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess;
import org.jspecify.annotations.Nullable;

/**
 * ServiceLoader entry point for {@link ICuriosHelper} backed by Trinkets. Kept free of any Trinkets classes in its
 * signatures and fields; all Trinkets API calls are isolated in {@link TrinketsCuriosImpl} which is only referenced
 * after checking that the Trinkets mod is loaded.
 */
public class CuriosCompatHelper implements ICuriosHelper {

    public CuriosCompatHelper() {
    }

    @Override
    public Optional<CuriosSlotTarget> findFirstCurioSlotTarget(LivingEntity entity, Predicate<ItemStack> filter) {
        if (CuriosCompatBridge.isTrinketsLoaded()) {
            return TrinketsCuriosImpl.findFirstCurioSlotTarget(entity, filter);
        }
        return Optional.empty();
    }

    @Nullable
    @Override
    public ItemAccess findFirstCurio(LivingEntity entity, Predicate<ItemAccess> filter) {
        if (CuriosCompatBridge.isTrinketsLoaded()) {
            return TrinketsCuriosImpl.findFirstCurio(entity, filter);
        }
        return null;
    }

    @Override
    public ItemStack getCurioStack(LivingEntity entity, String slotType, int slot) {
        if (CuriosCompatBridge.isTrinketsLoaded()) {
            return TrinketsCuriosImpl.getCurioStack(entity, slotType, slot);
        }
        return ItemStack.EMPTY;
    }
}
