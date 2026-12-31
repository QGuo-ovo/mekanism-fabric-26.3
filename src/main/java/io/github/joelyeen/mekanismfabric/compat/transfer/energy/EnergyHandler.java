package io.github.joelyeen.mekanismfabric.compat.transfer.energy;

import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;

/** Storage for a single energy buffer, addressed in Joules. */
public interface EnergyHandler {

    long getAmountAsLong();

    long getCapacityAsLong();

    int insert(int amount, TransactionContext transaction);

    int extract(int amount, TransactionContext transaction);

    default int getAmountAsInt() {
        return (int) Math.min(Integer.MAX_VALUE, getAmountAsLong());
    }

    default int getCapacityAsInt() {
        return (int) Math.min(Integer.MAX_VALUE, getCapacityAsLong());
    }

    static void checkAmount(int amount) {
        TransferPreconditions.checkNonNegative(amount);
    }
}
