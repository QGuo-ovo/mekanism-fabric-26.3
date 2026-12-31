package io.github.joelyeen.mekanismfabric.compat.transfer.transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.Result;

/**
 * A closable, nestable transaction. Closing without committing aborts. Supports bidirectional bridging with Fabric's
 * transfer API via {@link #fromFabric(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext)} and
 * {@link #toFabric(TransactionContext)}.
 */
public final class Transaction implements TransactionContext, AutoCloseable {

    private static final ThreadLocal<List<Transaction>> OPEN = ThreadLocal.withInitial(ArrayList::new);

    public static Transaction openRoot() {
        List<Transaction> stack = OPEN.get();
        if (!stack.isEmpty()) {
            throw new IllegalStateException("Cannot open a root transaction while another transaction is open on this thread");
        }
        Transaction tx = new Transaction(null, 0, null);
        stack.add(tx);
        return tx;
    }

    public static Transaction open(TransactionContext parent) {
        if (parent == null) {
            return openRoot();
        }
        List<Transaction> stack = OPEN.get();
        if (parent instanceof Transaction parentTx) {
            if (stack.isEmpty() || stack.getLast() != parentTx || parentTx.closed) {
                throw new IllegalStateException("The parent must be the innermost open transaction on this thread");
            }
            Transaction tx = new Transaction(parentTx, parentTx.depth + 1, null);
            stack.add(tx);
            return tx;
        }
        net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext fabricParent = toFabric(parent);
        net.fabricmc.fabric.api.transfer.v1.transaction.Transaction handle = fabricParent != null
              ? net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openNested(fabricParent)
              : null;
        Transaction tx = new Transaction(parent, parent.depth() + 1, handle);
        stack.add(tx);
        return tx;
    }

    public static Transaction getCurrentOpenedTransaction() {
        List<Transaction> stack = OPEN.get();
        return stack.isEmpty() ? null : stack.getLast();
    }

    /** Wraps a Fabric transaction context as a Mekanism {@link TransactionContext}, or returns {@code null}. */
    public static TransactionContext fromFabric(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext fabricContext) {
        if (fabricContext == null) {
            return null;
        }
        if (fabricContext instanceof FabricHandle handle) {
            return handle.delegate;
        }
        return new FabricContextAdapter(fabricContext);
    }

    /** Adapts a Mekanism {@link TransactionContext} to a Fabric transaction context, or returns {@code null}. */
    public static net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext toFabric(TransactionContext context) {
        if (context == null) {
            return null;
        }
        if (context instanceof FabricContextAdapter adapter) {
            return adapter.delegate;
        }
        return new MekToFabricContext(context);
    }

    private static TransactionContext.Result fromFabricResult(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.Result result) {
        return result.wasCommitted() ? TransactionContext.Result.COMMITTED : TransactionContext.Result.ABORTED;
    }

    private static net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.Result toFabricResult(TransactionContext.Result result) {
        return result.wasCommitted()
              ? net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.Result.COMMITTED
              : net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.Result.ABORTED;
    }

    private final TransactionContext parent;
    private final int depth;
    private final net.fabricmc.fabric.api.transfer.v1.transaction.Transaction fabricHandle;
    private List<CloseCallback> closeCallbacks;
    private List<OuterCloseCallback> outerCloseCallbacks;
    private boolean closed;

    private Transaction(TransactionContext parent, int depth, net.fabricmc.fabric.api.transfer.v1.transaction.Transaction fabricHandle) {
        this.parent = parent;
        this.depth = depth;
        this.fabricHandle = fabricHandle;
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
        if (depth == this.depth) {
            return this;
        }
        if (parent instanceof Transaction) {
            return parent.getOpenContext(depth);
        }
        if (fabricHandle != null) {
            return fromFabric(fabricHandle.getOpenTransaction(depth));
        }
        return Objects.requireNonNull(parent).getOpenContext(depth);
    }

    @Override
    public void addCloseCallback(CloseCallback callback) {
        ensureOpen();
        Objects.requireNonNull(callback, "callback");
        if (closeCallbacks == null) {
            closeCallbacks = new ArrayList<>(2);
        }
        closeCallbacks.add(callback);
    }

    @Override
    public void addOuterCloseCallback(OuterCloseCallback callback) {
        ensureOpen();
        Objects.requireNonNull(callback, "callback");
        if (fabricHandle != null) {
            fabricHandle.addOuterCloseCallback(result -> callback.afterOuterClose(fromFabricResult(result)));
            return;
        }
        if (outerCloseCallbacks == null) {
            outerCloseCallbacks = new ArrayList<>(2);
        }
        outerCloseCallbacks.add(callback);
    }

    public void commit() {
        if (fabricHandle != null) {
            finishFabric(true);
        } else {
            finish(Result.COMMITTED);
        }
    }

    public void abort() {
        if (fabricHandle != null) {
            finishFabric(false);
        } else {
            finish(Result.ABORTED);
        }
    }

