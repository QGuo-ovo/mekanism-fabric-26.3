package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import java.util.Optional;
import java.util.function.Predicate;
import mekanism.common.integration.curios.ICuriosHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess;
import org.jspecify.annotations.Nullable;

/**
 * {@link ICuriosHelper} service provider backed by the Trinkets API (ServiceLoader-loaded on both client and server).
 * Kept completely free of Trinkets types in its own descriptors and delegates only after {@link CuriosCompatBridge#isTrinketsLoaded()}
 * returns true, so loading or invoking it when Trinkets is absent never resolves Trinkets classes.
 */
public class CuriosCompatHelper implements ICuriosHelper {

    public CuriosCompatHelper() {
    }

    @Override
    public Optional<CuriosSlotTarget> findFirstCurioSlotTarget(LivingEntity entity, Predicate<ItemStack> filter) {
        if (!CuriosCompatBridge.isTrinketsLoaded() || entity == null || filter == null) {
            return Optional.empty();
        }
        try {
            return TrinketsCuriosImpl.findFirstCurioSlotTarget(entity, filter);
        } catch (LinkageError e) {
            return Optional.empty();
        }
    }

    @Nullable
    @Override
    public ItemAccess findFirstCurio(LivingEntity entity, Predicate<ItemAccess> filter) {
        if (!CuriosCompatBridge.isTrinketsLoaded() || entity == null || filter == null) {
            return null;
        }
        try {
            return TrinketsCuriosImpl.findFirstCurio(entity, filter);
        } catch (LinkageError e) {
            return null;
        }
    }

    @Override
    public ItemStack getCurioStack(LivingEntity entity, String slotType, int slot) {
        if (!CuriosCompatBridge.isTrinketsLoaded() || entity == null || slotType == null) {
            return ItemStack.EMPTY;
        }
        try {
            return TrinketsCuriosImpl.getCurioStack(entity, slotType, slot);
        } catch (LinkageError e) {
            return ItemStack.EMPTY;
        }
    }
}
