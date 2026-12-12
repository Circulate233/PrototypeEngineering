package com.circulation.prototype_eng.api.structure;

import com.circulation.prototype_eng.api.recipe.requirement.BudgetResult;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Detached structure facts for worker matching. Unavailable optional branches and failures remain
 * distinguishable from ordinary predicate mismatches. Runtime read/copy failures are recorded and
 * thrown if that fact is used; they never become AIR/null/false. JVM Errors abort capture immediately.
 * This snapshot grants no world permission and does not prove freshness at a later publication.
 */
public final class StructureSnapshot {
    private static final Fact<Boolean> LOADED = new Fact<>(true, null);
    private static final Fact<Boolean> UNLOADED = new Fact<>(false, null);
    private final Object2ObjectOpenHashMap<StructureBounds, Fact<Boolean>> areas;
    private final Object2ObjectOpenHashMap<BlockPos, Fact<Boolean>> pointAreas;
    private final Object2ObjectOpenHashMap<StructureReadPlan.Read<?>, Fact<?>> reads;
    private final List<Failure> failures;
    @Nullable
    private final StructureReadPlan.Builder trace;
    private long unavailableVisits;

    private StructureSnapshot(Object2ObjectOpenHashMap<StructureBounds, Fact<Boolean>> areas,
                              Object2ObjectOpenHashMap<BlockPos, Fact<Boolean>> pointAreas,
                              Object2ObjectOpenHashMap<StructureReadPlan.Read<?>, Fact<?>> reads, List<Failure> failures) {
        this.areas = areas;
        this.pointAreas = pointAreas;
        this.reads = reads;
        this.failures = failures;
        trace = null;
    }

    private StructureSnapshot(StructureReadPlan plan, StructureReadSource source) {
        areas = new Object2ObjectOpenHashMap<>(plan.areas().size() - plan.pointCount());
        pointAreas = new Object2ObjectOpenHashMap<>(plan.pointCount());
        reads = new Object2ObjectOpenHashMap<>(plan.reads().size());
        trace = null;
        var problems = new ObjectArrayList<Failure>();
        var elements5 = plan.areas();
        for (int index5 = 0; index5 < elements5.size(); index5++) {
            var area = elements5.get(index5);
            source.requireServerThread();
            try {
                putArea(area, source.isAreaLoaded(area) ? LOADED : UNLOADED);
            } catch (RuntimeException failure) {
                putArea(area, new Fact<>(null, failure));
                problems.add(new Failure(area, null, failure));
            }
        }
        var elements4 = plan.reads();
        for (int index4 = 0; index4 < elements4.size(); index4++) {
            var read = elements4.get(index4);
            if (pointAreas.get(read.position()) != LOADED) {
                continue;
            }
            source.requireServerThread();
            capture(read, source, problems);
        }
        failures = problems;
    }

    private StructureSnapshot(StructureSnapshot captured, StructureReadPlan.@NotNull Builder trace) {
        areas = captured.areas;
        pointAreas = captured.pointAreas;
        reads = captured.reads;
        failures = captured.failures;
        this.trace = trace;
    }

    /**
     * Only detached facts survive a slice; every borrowed read port is closed after actual exit.
     */
    public static StructureOperation<@Nullable StructureSnapshot> beginCapture(StructureReadPlan plan, StructureReadSource source,
                                                                               @Nullable JoinedWorker worker) {
        var capture = new Capture(plan, source, worker != null);
        return new StructureOperation<>() {
            @Override
            public boolean advance(RecipeWorkBudget work) {
                if (complete()) return true;
                while (!capture.complete()) {
                    var action = capture.prepareWorker(work);
                    if (action == null) {
                        if (!capture.complete()) return false;
                        break;
                    }
                    Throwable primary = null;
                    boolean accepted = false;
                    try {
                        if (worker == null) {
                            action.run();
                            accepted = true;
                        } else accepted = worker.run(action);
                    } catch (RuntimeException | Error failure) {
                        primary = failure;
                        throw failure;
                    } finally {
                        capture.finishWorker(accepted, primary);
                    }
                }
                finish(capture.result());
                return true;
            }
        };
    }

    /**
     * Owner preparation and cleanup bracket exactly one externally joined read batch.
     */
    public static Capture beginParallelCapture(StructureReadPlan plan, StructureReadSource source) {
        return new Capture(plan, source, true);
    }

