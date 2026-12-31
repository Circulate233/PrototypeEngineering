package com.circulation.prototype_eng.api.storage;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

/** One scheduler batch. The calling lane remains parked until its exact callback exits. */
public final class RecipeOwnerCalls {
    private static final ThreadLocal<RecipeOwnerCalls> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Thread> CALLER = new ThreadLocal<>();
    private final Thread owner = Thread.currentThread();
    private final ConcurrentLinkedQueue<FutureTask<?>> requests = new ConcurrentLinkedQueue<>();

    public void runLane(Runnable action) {
        if (Thread.currentThread() == owner) {
            action.run();
            return;
        }
        CURRENT.set(this);
        try {
            action.run();
        } finally {
            CURRENT.remove();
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
        call(() -> {
            action.run();
            return null;
        });
    }

    public static <T> T call(Supplier<T> action) {
        var calls = CURRENT.get();
        if (calls == null) return action.get();
        var lane = Thread.currentThread();
        var borrowed = StorageFence.borrowRecipeAccess(action);
        var request = new FutureTask<>(() -> {
            CALLER.set(lane);
            try {
                return borrowed.get();
            } finally {
                CALLER.remove();
            }
        });
        calls.requests.add(request);
        calls.signal();
        boolean interrupted = false;
        try {
            for (;;) {
                try {
                    return request.get();
                } catch (InterruptedException cancelled) {
                    // Cancellation cannot release the process while its owner still has access.
                    interrupted = true;
                } catch (ExecutionException failed) {
                    var cause = failed.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new IllegalStateException(cause);
                }
            }
        } finally {
            if (interrupted) lane.interrupt();
        }
    }

    public void signal() {
        LockSupport.unpark(owner);
    }

    public void service(long nanos) throws InterruptedException {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Only the scheduler owner can serve recipe calls");
        if (Thread.interrupted()) throw new InterruptedException();
        var request = requests.poll();
        if (request == null) LockSupport.parkNanos(this, nanos);
        else request.run();
    }
}
