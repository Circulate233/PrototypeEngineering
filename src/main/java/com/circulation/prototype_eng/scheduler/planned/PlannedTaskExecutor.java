package com.circulation.prototype_eng.scheduler.planned;

import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedCancellationToken;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedCancellationToken.Reason;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedDeadline;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Executors are borrowed. Keep a stopped batch until quiescence before releasing its owners
 * or reservations. Consumers must not mutate the published results.
 */
public final class PlannedTaskExecutor {
    private static final PlannedTaskExecutor DIRECT = new PlannedTaskExecutor();
    @Nullable
    private final ExecutorService workers;
    private final ExecutorService[] sourceLanes;
    private final LongSupplier nanoTime;
    private final DispatchMode mode;
    private final PlannedTaskExecutor original;
    @Nullable
    private final PlannedTaskExecutor synchronousView;
    @Nullable
    private final PlannedTaskExecutor synchronousSourcesView;

    /**
     * Inline coordination uses the same batch protocol without allocating an executor or thread.
     */
    private PlannedTaskExecutor() {
        workers = null;
        sourceLanes = new ExecutorService[0];
        nanoTime = System::nanoTime;
        mode = DispatchMode.SYNCHRONOUS;
        original = this;
        synchronousView = this;
        synchronousSourcesView = this;
    }

    /**
     * The caller retains ownership of the executors and must not mutate the lane array.
     */
    public PlannedTaskExecutor(ExecutorService workers, ExecutorService[] sourceLanes) {
        this(workers, sourceLanes, System::nanoTime);
    }

    PlannedTaskExecutor(@NotNull ExecutorService workers, ExecutorService[] sourceLanes, LongSupplier nanoTime) {
        this.workers = workers;
        this.sourceLanes = sourceLanes;
        if (sourceLanes.length == 0) {
            throw new IllegalArgumentException("Planned source execution needs at least one serial lane");
        }
        this.nanoTime = nanoTime;
        mode = DispatchMode.ASYNC;
        original = this;
        synchronousView = new PlannedTaskExecutor(this, DispatchMode.SYNCHRONOUS);
        synchronousSourcesView = new PlannedTaskExecutor(this, DispatchMode.SYNCHRONOUS_SOURCES);
    }

    private PlannedTaskExecutor(PlannedTaskExecutor original, DispatchMode mode) {
        workers = original.workers;
        sourceLanes = original.sourceLanes;
        nanoTime = original.nanoTime;
        this.mode = mode;
        this.original = original;
        synchronousView = null;
        synchronousSourcesView = null;
    }

    public static PlannedTaskExecutor direct() {
        return DIRECT;
    }

    /**
     * Cached calling-thread view of this runner. It shares the same batch/deadline/cancellation
     * protocol, borrows the same executors, and submits no job to them. Cancellation cannot preempt
     * a synchronous callback; its exact batch remains nonquiescent until that callback returns.
     */
    public PlannedTaskExecutor synchronous() {
        return original.synchronousView;
    }

    /**
     * Keeps independent pure preparation jobs on the original worker pool while running source
     * actions directly on the calling coordinator thread. A coordinator already owns its serial
     * source lane, so nested source dispatch must not wait for that same occupied lane.
     */
    public PlannedTaskExecutor synchronousSources() {
        return original.synchronousSourcesView;
    }

    public <T> Batch<T> runPrepare(List<Job<T>> jobs, PlannedDeadline deadline) {
        return runPrepare(jobs, deadline, _ -> {
        });
    }

    /**
     * Delivers the exact prepare batch before accepting or executing any action, as for source lanes.
     * Retain it even after a direct dispatch fault so actual exit can be joined before owner cleanup.
     * The callback must not await its undispatched batch.
     */
    public <T> Batch<T> runPrepare(List<Job<T>> jobs, PlannedDeadline deadline,
                                   Consumer<Batch<T>> beforeDispatch) {
        return runPrepare(jobs, deadline, beforeDispatch, null);
    }

