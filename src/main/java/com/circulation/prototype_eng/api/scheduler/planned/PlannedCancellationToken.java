package com.circulation.prototype_eng.api.scheduler.planned;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Cooperative cancellation with one retained reason and independently removable registrations.
 */
public final class PlannedCancellationToken {
    private final Object cancellationLock = new Object();
    private @Nullable Registration first;
    private @Nullable Registration last;
    @Nullable
    private volatile Reason cancellationReason;

    /**
     * Claims all current registrations once; every callback runs outside the registration lock.
     */
    public boolean cancel(Reason reason) {
        Registration callbacks;
        synchronized (cancellationLock) {
            if (cancellationReason != null) {
                return false;
            }
            cancellationReason = reason;
            callbacks = first;
            first = last = null;
        }
        Throwable firstFailure = null;
        while (callbacks != null) {
            var registration = callbacks;
            callbacks = registration.next;
            registration.previous = registration.next = null;
            try {
                registration.handler.accept(reason);
            } catch (Throwable failure) {
                if (firstFailure == null) {
                    firstFailure = failure;
                } else if (firstFailure != failure) {
                    firstFailure.addSuppressed(failure);
                }
            }
        }
        if (firstFailure instanceof RuntimeException failure) {
            throw failure;
        }
        if (firstFailure instanceof Error failure) {
            throw failure;
        }
        if (firstFailure != null) {
            throw new IllegalStateException("Planned cancellation callback failed", firstFailure);
        }
        return true;
    }

    public boolean cancelled() {
        return cancellationReason != null;
    }

    public @Nullable Reason reason() {
        return cancellationReason;
    }

    /**
     * Registers without a check/register race; an already cancelled token invokes it synchronously.
     */
    public Registration onCancel(Consumer<Reason> handler) {
        var registration = new Registration(this, handler);
        Reason currentReason;
        synchronized (cancellationLock) {
            currentReason = cancellationReason;
            if (currentReason == null) {
                registration.previous = last;
                if (last == null) first = registration;
                else last.next = registration;
                last = registration;
            }
        }
        if (currentReason != null) {
            handler.accept(currentReason);
        }
        return registration;
    }

    public enum Reason {
        EXPLICIT_CANCEL,
        MACHINE_UNLOAD,
        WORLD_UNLOAD,
        SERVER_STOP,
        SCHEDULER_RECONFIGURED,
        OWNER_CHANGED,
        EPOCH_CHANGED,
        RESERVATION_CONFLICT,
        RESERVATION_EXPIRED,
        WORKER_FAILURE,
        WORKER_TIMEOUT,
        DISCOVERY_FAILURE,
        DECISION_ROLLBACK,
        RESOLVE_FAILURE,
        COMMIT_FAILURE,
        INTERRUPTED
    }

    public static final class Registration implements AutoCloseable {
        private final PlannedCancellationToken token;
        private final Consumer<Reason> handler;
        private @Nullable Registration previous;
        private @Nullable Registration next;

        private Registration(PlannedCancellationToken token, Consumer<Reason> handler) {
            this.token = token;
            this.handler = handler;
        }

        /**
         * Removes this registration if cancellation has not already claimed its callback.
         */
        @Override
        public void close() {
            synchronized (token.cancellationLock) {
                // Cancellation owns the detached list, including callbacks not yet invoked.
                if (token.cancellationReason != null) return;
                if (previous != null) previous.next = next;
                else if (token.first == this) token.first = next;
                else return;
                if (next == null) token.last = previous;
                else next.previous = previous;
                previous = next = null;
            }
        }
    }
}
