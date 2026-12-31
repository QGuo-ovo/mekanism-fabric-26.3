package io.github.joelyeen.mekanismfabric.compat.transfer;

import io.github.joelyeen.mekanismfabric.compat.transfer.resource.Resource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;

/**
 * Storage of a resource type across indexed slots/tanks. Passing a non-null {@link TransactionContext} makes the
 * change revertible on abort; passing {@code null} applies the change immediately.
 */
public interface ResourceHandler<T extends Resource> {

    @SuppressWarnings("unchecked")
    static <T extends Resource> Class<ResourceHandler<T>> asClass() {
        return (Class<ResourceHandler<T>>) (Class<?>) ResourceHandler.class;
    }

    int size();

    T getResource(int index);

    long getAmountAsLong(int index);

    long getCapacityAsLong(int index, T resource);

    boolean isValid(int index, T resource);

    int insert(int index, T resource, int amount, TransactionContext transaction);

    int extract(int index, T resource, int amount, TransactionContext transaction);

    default int insert(T resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int inserted = 0;
        for (int i = 0, size = size(); i < size && inserted < amount; i++) {
            inserted += insert(i, resource, amount - inserted, transaction);
        }
        return inserted;
    }

    default int extract(T resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int extracted = 0;
        for (int i = 0, size = size(); i < size && extracted < amount; i++) {
            extracted += extract(i, resource, amount - extracted, transaction);
        }
        return extracted;
    }

    default int getAmountAsInt(int index) {
        return (int) Math.min(Integer.MAX_VALUE, getAmountAsLong(index));
    }

    default int getCapacityAsInt(int index, T resource) {
        return (int) Math.min(Integer.MAX_VALUE, getCapacityAsLong(index, resource));
    }
}
