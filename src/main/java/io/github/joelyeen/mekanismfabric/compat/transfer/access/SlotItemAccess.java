package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.SnapshotJournal;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;

/** Base class for accesses backed by a replaceable single {@link ItemStack} slot, with snapshot rollback. */
abstract class SlotItemAccess extends SnapshotJournal<ItemStack> implements ItemAccess {

    protected abstract ItemStack stack();

    protected abstract void set(ItemStack stack);

    /** {@return the maximum number of items this slot can hold regardless of item type} */
    protected int slotLimit() {
        return Integer.MAX_VALUE;
    }

    /** Hook for subclasses (e.g. containers) to be notified after commit or rollback. */
    protected void onAccessChanged() {
    }

    @Override
    public ItemResource getResource() {
        ItemStack current = stack();
        return current.isEmpty() ? ItemResource.EMPTY : ItemResource.of(current);
    }

    @Override
    public int getAmount() {
        ItemStack current = stack();
        return current.isEmpty() ? 0 : current.getCount();
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return 0;
        }
        ItemStack current = stack();
        int max = Math.min(slotLimit(), resource.getMaxStackSize());
        if (max <= 0) {
            return 0;
        }
        int inserted;
        if (current.isEmpty()) {
            inserted = Math.min(amount, max);
            updateSnapshots(transaction);
            set(resource.toStack(inserted));
        } else if (resource.matches(current)) {
            inserted = Math.min(amount, max - current.getCount());
            if (inserted <= 0) {
                return 0;
            }
            updateSnapshots(transaction);
            current.grow(inserted);
        } else {
            return 0;
        }
        if (transaction == null) {
            onAccessChanged();
        }
        return inserted;
    }

    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        ItemStack current = stack();
        if (amount == 0 || current.isEmpty() || !resource.matches(current)) {
            return 0;
        }
        int extracted = Math.min(amount, current.getCount());
        updateSnapshots(transaction);
        current.shrink(extracted);
        if (current.isEmpty() || current.getCount() <= 0) {
            set(ItemStack.EMPTY);
        }
        if (transaction == null) {
            onAccessChanged();
        }
        return extracted;
    }

    @Override
    protected ItemStack createSnapshot() {
        return stack().copy();
    }

    @Override
    protected void revertToSnapshot(ItemStack snapshot) {
        set(snapshot.copy());
        onAccessChanged();
    }

    @Override
    protected void onRootCommit(ItemStack originalState) {
        onAccessChanged();
    }
}
