package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Item handler views over a player's inventory, plus helpers to insert or drop items transactionally. */
public final class PlayerInventoryWrapper {

    private static final int MAIN_SLOTS = 36;
    private static final int ALL_SLOTS = 41;

    private static final Map<Inventory, ResourceHandler<ItemResource>> MAIN_SLOTS_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Inventory, ResourceHandler<ItemResource>> ALL_SLOTS_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Inventory, PlayerInventoryWrapper> WRAPPER_CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    public static PlayerInventoryWrapper of(Player player) {
        return of(player.getInventory());
    }

    public static PlayerInventoryWrapper of(Inventory inventory) {
        synchronized (WRAPPER_CACHE) {
            return WRAPPER_CACHE.computeIfAbsent(inventory, PlayerInventoryWrapper::new);
        }
    }

    private final WeakReference<Inventory> inventory;

    private PlayerInventoryWrapper(Inventory inventory) {
        this.inventory = new WeakReference<>(inventory);
    }

    private Inventory inventory() {
        Inventory current = inventory.get();
        if (current == null) {
            throw new IllegalStateException("Player inventory is no longer available");
        }
        return current;
    }

    private Player player() {
        return inventory().player;
    }

    private static ResourceHandler<ItemResource> cachedSlots(Map<Inventory, ResourceHandler<ItemResource>> cache, Inventory inventory, int count) {
        synchronized (cache) {
            return cache.computeIfAbsent(inventory, inv -> createSlots(inv, count));
        }
    }

    public ResourceHandler<ItemResource> getMainSlots() {
        return cachedSlots(MAIN_SLOTS_CACHE, inventory(), MAIN_SLOTS);
    }

    public ResourceHandler<ItemResource> getAllSlots() {
        return cachedSlots(ALL_SLOTS_CACHE, inventory(), ALL_SLOTS);
    }

    private static ResourceHandler<ItemResource> createSlots(Inventory inventory, int count) {
        WeakReference<Inventory> reference = new WeakReference<>(inventory);
        List<SlotItemAccess> slots = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            slots.add(new SharedInventorySlotAccess(reference, i));
        }
        return new SlotsResourceHandler(slots);
    }

    public ResourceHandler<ItemResource> getHandSlots() {
        return new SlotsResourceHandler(List.of(handAccess(InteractionHand.MAIN_HAND), handAccess(InteractionHand.OFF_HAND)));
    }

    public ResourceHandler<ItemResource> getHandSlot(InteractionHand hand) {
        return new SlotsResourceHandler(List.of(handAccess(hand)));
    }

    private SlotItemAccess handAccess(InteractionHand hand) {
        Inventory inv = inventory();
        return new ContainerSlotItemAccess(inv, hand == InteractionHand.MAIN_HAND ? inv.getSelectedSlot() : Inventory.SLOT_OFFHAND);
    }

    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        if (resource.isEmpty() || amount <= 0) {
            return 0;
        }
        ResourceHandler<ItemResource> main = getMainSlots();
        int remaining = amount;
        //First pass fills existing matching stacks, second pass uses empty slots
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int i = 0; i < main.size() && remaining > 0; i++) {
                boolean empty = main.getResource(i).isEmpty();
                if (empty == (pass == 1)) {
                    remaining -= main.insert(i, resource, remaining, transaction);
                }
            }
        }
        return amount - remaining;
    }

    public void placeItemBackInInventory(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return;
        }
        int inserted = insert(resource, amount, transaction);
        if (inserted < amount) {
            drop(resource, amount - inserted, false, false, transaction);
        }
    }

    public int drop(ItemResource resource, int amount, boolean thrown, boolean setThrower, TransactionContext transaction) {
        Player player = player();
        if (resource.isEmpty() || amount <= 0 || player.level().isClientSide()) {
            return 0;
        }
        Runnable spawn = () -> {
            if (player.level().isClientSide()) {
                return;
            }
            int remaining = amount;
            int maxStack = resource.getMaxStackSize();
            while (remaining > 0) {
                int count = Math.min(remaining, Math.max(1, maxStack));
                ItemStack stack = resource.toStack(count);
                remaining -= count;
                ItemEntity entity = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), stack);
                entity.setPickUpDelay(40);
                if (setThrower) {
                    entity.setThrower(player);
                }
                if (thrown) {
                    entity.setDeltaMovement(player.getLookAngle().scale(0.3));
                }
                player.level().addFreshEntity(entity);
            }
        };
        if (transaction == null) {
            spawn.run();
        } else {
            transaction.addOuterCloseCallback(result -> {
                if (result.wasCommitted()) {
                    spawn.run();
                }
            });
        }
        return amount;
    }

    /** Slot access holding only a weak reference to the inventory so cached views never pin logged-out players. */
    private static final class SharedInventorySlotAccess extends SlotItemAccess {

        private final WeakReference<Inventory> inventory;
        private final int slot;

        private SharedInventorySlotAccess(WeakReference<Inventory> inventory, int slot) {
            this.inventory = inventory;
            this.slot = slot;
        }

        private Inventory inventory() {
            Inventory current = inventory.get();
            if (current == null) {
                throw new IllegalStateException("Player inventory is no longer available");
            }
            return current;
        }

        @Override
        protected ItemStack stack() {
            return inventory().getItem(slot);
        }

        @Override
        protected void set(ItemStack stack) {
            inventory().setItem(slot, stack);
        }

        @Override
        protected int slotLimit() {
            return inventory().getMaxStackSize();
        }

        @Override
        protected void onAccessChanged() {
            inventory().setChanged();
        }
    }
}
