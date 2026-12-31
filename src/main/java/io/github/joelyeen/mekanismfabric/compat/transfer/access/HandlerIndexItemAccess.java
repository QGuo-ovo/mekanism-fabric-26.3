package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;

/** An access to a single index of an item {@link ResourceHandler}. */
final class HandlerIndexItemAccess implements ItemAccess {

    private final ResourceHandler<ItemResource> handler;
    private final int index;
    private final boolean strict;

    HandlerIndexItemAccess(ResourceHandler<ItemResource> handler, int index) {
        this(handler, index, false);
    }

    HandlerIndexItemAccess(ResourceHandler<ItemResource> handler, int index, boolean strict) {
        this.handler = handler;
        this.index = index;
        this.strict = strict;
        if (strict && (index < 0 || index >= handler.size())) {
            throw new IndexOutOfBoundsException("Handler index " + index + " out of range 0.." + (handler.size() - 1));
        }
    }

    private boolean inBounds() {
        return index >= 0 && index < handler.size();
    }

    @Override
    public ItemResource getResource() {
        return inBounds() ? handler.getResource(index) : ItemResource.EMPTY;
    }

    @Override
    public int getAmount() {
        return inBounds() ? handler.getAmountAsInt(index) : 0;
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        return inBounds() ? handler.insert(index, resource, amount, transaction) : 0;
    }

    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        return inBounds() ? handler.extract(index, resource, amount, transaction) : 0;
    }
}
