package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import eu.pb4.trinkets.api.TrinketAttachment;
import eu.pb4.trinkets.api.TrinketInventory;
import eu.pb4.trinkets.api.TrinketSlotAccess;
import eu.pb4.trinkets.api.TrinketSlotUtils;
import eu.pb4.trinkets.api.TrinketsApi;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.RootCommitJournal;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import mekanism.common.integration.curios.ICuriosHelper.CuriosSlotTarget;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.SnapshotJournal;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Direct implementation over Trinkets Updated's public API.
 *
 * <p>Never reference this class from code that runs before checking
 * {@link CuriosCompatBridge#isTrinketsLoaded()}: every method here links Trinkets types.
 * Functional slots are read through {@link TrinketSlotAccess} and all writes go back through
 * {@link TrinketSlotAccess#set(ItemStack)} and {@link TrinketSlotUtils#mayPlace}, so Trinkets'
 * slot validators and equip/unequip callbacks are honoured. Cosmetic and vanity-only slots
 * are excluded and vanilla armour slots (including elytra in the chest slot) are never touched.</p>
 */
final class TrinketsCuriosImpl {

    private static final Comparator<TrinketInventory> INVENTORY_ORDER = Comparator
          .comparingInt((TrinketInventory inv) -> inv.slotType().order())
          .thenComparing(inv -> inv.slotType().getId());

    private TrinketsCuriosImpl() {
    }

    @Nullable
    private static TrinketAttachment getAttachment(LivingEntity entity) {
        return entity == null ? null : TrinketsApi.getAttachment(entity);
    }

    private static SlotLayout layoutFor(TrinketAttachment attachment) {
        return SlotLayout.build(attachment);
    }

    /** Collects every non-cosmetic functional slot in stable slot-type order. */
    private static List<TrinketSlotAccess> functionalSlots(TrinketAttachment attachment) {
        List<TrinketInventory> inventories = new ArrayList<>();
        for (TrinketInventory inventory : attachment.getInventories().values()) {
            if (inventory != null && !inventory.slotType().isVanityOnly()) {
                inventories.add(inventory);
            }
        }
        inventories.sort(INVENTORY_ORDER);
        List<TrinketSlotAccess> result = new ArrayList<>();
        for (TrinketInventory inventory : inventories) {
            int size = inventory.getContainerSize();
            for (int index = 0; index < size; index++) {
                if (inventory.isValidSlot(index)) {
                    TrinketSlotAccess access = inventory.getSlotAccess(index);
                    if (access != null && !access.cosmetic() && !access.slotType().isVanityOnly()) {
                        result.add(access);
                    }
                }
            }
        }
        return result;
    }

    static Optional<CuriosSlotTarget> findFirstCurioSlotTarget(LivingEntity entity, Predicate<ItemStack> filter) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return Optional.empty();
        }
        for (TrinketSlotAccess access : functionalSlots(attachment)) {
            ItemStack stack = access.get();
            if (stack != null && !stack.isEmpty() && filter.test(stack)) {
                return Optional.of(new CuriosSlotTarget(access.slotType().getId(), access.index()));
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
        for (TrinketSlotAccess slotAccess : functionalSlots(attachment)) {
            ItemStack stack = slotAccess.get();
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            TrinketSlotResourceHandler handler = new TrinketSlotResourceHandler(List.of(slotAccess));
            ItemAccess candidate = ItemAccess.forHandlerIndex(handler, 0);
            if (filter.test(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    static ItemStack getCurioStack(LivingEntity entity, String slotType, int slot) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null || slotType == null || slot < 0) {
            return ItemStack.EMPTY;
        }
        TrinketInventory inventory = attachment.getInventory(slotType);
        if (inventory == null) {
            for (Map.Entry<String, TrinketInventory> entry : attachment.getInventories().entrySet()) {
                TrinketInventory candidate = entry.getValue();
                if (candidate != null && slotType.equals(candidate.slotType().getId())) {
                    inventory = candidate;
                    break;
                }
            }
        }
        if (inventory == null || inventory.slotType().isVanityOnly() || slot >= inventory.getContainerSize()) {
            return ItemStack.EMPTY;
        }
        TrinketSlotAccess access = inventory.getSlotAccess(slot);
        if (access == null || access.cosmetic()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = access.get();
        return stack == null ? ItemStack.EMPTY : stack;
    }

    @Nullable
    static ResourceHandler<ItemResource> getInventory(LivingEntity entity) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return null;
        }
        return new TrinketSlotResourceHandler(functionalSlots(attachment));
    }

    /** Transactional {@link ResourceHandler} view directly over Trinkets slot accesses. */
    private static final class TrinketSlotResourceHandler extends SnapshotJournal<ItemStack[]>
          implements ResourceHandler<ItemResource> {

        private final List<TrinketSlotAccess> slots;

        TrinketSlotResourceHandler(List<TrinketSlotAccess> slots) {
            this.slots = List.copyOf(slots);
        }

        private TrinketSlotAccess slot(int index) {
            return index >= 0 && index < slots.size() ? slots.get(index) : null;
        }

        private ItemStack stackAt(int index) {
            TrinketSlotAccess access = slot(index);
            if (access == null || !access.isValid()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = access.get();
            return stack == null ? ItemStack.EMPTY : stack;
        }

        private boolean canPlace(int index, ItemStack stack) {
            TrinketSlotAccess access = slot(index);
            return access != null && access.isValid() && TrinketSlotUtils.mayPlace(access, stack);
        }

        @Override
        public int size() {
            return slots.size();
        }

        @Override
        public ItemResource getResource(int index) {
            ItemStack stack = stackAt(index);
            return stack.isEmpty() ? ItemResource.EMPTY : ItemResource.of(stack);
        }

        @Override
        public long getAmountAsLong(int index) {
            return stackAt(index).getCount();
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            TrinketSlotAccess access = slot(index);
            if (access == null || !access.isValid()) {
                return 0;
            }
            int limit = access.maxStackSize(resource.isEmpty() ? ItemStack.EMPTY : resource.toStack(1));
            return Math.min(Math.max(limit, 1), resource.isEmpty() ? limit : resource.getMaxStackSize());
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return resource.isEmpty() || canPlace(index, resource.toStack(1));
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, @Nullable TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) {
                return 0;
            }
            ItemStack current = stackAt(index);
            int capacity = (int) Math.min(Integer.MAX_VALUE, getCapacityAsLong(index, resource));
            int moved = current.isEmpty() ? Math.min(amount, capacity)
                  : resource.matches(current) ? Math.min(amount, capacity - current.getCount()) : 0;
            if (moved <= 0) {
                return 0;
            }
            ItemStack updated = current.isEmpty() ? resource.toStack(moved) : current.copyWithCount(current.getCount() + moved);
            if (!canPlace(index, updated)) {
                return 0;
            }
            TrinketSlotAccess access = slot(index);
            updateSnapshots(transaction);
            if (!access.set(updated)) {
                return 0;
            }
            notifyIfUnmanaged(transaction);
            return moved;
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, @Nullable TransactionContext transaction) {
            ItemStack current = stackAt(index);
            if (current.isEmpty() || amount <= 0 || !resource.matches(current)) {
                return 0;
            }
            TrinketSlotAccess access = slot(index);
            if (!TrinketSlotUtils.mayPickup(access, current)) {
                return 0;
            }
            int moved = Math.min(amount, current.getCount());
            ItemStack updated = moved == current.getCount() ? ItemStack.EMPTY : current.copyWithCount(current.getCount() - moved);
            updateSnapshots(transaction);
            if (!access.set(updated)) {
                return 0;
            }
            notifyIfUnmanaged(transaction);
            return moved;
        }

        private void notifyIfUnmanaged(@Nullable TransactionContext transaction) {
            if (transaction == null) {
                TrinketSlotAccess first = slots.isEmpty() ? null : slots.getFirst();
                if (first != null) {
                    first.inventory().setChanged();
                }
            }
        }

        @Override
        protected ItemStack[] createSnapshot() {
            ItemStack[] snapshot = new ItemStack[slots.size()];
            for (int i = 0; i < snapshot.length; i++) {
                snapshot[i] = stackAt(i).copy();
            }
            return snapshot;
        }

        @Override
        protected void revertToSnapshot(ItemStack[] snapshot) {
            for (int i = 0; i < snapshot.length && i < slots.size(); i++) {
                TrinketSlotAccess access = slot(i);
                if (access != null && access.isValid()) {
                    access.set(snapshot[i].copy());
                }
            }
        }

        @Override
        protected void onRootCommit(ItemStack[] snapshot) {
            for (int i = 0; i < snapshot.length && i < slots.size(); i++) {
                TrinketSlotAccess access = slot(i);
                ItemStack now = stackAt(i);
                if (access != null && !(snapshot[i].isEmpty() && now.isEmpty()) && !ItemStack.matches(snapshot[i], now)) {
                    access.inventory().setChanged();
                }
            }
        }
    }

    /** Layout holder retained for compatibility with pre-existing compiled inner class references. */
    private static final class SlotLayout {
        private final String[] ids;
        private final WeakReference<TrinketInventory>[] sorted;
        private final int[] sizes;
        private final CompositeTrinketContainer container;

        private SlotLayout(String[] ids, WeakReference<TrinketInventory>[] sorted, int[] sizes, CompositeTrinketContainer container) {
            this.ids = ids;
            this.sorted = sorted;
            this.sizes = sizes;
            this.container = container;
        }

        @SuppressWarnings("unchecked")
        static SlotLayout build(TrinketAttachment attachment) {
            List<TrinketInventory> list = new ArrayList<>();
            for (TrinketInventory inventory : attachment.getInventories().values()) {
                if (inventory != null) {
                    list.add(inventory);
                }
            }
            list.sort(INVENTORY_ORDER);
            int count = list.size();
            String[] ids = new String[count];
            WeakReference<TrinketInventory>[] sorted = new WeakReference[count];
            int[] sizes = new int[count];
            List<WeakReference<TrinketInventory>> owners = new ArrayList<>();
            List<Integer> localSlots = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                TrinketInventory inventory = list.get(i);
                ids[i] = inventory.slotType().getId();
                sorted[i] = new WeakReference<>(inventory);
                sizes[i] = inventory.getContainerSize();
                if (!inventory.slotType().isVanityOnly()) {
                    for (int local = 0; local < sizes[i]; local++) {
                        if (inventory.isValidSlot(local)) {
                            owners.add(sorted[i]);
                            localSlots.add(local);
                        }
                    }
                }
            }
            int[] indices = new int[localSlots.size()];
            for (int i = 0; i < indices.length; i++) {
                indices[i] = localSlots.get(i);
            }
            return new SlotLayout(ids, sorted, sizes,
                  new CompositeTrinketContainer(owners.toArray(new WeakReference[0]), indices));
        }

        int[] containerSlots() {
            int[] indices = new int[container.getContainerSize()];
            for (int i = 0; i < indices.length; i++) {
                indices[i] = i;
            }
            return indices;
        }

        boolean matches(TrinketAttachment attachment) {
            Map<String, TrinketInventory> live = attachment.getInventories();
            if (live.size() != ids.length) {
                return false;
            }
            for (int i = 0; i < ids.length; i++) {
                TrinketInventory inventory = live.get(ids[i]);
                if (inventory == null || inventory != sorted[i].get() || inventory.getContainerSize() != sizes[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Container adapter over functional Trinket inventories. */
    private static final class CompositeTrinketContainer implements Container {
        private final WeakReference<TrinketInventory>[] owners;
        private final int[] slots;
        private final boolean[] pending;
        private final ItemStack @Nullable [] pendingOld;

        CompositeTrinketContainer(WeakReference<TrinketInventory>[] owners, int[] slots) {
            this.owners = owners;
            this.slots = slots;
            this.pending = new boolean[slots.length];
            this.pendingOld = new ItemStack[slots.length];
        }

        private boolean inBounds(int index) {
            return index >= 0 && index < slots.length;
        }

        private static boolean sameStack(@Nullable ItemStack a, @Nullable ItemStack b) {
            boolean emptyA = a == null || a.isEmpty();
            boolean emptyB = b == null || b.isEmpty();
            return emptyA || emptyB ? emptyA == emptyB : ItemStack.matches(a, b);
        }

        private @Nullable TrinketInventory owner(int index) {
            return inBounds(index) ? owners[index].get() : null;
        }

        @Override
        public int getContainerSize() {
            return slots.length;
        }

        @Override
        public int getMaxStackSize() {
            return 99;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            TrinketInventory inventory = null;
            for (WeakReference<TrinketInventory> ref : owners) {
                TrinketInventory candidate = ref.get();
                if (candidate != null) {
                    inventory = candidate;
                    break;
                }
            }
            return inventory == null ? stack.getMaxStackSize() : inventory.getMaxStackSize(stack);
        }

        @Override
        public boolean canPlaceItem(int index, ItemStack stack) {
            TrinketInventory inventory = owner(index);
            if (inventory == null || stack == null) {
                return false;
            }
            TrinketSlotAccess access = inventory.getSlotAccess(slots[index]);
            return access != null && TrinketSlotUtils.mayPlace(access, stack);
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < slots.length; i++) {
                if (!getItem(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int index) {
            TrinketInventory inventory = owner(index);
            ItemStack stack = inventory == null ? ItemStack.EMPTY : inventory.getItem(slots[index]);
            return stack == null ? ItemStack.EMPTY : stack;
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            TrinketInventory inventory = owner(index);
            if (inventory == null) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = inventory.removeItem(slots[index], count);
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            TrinketInventory inventory = owner(index);
            if (inventory == null) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = inventory.removeItemNoUpdate(slots[index]);
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            TrinketInventory inventory = owner(index);
            if (inventory == null) {
                return;
            }
            ItemStack value = stack == null ? ItemStack.EMPTY : stack;
            if (!pending[index]) {
                pending[index] = true;
                pendingOld[index] = getItem(index).copy();
            }
            inventory.setItem(slots[index], value);
        }

        @Override
        public void setChanged() {
            TrinketInventory lastMarked = null;
            for (int i = 0; i < pending.length; i++) {
                if (!pending[i]) {
                    continue;
                }
                pending[i] = false;
                ItemStack old = pendingOld[i];
                pendingOld[i] = null;
                TrinketInventory inventory = owner(i);
                if (inventory != null && inventory != lastMarked && !sameStack(old, getItem(i))) {
                    inventory.setChanged();
                    lastMarked = inventory;
                }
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
            setChanged();
        }
    }

    /** Item access adapter over an ItemStack reference. */
    private static final class TrinketSlotItemAccess implements ItemAccess {
        private final ItemAccess delegate;
        private final TrinketInventory inventory;
        @Nullable
        private RootCommitJournal commitJournal;

        TrinketSlotItemAccess(ItemStack stack, TrinketInventory inventory) {
            this.delegate = ItemAccess.forStack(stack);
            this.inventory = inventory;
        }

        @Override
        public ItemResource getResource() {
            return delegate.getResource();
        }

        @Override
        public int getAmount() {
            return delegate.getAmount();
        }

        @Override
        public int insert(ItemResource resource, int amount, @Nullable TransactionContext transaction) {
            int inserted = delegate.insert(resource, amount, transaction);
            if (inserted > 0) {
                markChanged(transaction);
            }
            return inserted;
        }

        @Override
        public int extract(ItemResource resource, int amount, @Nullable TransactionContext transaction) {
            int extracted = delegate.extract(resource, amount, transaction);
            if (extracted > 0) {
                markChanged(transaction);
            }
            return extracted;
        }

        @Override
        public int exchange(ItemResource newResource, int amount, @Nullable TransactionContext transaction) {
            ItemResource before = delegate.getResource();
            int exchanged = delegate.exchange(newResource, amount, transaction);
            if (exchanged > 0 && !delegate.getResource().equals(before)) {
                markChanged(transaction);
            }
            return exchanged;
        }

        private void markChanged(@Nullable TransactionContext transaction) {
            if (transaction == null) {
                inventory.setChanged();
            } else {
                if (commitJournal == null) {
                    commitJournal = new RootCommitJournal(inventory::setChanged);
                }
                commitJournal.updateSnapshots(transaction);
            }
        }
    }
}
