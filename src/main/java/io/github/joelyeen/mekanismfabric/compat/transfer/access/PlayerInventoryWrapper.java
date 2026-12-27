package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction;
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

/** Item handler views of a player's inventory, plus helpers to hand items to the player. */
public final class PlayerInventoryWrapper {

    /** The number of main inventory slots (hotbar and storage), which come before the armor slots. */
    private static final int MAIN_SLOTS = 36;

    /**
     * Cached slot views per player inventory. The keys are weak, and the cached slots only hold a weak reference to the
     * inventory, so a player that logs out can still be collected. Slot indices of an {@link Inventory} are fixed (0..40) and the
     * slots read the live stacks on every call, so the views stay valid for the lifetime of the inventory.
     */
    private static final Map<Inventory, ResourceHandler<ItemResource>> MAIN_SLOTS_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Inventory, ResourceHandler<ItemResource>> ALL_SLOTS_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    /** One wrapper per inventory (weak keys); the wrapper only keeps a weak reference to the inventory, so this never pins a player in memory. */
    private static final Map<Inventory, PlayerInventoryWrapper> WRAPPER_CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    public static PlayerInventoryWrapper of(Player player) {
        return of(player.getInventory());
    }

    public static PlayerInventoryWrapper of(net.minecraft.world.entity.player.Inventory inventory) {
        PlayerInventoryWrapper cached = WRAPPER_CACHE.get(inventory);
        if (cached != null) {
            return cached;
        }
        PlayerInventoryWrapper created = new PlayerInventoryWrapper(inventory);
        //Another thread may have raced us, either instance is equivalent (stateless view over the same inventory)
        PlayerInventoryWrapper previous = WRAPPER_CACHE.putIfAbsent(inventory, created);
        return previous == null ? created : previous;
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
        ResourceHandler<ItemResource> handler = cache.get(inventory);
        if (handler != null) {
            return handler;
        }
        handler = createSlots(inventory, count);
        ResourceHandler<ItemResource> previous = cache.putIfAbsent(inventory, handler);
        return previous == null ? handler : previous;
    }

    /** {@return a handler of the hotbar and storage slots, hotbar first} */
    public ResourceHandler<ItemResource> getMainSlots() {
        return cachedSlots(MAIN_SLOTS_CACHE, inventory(), MAIN_SLOTS);
    }

    /**
     * {@return a handler of every slot a player carries items in: hotbar and storage (0-35), then boots, leggings, chestplate, helmet (36-39) and the offhand (40)}
     * Armor goes through {@link Inventory#setItem} (the equipment storage directly), so charging worn items does not trigger equip sounds or events.
     */
    public ResourceHandler<ItemResource> getAllSlots() {
        return cachedSlots(ALL_SLOTS_CACHE, inventory(), MAIN_SLOTS + 5);
    }

    private static ResourceHandler<ItemResource> createSlots(Inventory inventory, int count) {
        WeakReference<Inventory> reference = new WeakReference<>(inventory);
        List<SlotItemAccess> slots = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            slots.add(new SharedInventorySlotAccess(reference, i));
        }
        return new SlotsResourceHandler(slots);
    }

    /** {@return a handler of the main hand (index 0) and offhand (index 1)} */
    public ResourceHandler<ItemResource> getHandSlots() {
        return new SlotsResourceHandler(List.of(handAccess(InteractionHand.MAIN_HAND), handAccess(InteractionHand.OFF_HAND)));
    }

    /** {@return a handler of the slot that holds the item in the given hand} */
    public ResourceHandler<ItemResource> getHandSlot(InteractionHand hand) {
        return new SlotsResourceHandler(List.of(handAccess(hand)));
    }

    private SlotItemAccess handAccess(InteractionHand hand) {
        Inventory inventory = inventory();
        return new ContainerSlotItemAccess(inventory, hand == InteractionHand.MAIN_HAND ? inventory.getSelectedSlot() : Inventory.SLOT_OFFHAND);
    }

    /**
     * Inserts into the main slots, filling matching stacks before using empty slots.
     *
     * @return the amount inserted
     */
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        if (resource.isEmpty() || amount <= 0) {
            return 0;
        }
        ResourceHandler<ItemResource> main = getMainSlots();
        int remaining = amount;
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

    /** Inserts as much as fits into the main slots and drops what is left, like vanilla's {@code placeItemBackInInventory}. */
    public void placeItemBackInInventory(ItemResource resource, int amount, TransactionContext transaction) {
        int inserted = insert(resource, amount, transaction);
        if (inserted < amount) {
            drop(resource, amount - inserted, false, false, transaction);
        }
    }

    /**
     * Drops the items into the world next to the player once the outermost transaction commits.
     *
     * @param thrown whether to throw the items in the direction the player is looking, rather than dropping them at their feet
     * @param setThrower unused; thrower tracking is not supported by this port
     *
     * @return the amount that will be dropped
     */
    public int drop(ItemResource resource, int amount, boolean thrown, boolean setThrower, TransactionContext transaction) {
        Player player = player();
        if (resource.isEmpty() || amount <= 0 || player.level().isClientSide()) {
            return 0;
        }
        transaction.addOuterCloseCallback(result -> {
            if (result.wasCommitted()) {
                int remaining = amount;
                while (remaining > 0) {
                    ItemStack stack = resource.toStack(Math.min(remaining, resource.toStack(1).getMaxStackSize()));
                    remaining -= stack.getCount();
                    ItemEntity entity = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), stack);
                    entity.setPickUpDelay(40);
                    if (thrown) {
                        entity.setDeltaMovement(player.getLookAngle().scale(0.3));
                    }
                    player.level().addFreshEntity(entity);
                }
            }
        });
        return amount;
    }

    /** A slot view of a cached {@link Inventory} that does not keep the inventory (and its player) strongly reachable. */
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
    }
}