    public <T> Batch<T> runPrepare(List<Job<T>> jobs, PlannedDeadline deadline,
                                   Consumer<Batch<T>> beforeDispatch, @Nullable RecipeOwnerCalls ownerCalls) {
        var entries = new ObjectArrayList<Entry<T>>(jobs.size());
        for (int i = 0; i < jobs.size(); i++) entries.add(new Entry<>(jobs.get(i)));
        return run(entries, deadline, beforeDispatch, mode == DispatchMode.SYNCHRONOUS, null, ownerCalls);
    }

    /**
     * Commit, query and compensation for the same source must all use the same affinity.
     */
    public <T> Batch<T> runOnSourceLanes(List<SourceJob<T>> jobs, PlannedDeadline deadline) {
        return runOnSourceLanes(jobs, deadline, _ -> {
        });
    }

    /**
     * Publishes the exact batch to its coordinator synchronously, before any action can be accepted
     * or executed. Retain the handle even if this call throws; its results and actual exit proof still
     * describe every submitted or stopped action. The callback must not await its undispatched batch.
     */
    public <T> Batch<T> runOnSourceLanes(List<SourceJob<T>> jobs, PlannedDeadline deadline,
                                         Consumer<Batch<T>> beforeDispatch) {
        return runOnSourceLanes(jobs, deadline, beforeDispatch, null);
    }

    public <T> Batch<T> runOnSourceLanes(List<SourceJob<T>> jobs, PlannedDeadline deadline,
                                        Consumer<Batch<T>> beforeDispatch, @Nullable RecipeOwnerCalls ownerCalls) {
        var entries = new ObjectArrayList<Entry<T>>(jobs.size());
        var lanes = mode == DispatchMode.ASYNC ? new ExecutorService[jobs.size()] : null;
        for (int i = 0; i < jobs.size(); i++) {
            var source = jobs.get(i);
            if (lanes != null) lanes[i] = sourceLanes[laneIndex(source.affinity())];
            entries.add(new Entry<>(source.job()));
        }
        return run(entries, deadline, beforeDispatch, mode != DispatchMode.ASYNC, lanes, ownerCalls);
    }