    private static void closeReads(ObjectArrayList<PendingRead<?>> batch, RecipeWorkBudget work, @Nullable Throwable primary) {
        Throwable failure = primary;
        for (int index2 = 0; index2 < batch.size(); index2++) {
            var read = batch.get(index2);
            if (work instanceof StructureCheckPolicy.Work actual) actual.recordCleanup();
            try {
                read.close();
            } catch (RuntimeException | Error cleanup) {
                if (failure == null) failure = cleanup;
                else if (failure != cleanup) failure.addSuppressed(cleanup);
            }
        }
        if (primary == null) {
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
        }
    }

    /**
     * All source access completes synchronously before the detached snapshot is returned.
     */
    public static StructureSnapshot capture(StructureReadPlan plan, StructureReadSource source) {
        source.requireServerThread();
        return new StructureSnapshot(plan, source);
    }

    /**
     * Full synchronous facade runs the same counted capture cursor.
     */
    @Nullable
    public static StructureSnapshot capture(StructureReadPlan plan, StructureReadSource source, RecipeWorkBudget work) {
        var operation = beginCapture(plan, source, null);
        return operation.advance(work) ? operation.result() : null;
    }

    StructureSnapshot tracking(StructureReadPlan.Builder trace) {
        return new StructureSnapshot(this, trace);
    }

    public boolean isAreaLoaded(StructureBounds bounds) {
        var fact = area(bounds);
        return areaLoaded(bounds, fact);
    }

    /**
     * Queries a declared single-block area by its position.
     */
    public boolean isPointLoaded(BlockPos position) {
        var fact = pointAreas.get(position);
        if (fact == null)
            throw new IllegalArgumentException("Undeclared structure area: " + StructureBounds.at(position));
        if (trace != null) trace.point(position);
        if (fact.failure() != null)
            throw new IllegalStateException("Area capture failed: " + StructureBounds.at(position), fact.failure());
        if (!fact.value()) unavailableVisits = Math.incrementExact(unavailableVisits);
        return fact.value();
    }

    private boolean areaLoaded(StructureBounds bounds, @Nullable Fact<Boolean> fact) {
        if (fact == null) {
            throw new IllegalArgumentException("Undeclared structure area: " + bounds);
        }
        if (trace != null) {
            trace.area(bounds);
        }
        if (fact.failure() != null) {
            throw new IllegalStateException("Area capture failed: " + bounds, fact.failure());
        }
        if (!fact.value()) unavailableVisits = Math.incrementExact(unavailableVisits);
        return fact.value();
    }

    private void putArea(StructureBounds bounds, Fact<Boolean> fact) {
        if (bounds.min().equals(bounds.max())) pointAreas.put(bounds.min(), fact);
        else areas.put(bounds, fact);
    }

    @Nullable
    private Fact<Boolean> area(StructureBounds bounds) {
        return bounds.min().equals(bounds.max()) ? pointAreas.get(bounds.min()) : areas.get(bounds);
    }

    /**
     * Observations by this one matcher, used only for conservative external callback outcomes.
     */
    long unavailableVisits() {
        return unavailableVisits;
    }

    /**
     * Null is an explicitly captured absent value, never an undeclared or unloaded read.
     * Returned facts are borrowed read-only from this snapshot; predicates must not mutate them.
     */
    @SuppressWarnings("unchecked") // Read identity binds query<T> to the Fact<T> written by capture.
    public <T> T read(StructureQuery<T> query, BlockPos position) {
        var request = new StructureReadPlan.Read<>(position, query);
        var fact = (Fact<T>) reads.get(request);
        if (fact == null) {
            if (!isPointLoaded(request.position())) {
                throw new IllegalStateException("Cannot read an unavailable structure position: " + position);
            }
            throw new IllegalArgumentException("Undeclared structure read: " + query.id() + " at " + position);
        }
        if (trace != null) {
            trace.read(request);
        }
        if (fact.failure() != null) {
            throw new IllegalStateException("Structure capture failed: " + query.id() + " at " + position, fact.failure());
        }
        return fact.value();
    }

    /**
     * Includes failures in unvisited potential branches; callers must not silently discard diagnostics.
     */
    public List<Failure> failures() {
        return failures;
    }

    /**
     * Failed rechecks request a fresh match: the changed branch may no longer visit that failure.
     */
    boolean equivalent(StructureSnapshot other, StructureReadPlan used) {
        return equivalent(other, used, new RecipeWorkBudget(Long.MAX_VALUE)) == BudgetResult.ACCEPTED;
    }

