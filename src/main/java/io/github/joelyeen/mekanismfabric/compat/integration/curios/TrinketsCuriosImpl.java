package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import eu.pb4.trinkets.api.TrinketAttachment;
import eu.pb4.trinkets.api.TrinketInventory;
import eu.pb4.trinkets.api.TrinketSlotAccess;
import eu.pb4.trinkets.api.TrinketSlotUtils;
import eu.pb4.trinkets.api.TrinketsApi;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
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
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.RootCommitJournal;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Actual Trinkets-backed implementation. Never load this class directly; go through {@link CuriosCompatHelper} or
 * {@link CuriosCompatBridge} which verify Trinkets is present first.
 */
final class TrinketsCuriosImpl {

    private static final Comparator<TrinketInventory> INVENTORY_ORDER = Comparator
          .comparingInt((TrinketInventory inv) -> inv.slotType().order())
          .thenComparing(inv -> inv.slotType().getId());

    /**
     * Per-attachment cache of the flattened slot layout (sorted inventories and the flat view over the functional
     * slots). Lookups are validated against the live attachment contents on every use, so a stale entry is simply
     * rebuilt. All access to the map is guarded by synchronizing on it.
     * <p>
     * Keys are weak so layouts die with their entity. The cached values deliberately only keep <em>weak</em>
     * references to the {@link TrinketInventory} instances: every inventory strongly references its attachment (and
     * through it the entity), so holding an inventory strongly in the value would pin the weak key and leak every
     * entity that was ever queried.
     */
    private static final Map<TrinketAttachment, SlotLayout> LAYOUT_CACHE = new WeakHashMap<>();

    private TrinketsCuriosImpl() {
    }

    @Nullable
    private static TrinketAttachment getAttachment(LivingEntity entity) {
        return TrinketsApi.getAttachment(entity);
    }

    private static SlotLayout layoutFor(TrinketAttachment attachment) {
        synchronized (LAYOUT_CACHE) {
            SlotLayout cached = LAYOUT_CACHE.get(attachment);
            if (cached != null && cached.matches(attachment)) {
                return cached;
            }
            SlotLayout built = SlotLayout.build(attachment);
            LAYOUT_CACHE.put(attachment, built);
            return built;
        }
    }

