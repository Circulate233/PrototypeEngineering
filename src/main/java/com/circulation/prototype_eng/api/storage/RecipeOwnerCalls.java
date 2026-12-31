package com.circulation.prototype_eng.api.storage;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

/** One scheduler batch. The calling lane remains parked until its exact callback exits. */
public final class RecipeOwnerCalls {
    private static final ThreadLocal<RecipeOwnerCalls> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Thread> CALLER = new ThreadLocal<>();
    private static final ThreadLocal<Request> REQUEST = ThreadLocal.withInitial(Request::new);
    private static final VarHandle PENDING;

    static {
        try {
            PENDING = MethodHandles.lookup().findVarHandle(RecipeOwnerCalls.class, "pending", Request.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final Thread owner = Thread.currentThread();
    private volatile Request pending;

    public void runLane(Runnable action) {
        if (Thread.currentThread() == owner) {
            action.run();
            return;
        }
        var previous = CURRENT.get();
        CURRENT.set(this);
        try {
            action.run();
        } finally {
            CURRENT.set(previous);
        }
    }

    public static boolean onWorker() {
        return CURRENT.get() != null;
    }

    public static boolean onWorkerFor(Thread owner) {
        var calls = CURRENT.get();
        return calls != null && calls.owner == owner;
    }

    public static boolean represents(Thread lane) {
        return Thread.currentThread() == lane || CALLER.get() == lane;
    }

    public static void run(Runnable action) {
        var calls = CURRENT.get();
        if (calls == null) action.run();
        else REQUEST.get().submit(calls, action, null);
    }

    @SuppressWarnings("unchecked")
    public static <T> T call(Supplier<T> action) {
        var calls = CURRENT.get();
        return calls == null ? action.get() : (T) REQUEST.get().submit(calls, null, action);
    }

    public void signal() {
        LockSupport.unpark(owner);
    }

    public void service(long nanos) throws InterruptedException {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Only the scheduler owner can serve recipe calls");
        if (Thread.interrupted()) throw new InterruptedException();
        if (pending == null) {
            LockSupport.parkNanos(this, nanos);
            return;
        }
        var batch = (Request) PENDING.getAndSet(this, null);
        // Reverse the detached batch to preserve submission order. A resumed lane may immediately reuse its node.
        Request next = null;
        while (batch != null) {
            var previous = batch.next;
            batch.next = next;
            next = batch;
            batch = previous;
        }
        var previousCaller = CALLER.get();
        while (next != null) {
            var request = next;
            next = request.next;
            request.next = null;
            CALLER.set(request.lane);
            try {
                request.result = StorageFence.withRecipeAccess(request.access, request);
            } catch (Throwable failure) {
                request.failure = failure;
            } finally {
                CALLER.set(previousCaller);
                request.done = true;
                LockSupport.unpark(request.lane);
            }
        }
    }

    private static final class Request implements Supplier<Object> {
        private final Thread lane = Thread.currentThread();
        private Request next;
        private StorageFence.Access access;
        private Runnable action;
        private Supplier<?> supplier;
        private Object result;
        private Throwable failure;
        private volatile boolean done;

        private Object submit(RecipeOwnerCalls calls, Runnable runnable, Supplier<?> computation) {
            access = StorageFence.captureRecipeAccess();
            action = runnable;
            supplier = computation;
            done = false;
            Request head;
            do {
                head = calls.pending;
                next = head;
            } while (!PENDING.compareAndSet(calls, head, this));
            if (head == null) calls.signal();
            boolean interrupted = false;
            while (!done) {
                if (Thread.interrupted()) interrupted = true;
                LockSupport.park(calls);
            }
            if (interrupted) lane.interrupt();
            var answer = result;
            var cause = failure;
            access = null;
            action = null;
            supplier = null;
            result = null;
            failure = null;
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            if (cause != null) throw new IllegalStateException(cause);
            return answer;
        }

        @Override
        public Object get() {
            if (supplier != null) return supplier.get();
            action.run();
            return null;
        }
    }
}