    /**
     * This complete proof occupies one owner window; an incomplete prefix grants no authority.
     */
    BudgetResult equivalent(StructureSnapshot other, StructureReadPlan used, RecipeWorkBudget work) {
        var elements6 = used.areas();
        for (int index6 = 0; index6 < elements6.size(); index6++) {
            var bounds = elements6.get(index6);
            if (!work.take()) return BudgetResult.YIELDED;
            var first = area(bounds);
            var second = other.area(bounds);
            if (first == null || second == null || first.failure() != null || second.failure() != null
                || !Objects.equals(first.value(), second.value())) {
                return BudgetResult.REJECTED;
            }
        }
        var elements = used.reads();
        for (int index3 = 0; index3 < elements.size(); index3++) {
            var read = elements.get(index3);
            if (!work.take()) return BudgetResult.YIELDED;
            if (!equivalentRead(other, read)) {
                return BudgetResult.REJECTED;
            }
        }
        return BudgetResult.ACCEPTED;
    }

    @SuppressWarnings("unchecked") // Query identity binds both stored values to T.
    private <T> boolean equivalentRead(StructureSnapshot other, StructureReadPlan.Read<T> read) {
        var first = (Fact<T>) reads.get(read);
        var second = (Fact<T>) other.reads.get(read);
        return first != null && second != null && first.failure() == null && second.failure() == null
            && read.query().equivalent(first.value(), second.value());
    }

    private <T> void capture(StructureReadPlan.Read<T> read, StructureReadSource source, ObjectArrayList<Failure> problems) {
        try {
            reads.put(read, new Fact<>(read.query().copy(source.read(read.query(), read.position())), null));
        } catch (RuntimeException failure) {
            reads.put(read, new Fact<>(null, failure));
            problems.add(new Failure(StructureBounds.at(read.position()), read.query(), failure));
        }
    }

    /**
     * The runner physically joins its action before returning; false means dispatch was stopped.
     */
    @FunctionalInterface
    public interface JoinedWorker {
        boolean run(Runnable action);
    }

    public static final class Capture {
        private final StructureReadPlan plan;
        private final StructureReadSource source;
        private final boolean workerReads;
        private final Object2ObjectOpenHashMap<StructureBounds, Fact<Boolean>> areas;
        private final Object2ObjectOpenHashMap<BlockPos, Fact<Boolean>> pointAreas;
        private final Object2ObjectOpenHashMap<StructureReadPlan.Read<?>, Fact<?>> reads;
        private final ObjectArrayList<Failure> failures = new ObjectArrayList<>();
        private final ObjectArrayList<PendingRead<?>> pending = new ObjectArrayList<>();
        private int areaIndex, readIndex, completedReads;
        private boolean complete;
        @Nullable
        private StructureSnapshot result;
        @Nullable
        private StructureOperation<Boolean> areaRead;
        @Nullable
        private RecipeWorkBudget borrowedWork;

        private Capture(StructureReadPlan plan, StructureReadSource source, boolean workerReads) {
            this.plan = plan;
            this.source = source;
            areas = new Object2ObjectOpenHashMap<>(plan.areas().size() - plan.pointCount());
            pointAreas = new Object2ObjectOpenHashMap<>(plan.pointCount());
            reads = new Object2ObjectOpenHashMap<>(plan.reads().size());
            source.requireServerThread();
            this.workerReads = workerReads;
        }

        public boolean complete() {
            source.requireServerThread();
            return complete;
        }

        @Nullable
        public StructureSnapshot result() {
            source.requireServerThread();
            return result;
        }

