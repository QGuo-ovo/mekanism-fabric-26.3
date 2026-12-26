package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import eu.pb4.trinkets.api.TrinketAttachment;
import eu.pb4.trinkets.api.TrinketInventory;
import eu.pb4.trinkets.api.TrinketsApi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import mekanism.common.integration.curios.ICuriosHelper.CuriosSlotTarget;
import mekanism.common.util.ItemAccessUtils;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ContainerResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Actual Trinkets-backed implementation. Never load this class directly; go through {@link CuriosCompatHelper} or
 * {@link CuriosCompatBridge} which verify Trinkets is present first.
 */
final class TrinketsCuriosImpl {

    private static final Comparator<TrinketInventory> INVENTORY_ORDER = Comparator
          .comparingInt((TrinketInventory inv) -> inv.slotType().order())
          .thenComparing(inv -> inv.slotType().getId());

    private TrinketsCuriosImpl() {
    }

    @Nullable
    private static TrinketAttachment getAttachment(LivingEntity entity) {
        return TrinketsApi.getAttachment(entity);
    }

    private static List<TrinketInventory> sortedInventories(TrinketAttachment attachment) {
        List<TrinketInventory> inventories = new ArrayList<>(attachment.getInventories().values());
        inventories.removeIf(inv -> inv == null);
        inventories.sort(INVENTORY_ORDER);
        return inventories;
    }

    static Optional<CuriosSlotTarget> findFirstCurioSlotTarget(LivingEntity entity, Predicate<ItemStack> filter) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return Optional.empty();
        }
        for (TrinketInventory inv : sortedInventories(attachment)) {
            if (inv.slotType().isVanityOnly()) {
                continue;
            }
            int size = inv.getContainerSize();
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inv.getItem(slot);
                if (stack != null && !stack.isEmpty() && filter.test(stack)) {
                    return Optional.of(new CuriosSlotTarget(inv.slotType().getId(), slot));
                }
            }
        }
        return Optional.empty();
    }

    @Nullable
    static ItemAccess findFirstCurio(LivingEntity entity, Predicate<ItemAccess> filter) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return null;
        }
        for (TrinketInventory inv : sortedInventories(attachment)) {
            if (inv.slotType().isVanityOnly()) {
                continue;
            }
            int size = inv.getContainerSize();
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inv.getItem(slot);
                if (stack != null && !stack.isEmpty() && filter.test(ItemAccessUtils.sideEffectFreeAccess(stack, 1))) {
                    return ItemAccess.forStack(stack);
                }
            }
        }
        return null;
    }

    static ItemStack getCurioStack(LivingEntity entity, String slotType, int slot) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null || slotType == null) {
            return ItemStack.EMPTY;
        }
        TrinketInventory target = attachment.getInventory(slotType);
        if (target == null) {
            for (TrinketInventory inv : sortedInventories(attachment)) {
                if (inv.slotType().getId().equals(slotType)) {
                    target = inv;
                    break;
                }
            }
        }
        if (target != null && slot >= 0 && slot < target.getContainerSize()) {
            ItemStack stack = target.getItem(slot);
            return stack == null ? ItemStack.EMPTY : stack;
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    static ResourceHandler<ItemResource> getInventory(LivingEntity entity) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return null;
        }
        List<TrinketInventory> owners = new ArrayList<>();
        List<Integer> localSlots = new ArrayList<>();
        for (TrinketInventory inv : sortedInventories(attachment)) {
            int size = inv.getContainerSize();
            for (int slot = 0; slot < size; slot++) {
                owners.add(inv);
                localSlots.add(slot);
            }
        }
        int[] slotIndices = new int[localSlots.size()];
        for (int i = 0; i < slotIndices.length; i++) {
            slotIndices[i] = localSlots.get(i);
        }
        CompositeTrinketContainer container = new CompositeTrinketContainer(List.copyOf(owners), slotIndices);
        return new ContainerResourceHandler(container, null);
    }

    /**
     * Flat view over all functional Trinket slot indices backed directly by their {@link TrinketInventory}.
     * {@code canPlaceItem}/{@code canTakeItem} intentionally keep the permissive {@link Container} defaults so
     * transactional extract+insert exchanges used for energy/component updates can round-trip cleanly.
     */
    private static final class CompositeTrinketContainer implements Container {
        private final List<TrinketInventory> owners;
        private final int[] slots;

        CompositeTrinketContainer(List<TrinketInventory> owners, int[] slots) {
            this.owners = owners;
            this.slots = slots;
        }

        private boolean inBounds(int index) {
            return index >= 0 && index < slots.length;
        }

        @Override
        public int getContainerSize() {
            return slots.length;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < slots.length; i++) {
                ItemStack stack = getItem(i);
                if (stack != null && !stack.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int index) {
            if (!inBounds(index)) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = owners.get(index).getItem(slots[index]);
            return stack == null ? ItemStack.EMPTY : stack;
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            if (!inBounds(index)) {
                return ItemStack.EMPTY;
            }
            TrinketInventory inv = owners.get(index);
            ItemStack removed = inv.removeItem(slots[index], count);
            if (removed != null && !removed.isEmpty()) {
                inv.setChanged();
            }
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            if (!inBounds(index)) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = owners.get(index).removeItemNoUpdate(slots[index]);
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (inBounds(index)) {
                TrinketInventory inv = owners.get(index);
                inv.setItem(slots[index], stack == null ? ItemStack.EMPTY : stack);
                inv.setChanged();
            }
        }

        @Override
        public void setChanged() {
            for (TrinketInventory inv : owners) {
                inv.setChanged();
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < slots.length; i++) {
                setItem(i, ItemStack.EMPTY);
            }
        }
    }
}
