package io.github.joelyeen.mekanismfabric.compat.transfer.transaction;

import java.util.Objects;

/** Runs an action once the outermost transaction commits. Never runs if any enclosing transaction aborts. */
public class RootCommitJournal extends SnapshotJournal<Boolean> {

    private final Runnable action;

    public RootCommitJournal(Runnable action) {
        this.action = Objects.requireNonNull(action, "action");
    }

    @Override
    protected Boolean createSnapshot() {
        return Boolean.TRUE;
    }

    @Override
    protected void revertToSnapshot(Boolean snapshot) {
    }

    @Override
    protected void onRootCommit(Boolean originalState) {
        action.run();
    }
}