    static Optional<CuriosSlotTarget> findFirstCurioSlotTarget(LivingEntity entity, Predicate<ItemStack> filter) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return Optional.empty();
        }
        SlotLayout layout = layoutFor(attachment);
        for (WeakReference<TrinketInventory> ref : layout.sorted) {
            TrinketInventory inv = ref.get();
            if (inv == null || inv.slotType().isVanityOnly()) {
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
        SlotLayout layout = layoutFor(attachment);
        for (WeakReference<TrinketInventory> ref : layout.sorted) {
            TrinketInventory inv = ref.get();
            if (inv == null || inv.slotType().isVanityOnly()) {
                continue;
            }
            int size = inv.getContainerSize();
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inv.getItem(slot);
                if (stack != null && !stack.isEmpty() && filter.test(ItemAccessUtils.sideEffectFreeAccess(stack, 1))) {
                    return new TrinketSlotItemAccess(stack, inv);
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
            SlotLayout layout = layoutFor(attachment);
            for (WeakReference<TrinketInventory> ref : layout.sorted) {
                TrinketInventory inv = ref.get();
                if (inv != null && inv.slotType().getId().equals(slotType)) {
                    target = inv;
                    break;
                }
            }
        }
        //Vanity-only slots are cosmetic and must never be read or modified through the functional curio paths.
        if (target == null || target.slotType().isVanityOnly() || slot < 0 || slot >= target.getContainerSize()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = target.getItem(slot);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    @Nullable
    static ResourceHandler<ItemResource> getInventory(LivingEntity entity) {
        TrinketAttachment attachment = getAttachment(entity);
        if (attachment == null) {
            return null;
        }
        //Only the handler is created per call: ContainerResourceHandler is a SnapshotJournal and carries the snapshot
        //state of one transaction, so it must never be shared. The container and its immutable slot index array are
        //cached in the layout, avoiding a fresh identity int[] on every HUD/radiation/charging query.
        SlotLayout layout = layoutFor(attachment);
        return new ContainerResourceHandler(layout.container, layout.containerSlots());
    }

    /**
     * Cached view over the sorted inventories of one attachment, plus the flat {@link CompositeTrinketContainer}
     * covering only functional (non vanity-only) slots. Inventories are held through weak references, see
     * {@link #LAYOUT_CACHE}.
     */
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
            Map<String, TrinketInventory> inventories = attachment.getInventories();
            List<TrinketInventory> list = new ArrayList<>(inventories.size());
            for (TrinketInventory inv : inventories.values()) {
                if (inv != null) {
                    list.add(inv);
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
                TrinketInventory inv = list.get(i);
                int size = inv.getContainerSize();
                ids[i] = inv.slotType().getId();
                sorted[i] = new WeakReference<>(inv);
                sizes[i] = size;
                if (!inv.slotType().isVanityOnly()) {
                    for (int slot = 0; slot < size; slot++) {
                        owners.add(sorted[i]);
                        localSlots.add(slot);
                    }
                }
            }
            int[] slotIndices = new int[localSlots.size()];
            for (int i = 0; i < slotIndices.length; i++) {
                slotIndices[i] = localSlots.get(i);
            }
            WeakReference<TrinketInventory>[] ownerRefs = owners.toArray(new WeakReference[0]);
            return new SlotLayout(ids, sorted, sizes, new CompositeTrinketContainer(ownerRefs, slotIndices));
        }

        int[] containerSlots() {
            return container.slots;
        }

        /**
         * O(k) signature check: every live inventory must still be the one cached under its slot id (identity catches
         * attachment rebuilds, which recreate the inventories) and must still have the same container size (catches
         * slot count changes). The live map must not contain any additional inventory either.
         */
        boolean matches(TrinketAttachment attachment) {
            Map<String, TrinketInventory> inventories = attachment.getInventories();
            int count = ids.length;
            if (inventories.size() != count) {
                return false;
            }
            for (int i = 0; i < count; i++) {
                TrinketInventory live = inventories.get(ids[i]);
                if (live == null || live != sorted[i].get() || live.getContainerSize() != sizes[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * {@link ItemAccess} over the live {@link ItemStack} stored in a Trinket slot. The stack is mutated in place (via
     * the component-backed access) so the slot always sees the new state; any successful mutation additionally marks
     * the owning inventory dirty, but only once the enclosing transaction actually commits (immediately when there is
     * no transaction). Simulated and aborted transactions therefore never emit a dirty notification.
     */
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
        public int insert(ItemResource resource, int amount, TransactionContext transaction) {
            int inserted = delegate.insert(resource, amount, transaction);
            if (inserted > 0) {
                markChanged(transaction);
            }
            return inserted;
        }

        @Override
        public int extract(ItemResource resource, int amount, TransactionContext transaction) {
            int extracted = delegate.extract(resource, amount, transaction);
            if (extracted > 0) {
                markChanged(transaction);
            }
            return extracted;
        }

        @Override
        public int exchange(ItemResource newResource, int amount, TransactionContext transaction) {
            ItemResource before = delegate.getResource();
            int exchanged = delegate.exchange(newResource, amount, transaction);
            //Only notify when the stack really changed; StackItemAccess returns the current amount for no-op exchanges.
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
                //The journal only registers a close callback (it has no state to snapshot), so registering it after
                //the mutation is enough: it fires on root commit and is dropped if any ancestor transaction aborts.
                commitJournal.updateSnapshots(transaction);
            }
        }
    }

    /**
     * Flat view over all functional Trinket slot indices backed directly by their {@link TrinketInventory}. The
     * instance is cached per attachment and never handed out except wrapped in a fresh
     * {@link ContainerResourceHandler}; its dirty-tracking buffers are only touched by the thread using the entity.
     * <p>
     * Transaction semantics: {@link #setItem} no longer notifies the underlying inventories. Instead it remembers the
     * value each written slot had before the first write of the current dirty window ({@link #pending} /
     * {@link #pendingOld}); {@link #setChanged()} compares the current slot contents against those remembered values
     * and marks only the owners that really changed. {@link ContainerResourceHandler} calls {@code setChanged()}
     * immediately for non-transactional writes and on root commit for transactional writes, while simulation
     * transactions and rollbacks only write through {@link #setItem}: once reverted, the slot matches the remembered
     * value again, so rollbacks never dirty the real inventory.
     * <p>
     * {@code canPlaceItem} delegates to {@link TrinketSlotUtils#mayPlace}, so slot validators and equip callbacks are
     * honoured just like in a real Trinkets slot. {@code canTakeItem} intentionally keeps the permissive
     * {@link Container} default: a transactional component update is an extract+insert exchange, and the insert half
     * has to be accepted for the exchange to round-trip (items already sitting in a slot stay chargeable/updatable).
     */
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
            boolean aEmpty = a == null || a.isEmpty();
            boolean bEmpty = b == null || b.isEmpty();
            if (aEmpty || bEmpty) {
                return aEmpty == bEmpty;
            }
            return ItemStack.matches(a, b);
        }

        @Override
        public int getContainerSize() {
            return slots.length;
        }

        @Override
        public int getMaxStackSize() {
            int max = Integer.MAX_VALUE;
            for (WeakReference<TrinketInventory> ref : owners) {
                TrinketInventory inv = ref.get();
                if (inv != null) {
                    max = Math.min(max, inv.getMaxStackSize());
                }
            }
            return max == Integer.MAX_VALUE ? 0 : max;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            int max = Integer.MAX_VALUE;
            for (WeakReference<TrinketInventory> ref : owners) {
                TrinketInventory inv = ref.get();
                if (inv != null) {
                    max = Math.min(max, inv.getMaxStackSize(stack));
                }
            }
            return max == Integer.MAX_VALUE ? 0 : max;
        }

        @Override
        public boolean canPlaceItem(int index, ItemStack stack) {
            if (!inBounds(index) || stack == null) {
                return false;
            }
            TrinketInventory inv = owners[index].get();
            if (inv == null) {
                return false;
            }
            TrinketSlotAccess access = inv.getSlotAccess(slots[index]);
            return access != null && TrinketSlotUtils.mayPlace(access, stack);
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
            TrinketInventory inv = owners[index].get();
            if (inv == null) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = inv.getItem(slots[index]);
            return stack == null ? ItemStack.EMPTY : stack;
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            if (!inBounds(index)) {
                return ItemStack.EMPTY;
            }
            TrinketInventory inv = owners[index].get();
            if (inv == null) {
                return ItemStack.EMPTY;
            }
            //Dirty notification is left to setChanged(), which ContainerResourceHandler invokes on commit, exactly
            //like for setItem; only removeItemNoUpdate (which never goes through the handler) notifies directly.
            ItemStack removed = inv.removeItem(slots[index], count);
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            if (!inBounds(index)) {
                return ItemStack.EMPTY;
            }
            TrinketInventory inv = owners[index].get();
            if (inv == null) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = inv.removeItemNoUpdate(slots[index]);
            if (removed != null && !removed.isEmpty()) {
                inv.setChanged();
            }
            return removed == null ? ItemStack.EMPTY : removed;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (!inBounds(index)) {
                return;
            }
            TrinketInventory inv = owners[index].get();
            if (inv == null) {
                return;
            }
            int localSlot = slots[index];
            ItemStack newStack = stack == null ? ItemStack.EMPTY : stack;
            ItemStack current = inv.getItem(localSlot);
            if (sameStack(current, newStack)) {
                //No-op write (for example a rollback restoring a slot that was not actually modified): nothing to do.
                return;
            }
            if (!pending[index]) {
                pending[index] = true;
                pendingOld[index] = current == null || current.isEmpty() ? ItemStack.EMPTY : current.copy();
            }
            inv.setItem(localSlot, newStack);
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
                TrinketInventory inv = owners[i].get();
                if (inv == null) {
                    continue;
                }
                ItemStack current = inv.getItem(slots[i]);
                if (sameStack(old, current) || inv == lastMarked) {
                    continue;
                }
                //Owners appear in consecutive slot order, so remembering the last notified one avoids notifying the
                //same inventory more than once per commit.
                lastMarked = inv;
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
            setChanged();
        }
    }
}
