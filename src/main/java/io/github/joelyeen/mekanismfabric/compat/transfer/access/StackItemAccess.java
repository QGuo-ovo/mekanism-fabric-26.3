package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.SnapshotJournal;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;

/** Access that mutates a standalone {@link ItemStack} instance in place. */
final class StackItemAccess extends SnapshotJournal<ItemStack> implements ItemAccess {

    private final ItemStack stack;

    StackItemAccess(ItemStack stack) {
        this.stack = stack;
    }

    @Override
    public ItemResource getResource() {
        return stack.isEmpty() ? ItemResource.EMPTY : ItemResource.of(stack);
    }

    @Override
    public int getAmount() {
        return stack.isEmpty() ? 0 : stack.getCount();
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0 || stack.isEmpty() || !resource.matches(stack)) {
            return 0;
        }
        int room = resource.getMaxStackSize() - stack.getCount();
        int inserted = Math.min(amount, room);
        if (inserted > 0) {
            updateSnapshots(transaction);
            stack.grow(inserted);
        }
        return Math.max(0, inserted);
    }

    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0 || stack.isEmpty() || !resource.matches(stack)) {
            return 0;
        }
        int extracted = Math.min(amount, stack.getCount());
        updateSnapshots(transaction);
        stack.shrink(extracted);
        return extracted;
    }

    @Override
    public int exchange(ItemResource newResource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        if (amount == 0 || stack.isEmpty()) {
            return 0;
        }
        if (newResource.isEmpty()) {
            return extract(getResource(), amount, transaction);
        }
        if (newResource.getItem() != stack.getItem() || amount < stack.getCount()) {
            //Cannot change item type in place, or give different components to only part of one stack
            return 0;
        }
        if (newResource.matches(stack)) {
            return stack.getCount();
        }
        updateSnapshots(transaction);
        StackComponents.assign(stack, newResource.toStack(stack.getCount()));
        return stack.getCount();
    }

    @Override
    protected ItemStack createSnapshot() {
        return stack.copy();
    }

    @Override
    protected void revertToSnapshot(ItemStack snapshot) {
        stack.setCount(snapshot.getCount());
        StackComponents.assign(stack, snapshot);
    }
}
