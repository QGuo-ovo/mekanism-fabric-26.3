package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import java.util.List;

/** A stateless item handler whose indices delegate to a fixed list of slot accesses. */
class SlotsResourceHandler implements ResourceHandler<ItemResource> {

    private final List<SlotItemAccess> slots;

    SlotsResourceHandler(List<? extends SlotItemAccess> slots) {
        this.slots = List.copyOf(slots);
    }

    @Override
    public int size() {
        return slots.size();
    }

    @Override
    public ItemResource getResource(int index) {
        return slots.get(index).getResource();
    }

    @Override
    public long getAmountAsLong(int index) {
        return slots.get(index).getAmount();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        long slotLimit = slots.get(index).slotLimit();
        return resource.isEmpty() ? slotLimit : Math.min(slotLimit, resource.getMaxStackSize());
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return true;
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return slots.get(index).insert(resource, amount, transaction);
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return slots.get(index).extract(resource, amount, transaction);
    }
}