        /**
         * A non-null action must be physically joined, then finished, before any further advance.
         */
        @Nullable
        public Runnable prepareWorker(RecipeWorkBudget work) {
            source.requireServerThread();
            if (borrowedWork != null)
                throw new IllegalStateException("Previous structure reads have not been joined and closed");
            if (complete) return null;
            while (areaIndex < plan.areas().size()) {
                var bounds = plan.areas().get(areaIndex);
                try {
                    if (areaRead == null) {
                        if (!work.take()) return null;
                        areaRead = workerReads ? source.beginWorkerAreaRead(bounds) : source.beginAreaRead(bounds);
                    }
                    if (!areaRead.advance(work)) return null;
                    putArea(bounds, areaRead.result() ? LOADED : UNLOADED);
                } catch (RuntimeException failure) {
                    putArea(bounds, new Fact<>(null, failure));
                    failures.add(new Failure(bounds, null, failure));
                }
                areaRead = null;
                areaIndex++;
            }
            Throwable primary = null;
            try {
                while (readIndex < plan.reads().size() && pending.size() < 256) {
                    var read = plan.reads().get(readIndex);
                    var position = read.position();
                    if (pointAreas.get(position) != LOADED) {
                        if (!work.take()) break;
                        readIndex++;
                        continue;
                    }
                    var accounting = work instanceof StructureCheckPolicy.Work actual ? actual : null;
                    if (accounting == null ? !work.take(3) : !accounting.reserveAtomic(3)) break;
                    readIndex++;
                    var bounds = StructureBounds.at(position);
                    try {
                        if (accounting != null) accounting.completeReserved();
                        if (!source.isAreaLoaded(bounds)) {
                            pointAreas.put(position, UNLOADED);
                            continue;
                        }
                    } catch (RuntimeException failure) {
                        pointAreas.put(position, new Fact<>(null, failure));
                        failures.add(new Failure(bounds, null, failure));
                        continue;
                    }
                    prepare(read, accounting);
                }
                if (!pending.isEmpty()) {
                    borrowedWork = work;
                    completedReads = 0;
                    return () -> readPending(work);
                }
                if (readIndex == plan.reads().size() && work.take()) {
                    result = new StructureSnapshot(areas, pointAreas, reads, failures);
                    complete = true;
                }
                return null;
            } catch (RuntimeException | Error failure) {
                primary = failure;
                throw failure;
            } finally {
                // Failed owner preparation may already have opened ports. No worker was dispatched.
                if (primary != null) {
                    try {
                        closeReads(pending, work, primary);
                    } finally {
                        pending.clear();
                        borrowedWork = null;
                    }
                }
            }
        }

        private void readPending(RecipeWorkBudget work) {
            for (int index1 = 0; index1 < pending.size(); index1++) {
                var read = pending.get(index1);
                if (!work.take(0)) return;
                read.capture(reads, failures, work);
                completedReads++;
            }
        }

        /**
         * Must be called after all accepted actions physically exit, including failed dispatch.
         */
        public void finishWorker(boolean accepted, @Nullable Throwable primary) {
            source.requireServerThread();
            var work = borrowedWork;
            try {
                if (!accepted) {
                    complete = true;
                    result = null;
                } else if (completedReads < pending.size()) {
                    readIndex = pending.get(completedReads).index();
                    if (completedReads == 0 && work instanceof StructureCheckPolicy.Work actual)
                        actual.atomicTimeInsufficient();
                }
                closeReads(pending, work, primary);
            } finally {
                pending.clear();
                borrowedWork = null;
            }
        }

        private <T> void prepare(StructureReadPlan.Read<T> read, @Nullable StructureCheckPolicy.Work accounting) {
            try {
                if (accounting != null) accounting.completeReserved();
                if (!workerReads) {
                    var value = source.read(read.query(), read.position());
                    if (accounting != null) accounting.completeReserved();
                    reads.put(read, new Fact<>(read.query().copy(value), null));
                    return;
                }
                var window = source.beginWorkerRead(read.query(), read.position());
                if (window == null) pointAreas.put(read.position(), UNLOADED);
                else pending.add(new PendingRead<>(readIndex - 1, read, window));
            } catch (RuntimeException failure) {
                reads.put(read, new Fact<>(null, failure));
                failures.add(new Failure(StructureBounds.at(read.position()), read.query(), failure));
            }
        }

        private void putArea(StructureBounds bounds, Fact<Boolean> fact) {
            if (bounds.min().equals(bounds.max())) pointAreas.put(bounds.min(), fact);
            else areas.put(bounds, fact);
        }
    }

    private record PendingRead<T>(int index, StructureReadPlan.Read<T> read, StructureReadWindow<T> window) {
        private void capture(Object2ObjectOpenHashMap<StructureReadPlan.Read<?>, Fact<?>> reads, ObjectArrayList<Failure> failures, RecipeWorkBudget work) {
            if (work instanceof StructureCheckPolicy.Work actual) actual.completeReserved();
            try {
                reads.put(read, new Fact<>(window.capture(read.query()), null));
            } catch (RuntimeException failure) {
                reads.put(read, new Fact<>(null, failure));
                failures.add(new Failure(StructureBounds.at(read.position()), read.query(), failure));
            }
        }

        private void close() {
            window.close();
        }
    }

    public record Failure(StructureBounds area, @Nullable StructureQuery<?> query, RuntimeException cause) {
    }

    private record Fact<T>(T value, @Nullable RuntimeException failure) {
    }
}
