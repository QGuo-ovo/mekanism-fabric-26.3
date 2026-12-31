package io.github.joelyeen.mekanismfabric.compat.transfer.transaction;

/**
 * A possibly nested transaction context. Changes made under a context are only permanent if the outermost
 * transaction commits; closing a context without committing it aborts it and rolls back journaled state.
 */
public interface TransactionContext {

    /** {@return nesting depth: 0 for a root transaction, 1 for its child, and so on} */
    int depth();

    /**
     * Returns the open context at {@code depth} along this context's ancestor chain.
     *
     * @param depth a value in {@code 0..depth()}
     */
    TransactionContext getOpenContext(int depth);

    /** Registers a callback invoked when this context closes. Callbacks run in reverse registration order. */
    void addCloseCallback(CloseCallback callback);

    /** Registers a callback invoked when the outermost transaction closes, or sooner with ABORTED if the chain aborts. */
    void addOuterCloseCallback(OuterCloseCallback callback);

    enum Result {
        ABORTED,
        COMMITTED;

        public boolean wasAborted() {
            return this == ABORTED;
        }

        public boolean wasCommitted() {
            return this == COMMITTED;
        }
    }

    @FunctionalInterface
    interface CloseCallback {

        void onClose(TransactionContext transaction, Result result);
    }

    @FunctionalInterface
    interface OuterCloseCallback {

        void afterOuterClose(Result result);
    }
}
