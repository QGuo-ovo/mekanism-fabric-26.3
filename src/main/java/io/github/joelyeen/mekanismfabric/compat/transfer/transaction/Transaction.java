package io.github.joelyeen.mekanismfabric.compat.transfer.transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A transaction. Use with try-with-resources: a transaction that is closed without {@link #commit()} is aborted.
 * <pre>{@code
 * try (Transaction transaction = Transaction.openRoot()) {
 *     // ... simulate or perform transfers ...
 *     transaction.commit();
 * }
 * }</pre>
 * Transactions are bound to the thread that opened them, and only the innermost open transaction may be used.
 */
public final class Transaction implements TransactionContext, AutoCloseable {

    private static final ThreadLocal<List<Transaction>> OPEN = ThreadLocal.withInitial(ArrayList::new);

    /**
     * Opens a new root transaction. There must not be another transaction open on this thread.
     */
    public static Transaction openRoot() {
        List<Transaction> stack = OPEN.get();
        if (!stack.isEmpty()) {
            throw new IllegalStateException("Cannot open a root transaction while another transaction is open on this thread");
        }
        return push(null, stack);
    }

    /**
     * Opens a transaction nested in the given parent, or a root transaction if the parent is {@code null}.
     * The parent must be the innermost open transaction.
     */
    public static Transaction open(TransactionContext parent) {
        if (parent == null) {
            return openRoot();
        }
        List<Transaction> stack = OPEN.get();
        if (stack.isEmpty() || stack.getLast() != parent) {
            throw new IllegalStateException("The parent must be the innermost open transaction on this thread");
        }
        return push((Transaction) parent, stack);
    }

    /**
     * The innermost transaction currently open on this thread, or {@code null} if there is none.
     */
    public static Transaction getCurrentOpenedTransaction() {
        List<Transaction> stack = OPEN.get();
        return stack.isEmpty() ? null : stack.getLast();
    }

    private static Transaction push(Transaction parent, List<Transaction> stack) {
        Transaction transaction = new Transaction(parent, stack.size());
        stack.add(transaction);
        return transaction;
    }

    private final Transaction parent; //null for a root transaction
    private final int depth;
    //Mostly a simulation transaction without any callbacks, so these lists are created on first use
    private List<CloseCallback> closeCallbacks;
    private List<OuterCloseCallback> outerCloseCallbacks;
    private boolean closed;

    private Transaction(Transaction parent, int depth) {
        this.parent = parent;
        this.depth = depth;
    }

    @Override
    public int depth() {
        return depth;
    }

    @Override
    public TransactionContext getOpenContext(int depth) {
        if (depth < 0 || depth > this.depth) {
            throw new IndexOutOfBoundsException("Depth " + depth + " is outside of 0.." + this.depth);
        }
        Transaction transaction = this;
        while (transaction.depth > depth) {
            transaction = Objects.requireNonNull(transaction.parent);
        }
        return transaction;
    }

    @Override
    public void addCloseCallback(CloseCallback callback) {
        ensureOpen();
        Objects.requireNonNull(callback);
        if (closeCallbacks == null) {
            closeCallbacks = new ArrayList<>(2);
        }
        closeCallbacks.add(callback);
    }

    @Override
    public void addOuterCloseCallback(OuterCloseCallback callback) {
        ensureOpen();
        Objects.requireNonNull(callback);
        if (outerCloseCallbacks == null) {
            outerCloseCallbacks = new ArrayList<>(2);
        }
        outerCloseCallbacks.add(callback);
    }

    /**
     * Commits this transaction. Its changes become part of the parent transaction, or final if this is a root.
     */
    public void commit() {
        finish(Result.COMMITTED);
    }

    /**
     * Aborts this transaction, rolling back its changes. Called automatically by {@link #close()} if not committed.
     */
    public void abort() {
        finish(Result.ABORTED);
    }

    @Override
    public void close() {
        if (!closed) {
            finish(Result.ABORTED);
        }
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("Transaction is already closed");
        }
    }

    private void finish(Result result) {
        ensureOpen();
        List<Transaction> stack = OPEN.get();
        if (stack.isEmpty() || stack.getLast() != this) {
            throw new IllegalStateException("Only the innermost open transaction can be closed");
        }
        closed = true;
        stack.removeLast();
        try {
            //Run close callbacks in reverse order. They may look up this transaction's parents by depth, which are still open
            if (closeCallbacks != null) {
                for (int i = closeCallbacks.size() - 1; i >= 0; i--) {
                    closeCallbacks.get(i).onClose(this, result);
                }
            }
        } finally {
            if (stack.isEmpty()) {
                //Root transaction, nothing is outside of it anymore
                runOuterCallbacks(result);
            } else if (result.wasCommitted()) {
                //Let the parent run them when it closes
                if (outerCloseCallbacks != null) {
                    Transaction parentTransaction = Objects.requireNonNull(parent);
                    if (parentTransaction.outerCloseCallbacks == null) {
                        parentTransaction.outerCloseCallbacks = new ArrayList<>(outerCloseCallbacks);
                    } else {
                        parentTransaction.outerCloseCallbacks.addAll(outerCloseCallbacks);
                    }
                }
            } else {
                runOuterCallbacks(Result.ABORTED);
            }
            if (stack.isEmpty()) {
                //Keep the per-thread stack (now empty) so the next root transaction reuses its backing array instead of reallocating it every tick
                stack.clear();
            }
        }
    }

    private void runOuterCallbacks(Result result) {
        if (outerCloseCallbacks == null) {
            return;
        }
        for (int i = outerCloseCallbacks.size() - 1; i >= 0; i--) {
            outerCloseCallbacks.get(i).afterOuterClose(result);
        }
    }
}