    @SuppressWarnings("DataFlowIssue")
    private <T> Batch<T> run(ObjectList<Entry<T>> entries, PlannedDeadline deadline,
                             Consumer<Batch<T>> beforeDispatch, boolean synchronous, ExecutorService @Nullable [] lanes, @Nullable RecipeOwnerCalls ownerCalls) {
        var batch = new Batch<>(entries, deadline, nanoTime, synchronous, ownerCalls);
        Reference2ObjectOpenHashMap<PlannedCancellationToken, PlannedCancellationToken.Registration> otherRegistrations = null;
        boolean interrupted = Thread.interrupted();
        try {
            beforeDispatch.accept(batch);
            if (interrupted) {
                batch.stop(Reason.INTERRUPTED);
            }
            int first = 0;
            while (first < entries.size() && entries.get(first).job.cancellation() == null) first++;
            var token = first == entries.size() ? null : entries.get(first).job.cancellation();
            try (var _ = token == null ? null : token.onCancel(batch::stop)) {
                for (int i = first + 1; i < entries.size(); i++) {
                    var other = entries.get(i).job.cancellation();
                    if (other == null || other == token) continue;
                    if (otherRegistrations == null) otherRegistrations = new Reference2ObjectOpenHashMap<>(2);
                    if (!otherRegistrations.containsKey(other)) otherRegistrations.put(other, other.onCancel(batch::stop));
                }
                for (int i = 0; i < entries.size(); i++) {
                    var entry = entries.get(i);
                    if (!batch.accept(entry)) {
                        if (batch.stopReason() != null) break;
                        continue;
                    }
                    try {
                        if (synchronous || entry.job.ownerOnly()) {
                            batch.execute(entry);
                            if (Thread.interrupted()) {
                                interrupted = true;
                                batch.stop(Reason.INTERRUPTED);
                            }
                        } else {
                            var executor = lanes == null ? workers : lanes[i];
                            executor.execute(entry);
                        }
                    } catch (RuntimeException | Error failure) {
                        batch.rejected(entry, failure);
                    }
                }
                try {
                    batch.awaitTerminal();
                } catch (InterruptedException failure) {
                    interrupted = true;
                    batch.stop(Reason.INTERRUPTED);
                }
                batch.freezeResults();
            }
        } catch (RuntimeException | Error failure) {
            batch.abort(failure);
            throw failure;
        } finally {
            if (otherRegistrations != null) {
                for (var registration : otherRegistrations.values()) registration.close();
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
        return batch;
    }

    /**
     * Original PM UTF-16 FNV-1a mapping; stable across batches and backend instances.
     */
    private int laneIndex(String affinity) {
        long hash = 0xcbf29ce484222325L;
        for (int index = 0; index < affinity.length(); index++) {
            hash ^= affinity.charAt(index);
            hash *= 0x100000001b3L;
        }
        return Math.floorMod(hash, sourceLanes.length);
    }

    private enum Stage {NEW, QUEUED, RUNNING, DONE}

    private enum DispatchMode {ASYNC, SYNCHRONOUS, SYNCHRONOUS_SOURCES}

    // The type parameter keeps every outcome tied to its batch's success payload type.
    @SuppressWarnings("unused")
    public sealed interface Result<T> permits Success, Failure, Stopped {
    }

    /**
     * A null per-job deadline preserves the original batch-wide planned execution policy.
     */
    public record Job<T>(@Nullable PlannedCancellationToken cancellation, Supplier<? extends T> action,
                         @Nullable PlannedDeadline deadline, boolean ownerOnly) {
        public Job(@Nullable PlannedCancellationToken cancellation, Supplier<? extends T> action, @Nullable PlannedDeadline deadline) {
            this(cancellation, action, deadline, false);
        }

        public Job(@Nullable PlannedCancellationToken cancellation, Supplier<? extends T> action) {
            this(cancellation, action, null, false);
        }

    }

    public record SourceJob<T>(String affinity, Job<T> job) {
        public SourceJob {
            if (affinity.isBlank()) {
                throw new IllegalArgumentException("Planned source affinity must not be blank");
            }
        }
    }

    public record Success<T>(T value) implements Result<T> {
    }

    public record Failure<T>(Throwable failure) implements Result<T> {

    }

    /**
     * started=true is uncertain: interruption does not prove whether source effects happened.
     */
    public record Stopped<T>(Reason reason, boolean started) implements Result<T> {

    }

    public static final class Batch<T> {
        private final Object lock = new Object();
        private ObjectList<Entry<T>> entries;
        private final CountDownLatch terminal = new CountDownLatch(1);
        private final CountDownLatch exited = new CountDownLatch(1);
        private final PlannedDeadline deadline;
        private final LongSupplier nanoTime;
        private final boolean synchronous;
        private final boolean individualDeadlines;
        private final @Nullable RecipeOwnerCalls ownerCalls;
        private int unfinished;
        private int runningOrEligible;
        @Nullable
        private volatile Reason stopReason;
        @Nullable
        private volatile ObjectList<Result<T>> results;

        private Batch(ObjectList<Entry<T>> entries, PlannedDeadline deadline, LongSupplier nanoTime, boolean synchronous, @Nullable RecipeOwnerCalls ownerCalls) {
            this.ownerCalls = ownerCalls;
            this.deadline = deadline;
            this.nanoTime = nanoTime;
            this.synchronous = synchronous;
            this.entries = entries;
            boolean individual = false;
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).job.deadline() != null) {
                    individual = true;
                    break;
                }
            }
            individualDeadlines = individual;
            unfinished = entries.size();
            runningOrEligible = entries.size();
            if (entries.isEmpty()) {
                terminal.countDown();
                exited.countDown();
            }
        }

        private static void suppress(Throwable primary, Throwable secondary) {
            if (primary != secondary) {
                primary.addSuppressed(secondary);
            }
        }

        /**
         * Immutable ordered terminal snapshots. Late task returns never overwrite these outcomes.
         */
        public ObjectList<Result<T>> results() {
            return results;
        }

        @Nullable
        public Reason stopReason() {
            return stopReason;
        }

