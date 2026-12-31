package io.github.joelyeen.mekanismfabric.compat.transfer.item;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.SnapshotJournal;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** In-memory item handler backed by a fixed-size list of stacks, with transaction snapshot rollback. */
public class ItemStacksResourceHandler extends SnapshotJournal<List<ItemStack>> implements ResourceHandler<ItemResource> {

    private final List<ItemStack> stacks;

    public ItemStacksResourceHandler(int size) {
        if (size < 0) {
            throw new IllegalArgumentException("Negative size: " + size);
        }
        stacks = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            stacks.add(ItemStack.EMPTY);
        }
    }

    public void set(int index, ItemResource resource, int amount) {
        stacks.set(index, resource.isEmpty() || amount <= 0 ? ItemStack.EMPTY : resource.toStack(amount));
    }

    @Override
    public int size() {
        return stacks.size();
    }

    @Override
    public ItemResource getResource(int index) {
        ItemStack stack = stacks.get(index);
        return stack.isEmpty() ? ItemResource.EMPTY : ItemResource.of(stack);
    }

    @Override
    public long getAmountAsLong(int index) {
        ItemStack stack = stacks.get(index);
        return stack.isEmpty() ? 0 : stack.getCount();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return resource.isEmpty() ? 99 : resource.getMaxStackSize();
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return true;
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return 0;
        }
        ItemStack current = stacks.get(index);
        int max = resource.getMaxStackSize();
        int inserted;
        if (current.isEmpty()) {
            inserted = Math.min(amount, max);
        } else if (resource.matches(current)) {
            inserted = Math.min(amount, max - current.getCount());
        } else {
            return 0;
        }
        if (inserted <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        stacks.set(index, current.isEmpty() ? resource.toStack(inserted) : current.copyWithCount(current.getCount() + inserted));
        return inserted;
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        ItemStack current = stacks.get(index);
        if (amount == 0 || current.isEmpty() || !resource.matches(current)) {
            return 0;
        }
        int extracted = Math.min(amount, current.getCount());
        updateSnapshots(transaction);
        stacks.set(index, current.getCount() == extracted ? ItemStack.EMPTY : current.copyWithCount(current.getCount() - extracted));
        return extracted;
    }

    @Override
    protected List<ItemStack> createSnapshot() {
        List<ItemStack> copy = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            copy.add(stack.copy());
        }
        return copy;
    }

    @Override
    protected void revertToSnapshot(List<ItemStack> snapshot) {
        stacks.clear();
        for (ItemStack stack : snapshot) {
            stacks.add(stack.copy());
        }
    }
}