    @Override
    public void close() {
        if (!closed) {
            if (fabricHandle != null) {
                finishFabric(false);
            } else {
                finish(Result.ABORTED);
            }
        }
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("Transaction is already closed");
        }
    }

    private void popFromStack() {
        List<Transaction> stack = OPEN.get();
        if (stack.isEmpty() || stack.getLast() != this) {
            throw new IllegalStateException("Only the innermost open transaction can be closed");
        }
        stack.remove(stack.size() - 1);
    }

    private void finishFabric(boolean commit) {
        ensureOpen();
        popFromStack();
        closed = true;
        try {
            runCloseCallbacks(commit ? Result.COMMITTED : Result.ABORTED);
            closeCallbacks = null;
            if (commit) {
                fabricHandle.commit();
            } else {
                fabricHandle.abort();
            }
        } finally {
            fabricHandle.close();
        }
    }

    private void finish(Result result) {
        ensureOpen();
        List<Transaction> stack = OPEN.get();
        if (stack.isEmpty() || stack.getLast() != this) {
            throw new IllegalStateException("Only the innermost open transaction can be closed");
        }
        closed = true;
        stack.remove(stack.size() - 1);

        RuntimeException failure = null;
        try {
            failure = runCloseCallbacksCollect(result);
        } finally {
            if (stack.isEmpty()) {
                try {
                    runOuterCallbacks(result);
                } catch (RuntimeException e) {
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            } else if (outerCloseCallbacks != null && !outerCloseCallbacks.isEmpty()) {
                //Propagate outer callbacks to the parent so they only run when the outermost transaction closes
                Transaction parentTx = (Transaction) Objects.requireNonNull(parent);
                if (parentTx.outerCloseCallbacks == null) {
                    parentTx.outerCloseCallbacks = new ArrayList<>(outerCloseCallbacks);
                } else {
                    parentTx.outerCloseCallbacks.addAll(outerCloseCallbacks);
                }
            }
            closeCallbacks = null;
            outerCloseCallbacks = null;
        }
        if (failure != null) {
            throw failure;
        }
    }

    private void runCloseCallbacks(Result result) {
        RuntimeException failure = runCloseCallbacksCollect(result);
        if (failure != null) {
            throw failure;
        }
    }

    private RuntimeException runCloseCallbacksCollect(Result result) {
        RuntimeException failure = null;
        if (closeCallbacks != null) {
            for (int i = closeCallbacks.size() - 1; i >= 0; i--) {
                try {
                    closeCallbacks.get(i).onClose(this, result);
                } catch (RuntimeException e) {
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            }
        }
        return failure;
    }

    private void runOuterCallbacks(Result result) {
        RuntimeException failure = null;
        if (outerCloseCallbacks != null) {
            for (int i = outerCloseCallbacks.size() - 1; i >= 0; i--) {
                try {
                    outerCloseCallbacks.get(i).afterOuterClose(result);
                } catch (RuntimeException e) {
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /** Adapts a Fabric transaction context to a Mekanism {@link TransactionContext}. */
    private static final class FabricContextAdapter implements TransactionContext {

        private final net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext delegate;

        private FabricContextAdapter(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext delegate) {
            this.delegate = delegate;
        }

        @Override
        public int depth() {
            return delegate.nestingDepth();
        }

        @Override
        public TransactionContext getOpenContext(int depth) {
            return fromFabric(delegate.getOpenTransaction(depth));
        }

        @Override
        public void addCloseCallback(CloseCallback callback) {
            delegate.addCloseCallback((tx, result) -> callback.onClose(fromFabric(tx), fromFabricResult(result)));
        }

        @Override
        public void addOuterCloseCallback(OuterCloseCallback callback) {
            delegate.addOuterCloseCallback(result -> callback.afterOuterClose(fromFabricResult(result)));
        }
    }

    /** Adapts a Mekanism context to a Fabric context. Nested opens create real Mekanism child transactions. */
    private static class MekToFabricContext implements net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext {

        protected final TransactionContext delegate;

        private MekToFabricContext(TransactionContext delegate) {
            this.delegate = delegate;
        }

        @Override
        public net.fabricmc.fabric.api.transfer.v1.transaction.Transaction openNested() {
            return new FabricHandle(Transaction.open(delegate));
        }

        @Override
        public int nestingDepth() {
            return delegate.depth();
        }

        @Override
        public net.fabricmc.fabric.api.transfer.v1.transaction.Transaction getOpenTransaction(int depth) {
            return new FabricHandle(delegate.getOpenContext(depth));
        }

        @Override
        public void addCloseCallback(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.CloseCallback callback) {
            delegate.addCloseCallback((tx, result) -> callback.onClose(new FabricHandle(tx), toFabricResult(result)));
        }

        @Override
        public void addOuterCloseCallback(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.OuterCloseCallback callback) {
            delegate.addOuterCloseCallback(result -> callback.afterOuterClose(toFabricResult(result)));
        }
    }

    /** Fabric transaction handle delegating commit/abort/close to a Mekanism transaction or context. */
    private static final class FabricHandle extends MekToFabricContext implements net.fabricmc.fabric.api.transfer.v1.transaction.Transaction {

        private FabricHandle(TransactionContext delegate) {
            super(delegate);
        }

        @Override
        public net.fabricmc.fabric.api.transfer.v1.transaction.Transaction openNested() {
            return new FabricHandle(Transaction.open(delegate));
        }

        @Override
        public void abort() {
            mekTransaction().abort();
        }

        @Override
        public void commit() {
            mekTransaction().commit();
        }

        @Override
        public void close() {
            Transaction tx = mekTransaction();
            tx.close();
        }

        private Transaction mekTransaction() {
            if (delegate instanceof Transaction tx) {
                return tx;
            }
            throw new IllegalStateException("Context is not an owned transaction handle");
        }
    }
}