        /**
         * Proves no accepted user action can still execute; queued stopped wrappers are inert.
         */
        public boolean quiescent() {
            return exited.getCount() == 0;
        }

        /**
         * Never returns early on interruption; restores the flag and reports it only after actual exit.
         */
        public void awaitQuiescence() {
            InterruptedException interrupted = null;
            boolean done = false;
            while (!done) {
                try {
                    if (ownerCalls == null) exited.await();
                    else {
                        while (!quiescent()) ownerCalls.service(Long.MAX_VALUE);
                        if (Thread.interrupted()) throw new InterruptedException();
                    }
                    done = true;
                } catch (InterruptedException failure) {
                    if (interrupted == null) {
                        interrupted = failure;
                    } else {
                        interrupted.addSuppressed(failure);
                    }
                }
            }
            if (interrupted != null) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while awaiting planned action exit", interrupted);
            }
        }

        private boolean accept(Entry<T> entry) {
            synchronized (lock) {
                if (stopReason == null && deadline.expired(nanoTime.getAsLong())) {
                    stopLocked(Reason.WORKER_TIMEOUT);
                }
                if (stopReason != null) {
                    return false;
                }
                if (entry.job.deadline() != null && entry.job.deadline().expired(nanoTime.getAsLong())) {
                    stopEntryLocked(entry, Reason.WORKER_TIMEOUT);
                    return false;
                }
                entry.stage = Stage.QUEUED;
                if (!synchronous) entry.batch = this;
                return true;
            }
        }

        private void execute(Entry<T> entry) {
            synchronized (lock) {
                if (entry.stage != Stage.QUEUED) {
                    return;
                }
                try {
                    if (deadline.expired(nanoTime.getAsLong())) {
                        stopLocked(Reason.WORKER_TIMEOUT);
                        return;
                    }
                    if (entry.job.deadline() != null && entry.job.deadline().expired(nanoTime.getAsLong())) {
                        stopEntryLocked(entry, Reason.WORKER_TIMEOUT);
                        return;
                    }
                } catch (Throwable failure) {
                    try {
                        if (entry.result == null) {
                            publish(entry, new Failure<>(failure));
                        }
                    } finally {
                        finish(entry);
                    }
                    return;
                }
                entry.stage = Stage.RUNNING;
                entry.thread = Thread.currentThread();
            }
            Result<T> result;
            try {
                result = new Success<>(entry.job.ownerOnly() ? RecipeOwnerCalls.call(entry.job.action()) : entry.job.action().get());
            } catch (Throwable failure) {
                result = new Failure<>(failure);
            }
            synchronized (lock) {
                try {
                    if (entry.result == null && deadline.expired(nanoTime.getAsLong())) {
                        stopLocked(Reason.WORKER_TIMEOUT);
                    }
                    if (entry.result == null && entry.job.deadline() != null && entry.job.deadline().expired(nanoTime.getAsLong())) {
                        stopEntryLocked(entry, Reason.WORKER_TIMEOUT);
                    }
                    if (entry.result == null) {
                        publish(entry, result);
                    }
                } catch (Throwable failure) {
                    if (entry.result == null) {
                        if (result instanceof Failure<T>(var businessFailure)) {
                            suppress(businessFailure, failure);
                            publish(entry, result);
                        } else {
                            publish(entry, new Failure<>(failure));
                        }
                    }
                } finally {
                    entry.thread = null;
                    finish(entry);
                }
            }
        }

        private void rejected(Entry<T> entry, Throwable failure) {
            synchronized (lock) {
                // Executor rejection means the action was not accepted; cancellation may already have won.
                if (entry.result == null) {
                    publish(entry, new Failure<>(failure));
                }
                if (entry.stage != Stage.RUNNING) finish(entry);
            }
        }

        private void awaitTerminal() throws InterruptedException {
            if (individualDeadlines || ownerCalls != null) {
                awaitIndividualDeadlines();
                return;
            }
            long remaining = deadline.remainingNanos(nanoTime.getAsLong());
            if (terminal.getCount() != 0 && (remaining == 0 || !terminal.await(remaining, TimeUnit.NANOSECONDS))) {
                stop(Reason.WORKER_TIMEOUT);
            }
        }

        /**
         * The waiting owner services each deadline; no new timer pool or backend is needed.
         */
        private void awaitIndividualDeadlines() throws InterruptedException {
            while (terminal.getCount() != 0) {
                long remaining;
                synchronized (lock) {
                    long now = nanoTime.getAsLong();
                    remaining = deadline.remainingNanos(now);
                    if (remaining == 0) {
                        stopLocked(Reason.WORKER_TIMEOUT);
                        return;
                    }
                    for (int index7 = 0; individualDeadlines && index7 < entries.size(); index7++) {
                        var entry = entries.get(index7);
                        if (entry.result != null || entry.job.deadline() == null) continue;
                        long local = entry.job.deadline().remainingNanos(now);
                        if (local == 0) stopEntryLocked(entry, Reason.WORKER_TIMEOUT);
                        else remaining = Math.min(remaining, local);
                    }
                    if (unfinished == 0) return;
                }
                if (ownerCalls != null) ownerCalls.service(remaining);
                else if (terminal.await(remaining, TimeUnit.NANOSECONDS)) return;
            }
        }

        private void stop(Reason reason) {
            synchronized (lock) {
                stopLocked(reason);
            }
        }

        private void stopLocked(Reason reason) {
            if (stopReason != null || unfinished == 0) {
                return;
            }
            stopReason = reason;
            Throwable failure = null;
            for (int index8 = 0; index8 < entries.size(); index8++) {
                var entry = entries.get(index8);
                try {
                    stopEntryLocked(entry, reason);
                } catch (RuntimeException | Error interrupt) {
                    if (failure == null) {
                        failure = interrupt;
                    } else {
                        suppress(failure, interrupt);
                    }
                }
            }
            if (failure instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (failure instanceof Error error) {
                throw error;
            }
        }

        @SuppressWarnings("DataFlowIssue")
        private void stopEntryLocked(Entry<T> entry, Reason reason) {
            if (entry.result != null) return;
            boolean running = entry.stage == Stage.RUNNING;
            publish(entry, new Stopped<>(reason, running));
            if (running && !synchronous && !entry.job.ownerOnly()) {
                // Pin the exact running entry under the lock until interrupt has been delivered.
                entry.thread.interrupt();
            } else if (!running) finish(entry);
        }

        private void abort(Throwable primary) {
            try {
                stop(Reason.WORKER_FAILURE);
            } catch (RuntimeException | Error cleanup) {
                suppress(primary, cleanup);
            }
            try {
                freezeResults();
            } catch (RuntimeException | Error cleanup) {
                suppress(primary, cleanup);
            }
        }

        private void publish(Entry<T> entry, Result<T> result) {
            entry.result = result;
            if (--unfinished == 0) {
                terminal.countDown();
                if (ownerCalls != null) ownerCalls.signal();
            }
        }

        private void finish(Entry<T> entry) {
            if (entry.stage == Stage.DONE) {
                return;
            }
            entry.stage = Stage.DONE;
            entry.batch = null;
            if (--runningOrEligible == 0) {
                exited.countDown();
                if (ownerCalls != null) ownerCalls.signal();
            }
        }

        private void freezeResults() {
            synchronized (lock) {
                var copy = new ObjectArrayList<Result<T>>(entries.size());
                for (int i = 0; i < entries.size(); i++) {
                    var entry = entries.get(i);
                    copy.add(entry.result);
                    // A cancelled queue item can outlive its entire execution owner.
                    if (entry.stage == Stage.DONE) entry.job = null;
                }
                entries = ObjectLists.emptyList();
                results = copy;
            }
        }
    }

    private static final class Entry<T> implements Runnable {
        private Job<T> job;
        private volatile @Nullable Batch<T> batch;
        private Stage stage = Stage.NEW;
        @Nullable
        private Thread thread;
        @Nullable
        private Result<T> result;

        private Entry(Job<T> job) {
            this.job = job;
        }

        @Override
        public void run() {
            var owner = batch;
            if (owner != null) owner.execute(this);
        }
    }
}
