package io.github.joelyeen.mekanismfabric.compat.transfer.transaction;

import java.util.ArrayList;
import java.util.List;

/**
 * Tracks snapshots of mutable state per transaction nesting depth so state can be reverted on abort.
 * Call {@link #updateSnapshots(TransactionContext)} before every modification.
 */
public abstract class SnapshotJournal<T> implements TransactionContext.CloseCallback {

    private static final Object ABSENT = new Object();

    private final List<Object> snapshots = new ArrayList<>();

    protected abstract T createSnapshot();

    protected abstract void revertToSnapshot(T snapshot);

    protected void onRootCommit(T originalState) {
    }

    public void updateSnapshots(TransactionContext transaction) {
        if (transaction == null) {
            return;
        }
        int depth = transaction.depth();
        while (snapshots.size() <= depth) {
            snapshots.add(ABSENT);
        }
        if (snapshots.get(depth) == ABSENT) {
            snapshots.set(depth, createSnapshot());
            transaction.addCloseCallback(this);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public final void onClose(TransactionContext transaction, TransactionContext.Result result) {
        int depth = transaction.depth();
        if (depth < 0 || depth >= snapshots.size()) {
            return;
        }
        Object stored = snapshots.set(depth, ABSENT);
        if (stored == ABSENT) {
            return;
        }
        T snapshot = (T) stored;
        if (result.wasAborted()) {
            revertToSnapshot(snapshot);
        } else if (depth == 0) {
            onRootCommit(snapshot);
        } else if (snapshots.get(depth - 1) == ABSENT) {
            snapshots.set(depth - 1, snapshot);
            transaction.getOpenContext(depth - 1).addCloseCallback(this);
        }
        while (!snapshots.isEmpty() && snapshots.get(snapshots.size() - 1) == ABSENT) {
            snapshots.remove(snapshots.size() - 1);
        }
    }
}
