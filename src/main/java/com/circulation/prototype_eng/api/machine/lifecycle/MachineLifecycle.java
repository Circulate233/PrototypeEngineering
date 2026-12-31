package com.circulation.prototype_eng.api.machine.lifecycle;

import com.circulation.prototype_eng.api.component.ComponentMap;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.event.MachineStructureUpdateEvent;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentSnapshot;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanner;
import com.circulation.prototype_eng.api.recipe.scanning.ScanLimits;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.RecipeScanSource;
import com.circulation.prototype_eng.api.structure.StructureAssembly;
import com.circulation.prototype_eng.api.structure.StructureCheckPolicy;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import com.circulation.prototype_eng.api.structure.StructureMatch;
import com.circulation.prototype_eng.localization.RecipeText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Restore component NBT before load(RESTORED) and schedule only after load succeeds.
 * The scheduler must join its workers before changing structure, unloading or saving.
 */
public final class MachineLifecycle {
    private static final int IDLE = 0;
    private static final int RUNNING = 1;
    private static final int TRANSITION = 2;
    private static final int ASSEMBLING = 3;
    private static final int PERSISTING = 4;
    private static final VarHandle GATE;

    static {
        try {
            GATE = MethodHandles.lookup().findVarHandle(MachineLifecycle.class, "gate", int.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final MachineInstance machine;
    private final MachineLifecycleHost host;
    private final MachineIdentity identity;
    private final MachineLifecycleRegistry registry;
    @SuppressWarnings("FieldMayBeFinal") // Mutated by the shared VarHandle at ownership boundaries.
    private volatile int gate = IDLE;
    private volatile State state = State.CREATED;
    private volatile boolean formed;
    private volatile boolean structureReady = true;
    private long formationGeneration;
    private volatile boolean broken;
    private volatile boolean faulted;
    private volatile boolean retired;
    @Nullable
    private volatile StructureMatch structureMatch;
    private final ObjectArrayList<RecipeScanSource> scanSources = new ObjectArrayList<>();
    private volatile @Nullable BlockPos structureMismatchPosition;
    @Nullable
    private Captured lastCaptured;
    private List<ComponentMap.SavedBinding<MachineInstance, ?>> capturedBindings;
    private List<MachineLifecycleListener> capturedGlobals;
    private Captured participantCapture;
    private MachineLifecycleContext lifecycleContext;
    @Nullable
    private ScheduledExecution scheduledExecution;
    private boolean assemblyStarted;

    @SuppressWarnings("unused") // Public controller entry using the shared lifecycle registry.
    public MachineLifecycle(MachineInstance machine, MachineLifecycleHost host) {
        this(machine, host, MachineLifecycleRegistry.GLOBAL);
    }

    public MachineLifecycle(MachineInstance machine, MachineLifecycleHost host, MachineLifecycleRegistry registry) {
        this.machine = machine;
        this.host = host;
        this.registry = registry;
        host.requireServerThread();
        identity = host.identity();
        var type = machine.type();
        if (type != null && !type.id().equals(identity.machineType())) {
            throw new IllegalArgumentException("Machine declaration does not match its attached host identity");
        }
        machine.attachLifecycle(this);
    }

    private static void requireQuiescent(Captured captured) {
        var elements5 = captured.workSlots();
        for (int index5 = 0; index5 < elements5.size(); index5++) {
            var slots = elements5.get(index5);
            slots.requireQuiescent();
        }
    }

    private static void publish(MachineLifecycleEvent event, List<MachineLifecycleListener> listeners) {
        for (int index1 = 0; index1 < listeners.size(); index1++) {
            var listener = listeners.get(index1);
            invoke(event, listener);
        }
    }

    @Nullable
    private static Throwable publishAll(MachineLifecycleEvent event, List<MachineLifecycleListener> listeners, @Nullable Throwable failure) {
        for (int index11 = 0; index11 < listeners.size(); index11++) {
            var listener = listeners.get(index11);
            try {
                invoke(event, listener);
            } catch (RuntimeException | Error cleanup) {
                failure = append(failure, cleanup);
            }
        }
        return failure;
    }

    private static void invoke(MachineLifecycleEvent event, MachineLifecycleListener listener) {
        switch (event) {
            case MachineLifecycleEvent.Loaded loaded -> listener.onLoaded(loaded);
            case MachineLifecycleEvent.Unloaded unloaded -> listener.onUnloaded(unloaded);
            case MachineLifecycleEvent.FormedChanged formed -> listener.onFormedChanged(formed);
            case MachineLifecycleEvent.ControllerBroken broken -> listener.onControllerBroken(broken);
        }
    }

    private static Throwable append(@Nullable Throwable primary, Throwable additional) {
        if (primary == null) {
            return additional;
        }
        if (primary != additional) {
            primary.addSuppressed(additional);
        }
        return primary;
    }

    private static void throwFailure(@Nullable Throwable failure) {
        if (failure instanceof RuntimeException runtime) {
            throw runtime;
        }
        if (failure instanceof Error error) {
            throw error;
        }
    }

    public MachineInstance machine() {
        return machine;
    }

    public MachineLifecycleHost host() {
        return host;
    }

    public MachineIdentity identity() {
        return identity;
    }

    /** Total world time, shared by all recipe callbacks in this machine dispatch. */
    public long recipeWorldTick() {
        var execution = scheduledExecution;
        if (execution != null && execution.worldTick != Long.MIN_VALUE) return execution.worldTick;
        long tick = RecipeOwnerCalls.call(() -> {
            host.requireServerThread();
            return host.world().getTotalWorldTime();
        });
        if (execution != null) execution.worldTick = tick;
        return tick;
    }

    public <T> T recipeSnapshot(EnvironmentSnapshot.Source<T> source, boolean probing) {
        var execution = scheduledExecution;
        if (execution != null) {
            var value = execution.sample(source, probing);
            if (value != null) return value;
        }
        var captured = RecipeOwnerCalls.call(() -> {
            host.requireServerThread();
            return Objects.requireNonNull(source.capture(this), "Missing recipe snapshot");
        });
        if (execution != null) execution.remember(source, captured, probing);
        return captured;
    }

    public State state() {
        return state;
    }

    public boolean formed() {
        return formed;
    }

    /**
     * Persistent count of successful false-to-true formations; refresh within a formation keeps it.
     */
    public long formationGeneration() {
        return formationGeneration;
    }

    /**
     * Restore only during unpublished assembly; ports and formed authority are rebuilt afterward.
     */
    public void restoreFormationGeneration(long generation) {
        host.requireServerThread();
        if (state != State.CREATED || (int) GATE.getAcquire(this) != ASSEMBLING || generation < 0) {
            throw new IllegalStateException("Formation generation restore requires unpublished assembly and a nonnegative value");
        }
        formationGeneration = generation;
    }

    /**
     * Revokes new execution immediately; owner cleanup still waits for the scheduler's real join.
     */
    public void retire() {
        retired = true;
        invalidateNetwork();
    }

    private void markFaulted() {
        faulted = true;
        invalidateNetwork();
    }

    private void invalidateNetwork() {
        var device = machine.networkDevice();
        if (device != null) device.invalidatePublication();
    }

    public boolean retired() {
        return retired;
    }

    public @Nullable BlockPos structureMismatchPosition() {
        return structureMismatchPosition;
    }

    public @Nullable StructureMatch structureMatch() {
        return structureMatch;
    }

    /**
     * Readiness for ordinary recipe systems, not a transferable worker permission.
     */
    public boolean processingAllowed() {
        return formed && structureReady && schedulingAllowed();
    }

    /**
     * Temporary inconclusive checks preserve accepted formation, components and every work slot.
     */
    public void structureReadiness(boolean ready) {
        enterTransition();
        try {
            requireLoaded();
            requireQuiescent(capture());
            structureReady = ready;
        } finally {
            leave();
        }
    }

    /**
     * Ordinary components may run before formation, but never after unload, break or a fault.
     */
    public boolean schedulingAllowed() {
        return state == State.LOADED && !broken && !faulted && !retired && (gate == IDLE || gate == RUNNING);
    }

    /**
     * Creates/restores unpublished local components after host attachment. Factories and codecs may
     * read the attached host but must defer external registrations and world effects to onLoaded.
     * Failure retires the unpublished instance without sending cleanup to never-loaded listeners.
     */
    public void assemble(Runnable assembly) {
        host.requireServerThread();
        enter(ASSEMBLING);
        try {
            requireHealthy();
            if (state != State.CREATED || assemblyStarted) {
                throw new IllegalStateException("Machine assembly can run only once before load");
            }
            assemblyStarted = true;
            try {
                assembly.run();
                requireQuiescent(capture());
            } catch (RuntimeException | Error failure) {
                markFaulted();
                state = State.UNLOADED;
                throw failure;
            }
        } finally {
            leave();
        }
    }

    /**
     * Holds the loaded/unloaded machine's owner boundary for a complete save. Nested component and
     * work-slot codecs may check this boundary, but cannot recursively save, tick or change lifecycle.
     * The caller must have joined all workers; this gate rejects overlap rather than joining them.
     */
    public <T> T withPersistence(Supplier<T> save) {
        host.requireServerThread();
        enter(PERSISTING);
        try {
            requireHealthy();
            if (state == State.CREATED) {
                throw new IllegalStateException("Unloaded assembly cannot be saved before load succeeds");
            }
            try {
                requireQuiescent(capture());
                return save.get();
            } catch (RuntimeException | Error failure) {
                markFaulted();
                throw failure;
            }
        } finally {
            leave();
        }
    }

    public void load(MachineLifecycleEvent.LoadBoundary boundary) {
        enterTransition();
        try {
            requireHealthy();
            if (state != State.CREATED) {
                throw new IllegalStateException("Machine can only load once");
            }
            var captured = capture();
            requireQuiescent(captured);
            state = State.LOADED;
            try {
                publish(new MachineLifecycleEvent.Loaded(context(), boundary), captured.listeners());
            } catch (RuntimeException | Error failure) {
                markFaulted();
                // A prior listener may already own external registrations. Clean the same captured
                // participants even if a callback changed the registry or machine component map.
                throwFailure(unloadCaptured(MachineLifecycleEvent.UnloadReason.LOAD_FAILED, captured, failure));
            }
        } finally {
            leave();
        }
    }

    /**
     * Replace discovered public hatch bindings before notifying an actual formed transition.
     */
    public void form(MachineHatches hatches) {
        changeStructure(hatches);
    }

    /**
     * Clears structure-derived hatch bindings and pauses recipes, retaining all ordinary progress.
     */
    public void invalidateStructure() {
        changeStructure(null);
    }

    private void changeStructure(@Nullable MachineHatches hatches) {
        enterTransition();
        try {
            requireLoaded();
            if (retired && hatches != null) {
                throw new IllegalStateException("A retired machine cannot form");
            }
            var captured = capture();
            requireQuiescent(captured);
            if (!installStructure(hatches, null, StructureComponents.EMPTY, captured, new RecipeWorkBudget(Long.MAX_VALUE), null))
                throw new IllegalStateException("Structure installation exceeds the synchronous work range");
        } finally {
            leave();
        }
    }

    /**
     * Publication after the scheduler has joined workers. Validates a request and prepares all
     * bindings under the same ownership gate as their installation. A revoked/obsolete request
     * does nothing; null preparation means retry without publishing a false formed transition.
     * A completed UNFORMED candidate clears formation. Current exceptions fault the machine.
     * Rechecks authority after discovery callbacks, before installing or notifying listeners.
     */
    public boolean refreshStructure(BooleanSupplier applicable, Supplier<StructureAssembly> prepare) {
        return refreshStructure(applicable, prepare, new RecipeWorkBudget(Long.MAX_VALUE));
    }

    /**
     * All preparation is budgeted before the indivisible accepted-state and notification tail.
     */
    public boolean refreshStructure(BooleanSupplier applicable, Supplier<StructureAssembly> prepare, RecipeWorkBudget work) {
        enterTransition();
        try {
            if (state != State.LOADED || broken || retired) {
                return false;
            }
            requireHealthy();
            if (!work.take() || !applicable.getAsBoolean() || retired) {
                return false;
            }
            var captured = capture(work);
            if (captured == null) return false;
            var elements6 = captured.workSlots();
            for (int index6 = 0; index6 < elements6.size(); index6++) {
                var slots = elements6.get(index6);
                if (!work.take()) return false;
                slots.requireQuiescent();
            }
            try {
                var assembly = prepare.get();
                if (assembly == null || !work.take() || !applicable.getAsBoolean() || retired) {
                    return false;
                }
                return installStructure(assembly.hatches(), assembly.match(), assembly.components(), captured, work, assembly.mismatchPosition());
            } catch (RuntimeException | Error failure) {
                // A failed obsolete attempt still reports its exception, but cannot poison the
                // replacement generation. Failure to determine authority is itself unrecoverable.
                try {
                    if (applicable.getAsBoolean()) {
                        markFaulted();
                    }
                } catch (RuntimeException | Error authorityFailure) {
                    markFaulted();
                    if (failure != authorityFailure) {
                        failure.addSuppressed(authorityFailure);
                    }
                }
                throw failure;
            }
        } finally {
            leave();
        }
    }

    private static boolean sameBindings(List<?> previous, List<?> next) {
        if (previous == next) return true;
        if (previous.size() != next.size()) return false;
        for (int i = 0; i < previous.size(); i++) if (previous.get(i) != next.get(i)) return false;
        return true;
    }

    private void updateScanSources(@Nullable MachineHatches previous, @Nullable MachineHatches next) {
        if (previous == next || previous != null && next != null
            && sameBindings(previous.resources(), next.resources())
            && sameBindings(previous.energyInputs(), next.energyInputs())
            && sameBindings(previous.energyOutputs(), next.energyOutputs())) return;
        Object[] sources = scanSources.elements();
        for (int i = 0; i < scanSources.size(); i++) ((RecipeScanSource) sources[i]).unbind(machine);
        scanSources.clear();
        if (next == null) return;
        var resources = next.resources();
        for (int i = 0; i < resources.size(); i++) resources.get(i).collectRecipeScanSources(scanSources);
        var inputs = next.energyInputs();
        for (int i = 0; i < inputs.size(); i++) scanSources.add(inputs.get(i).context().scanSource());
        var outputs = next.energyOutputs();
        for (int i = 0; i < outputs.size(); i++) scanSources.add(outputs.get(i).context().scanSource());
        sources = scanSources.elements();
        for (int i = 0; i < scanSources.size(); i++) ((RecipeScanSource) sources[i]).bind(machine);
        machine.requestRecipeScan();
    }

    private boolean installStructure(@Nullable MachineHatches hatches, @Nullable StructureMatch match,
                                     StructureComponents ports, Captured captured, RecipeWorkBudget work, @Nullable BlockPos mismatchPosition) {
        boolean previous = formed;
        long generation = hatches != null && !previous ? Math.incrementExact(formationGeneration) : formationGeneration;
        var elements13 = ports.bindings();
        for (int index13 = 0; index13 < elements13.size(); index13++) {
            var binding = elements13.get(index13);
            if (!work.take()) return false;
            if (binding.context().machine() != machine || binding.context().formationGeneration() != generation) {
                throw new IllegalArgumentException("Structure ports belong to a different machine or formation generation");
            }
        }
        var prepared = new ObjectArrayList<ComponentMap<MachineInstance>.PreparedPut>();
        if (hatches != null) {
            var hatchPut = machine.components().preparePut(MachineHatches.TYPE, hatches, work);
            if (hatchPut == null) return false;
            var portsPut = machine.components().preparePut(StructureComponents.TYPE, ports, work);
            if (portsPut == null) return false;
            prepared.add(hatchPut);
            prepared.add(portsPut);
        }
        // Both component-map writes, accepted state and its listener sequence are indivisible.
        // Callbacks remain cooperative once admitted; a partial notification cannot yield a tick.
        boolean nextFormed = hatches != null;
        long installationCost = 3L + (previous != nextFormed ? captured.listeners().size() : 0);
        var accounting = work instanceof StructureCheckPolicy.Work actual ? actual : null;
        if (accounting == null ? !work.take(installationCost) : !accounting.reserveAtomic(installationCost))
            return false;
        var previousHatches = machine.components().get(MachineHatches.TYPE);
        if (hatches == null) {
            if (accounting != null) accounting.completeReserved();
            machine.components().remove(MachineHatches.TYPE);
            if (accounting != null) accounting.completeReserved();
            machine.components().remove(StructureComponents.TYPE);
        } else {
            machine.components().installPuts(prepared);
            if (accounting != null) {
                accounting.completeReserved();
                accounting.completeReserved();
            }
        }
        if (accounting != null) accounting.completeReserved();
        formationGeneration = generation;
        structureMatch = match;
        structureMismatchPosition = hatches == null ? mismatchPosition : null;
        formed = hatches != null;
        structureReady = true;
        try {
            updateScanSources(previousHatches, hatches);
            var type = machine.type();
            if (type != null && type.hasMachineEvents())
                type.dispatchEvent(new MachineStructureUpdateEvent(machine, formed, generation));
            if (previous != formed) {
                var event = new MachineLifecycleEvent.FormedChanged(context(), previous);
                var elements9 = captured.listeners();
                for (int index9 = 0; index9 < elements9.size(); index9++) {
                    var listener = elements9.get(index9);
                    if (accounting != null) accounting.completeReserved();
                    invoke(event, listener);
                }
            }
        } catch (RuntimeException | Error failure) {
            markFaulted();
            throw failure;
        }
        return true;
    }

    /**
     * Ends the loaded instance exactly once. CHUNK_UNLOAD and INVALIDATED preserve work-slot state:
     * no END, cancellation or historical IO refund. A new instance restores NBT and revalidates its
     * structure before recipes resume. Cleanup remains available after a callback/execution fault.
     */
    public boolean unload(MachineLifecycleEvent.UnloadReason reason) {
        if (reason == MachineLifecycleEvent.UnloadReason.LOAD_FAILED) {
            throw new IllegalArgumentException("LOAD_FAILED is emitted only by failed load cleanup");
        }
        enterTransition();
        try {
            if (state == State.UNLOADED) {
                return false;
            }
            var attempt = captureForCleanup();
            requireQuiescent(attempt.captured());
            if (state == State.CREATED && attempt.failure() == null) {
                state = State.UNLOADED;
                return true;
            }
            throwFailure(unloadCaptured(reason, attempt.captured(), attempt.failure()));
            return true;
        } finally {
            leave();
        }
    }

    /**
     * Break event, owned ordinary-process cancellation, then unload, even if an earlier cleanup
     * fails. Gates execution before callbacks. No END or refund of earlier completed stages.
     */
    public boolean controllerBroken() {
        enterTransition();
        try {
            if (broken) {
                return false;
            }
            if (state != State.LOADED) {
                throw new IllegalStateException("Controller break requires a loaded machine");
            }
            var attempt = captureForCleanup();
            var captured = attempt.captured();
            requireQuiescent(captured);
            broken = true;
            invalidateNetwork();
            Throwable failure = publishAll(new MachineLifecycleEvent.ControllerBroken(context()), captured.listeners(), attempt.failure());
            var reason = RecipeText.ControllerBroken.failure();
            var elements12 = captured.workSlots();
            for (int index12 = 0; index12 < elements12.size(); index12++) {
                var slots = elements12.get(index12);
                try {
                    slots.cancelAll(reason);
                } catch (RuntimeException | Error cleanup) {
                    failure = append(failure, cleanup);
                }
            }
            throwFailure(unloadCaptured(MachineLifecycleEvent.UnloadReason.INVALIDATED, captured, failure));
            return true;
        } finally {
            leave();
        }
    }

    /**
     * MachineInstance dispatch boundary; worker ownership must come from the real scheduler.
     */
    public void runScheduled(Runnable execution) {
        enter(RUNNING);
        try {
            requireHealthy();
            if (state != State.LOADED || broken || retired) {
                return;
            }
            long started = System.nanoTime();
            try {
                execution.run();
            } catch (RuntimeException | Error failure) {
                markFaulted();
                throw failure;
            } finally {
                machine.timing().callbacks.recordSince(started);
            }
        } finally {
            leave();
        }
    }

    /**
     * Captures deferred owner execution without running callbacks. The returned handle retains the
     * RUNNING gate until its original and current work slots are quiescent. Unloaded, broken or
     * retired machines decline new work; a runtime fault retains the ordinary fatal boundary.
     */
    @Nullable
    public ScheduledExecution beginScheduled() {
        host.requireServerThread();
        enter(RUNNING);
        boolean retained = false;
        try {
            requireHealthy();
            if (state != State.LOADED || broken || retired) {
                return null;
            }
            try {
                var execution = new ScheduledExecution(this, capture().workSlots());
                scheduledExecution = execution;
                retained = true;
                return execution;
            } catch (RuntimeException | Error failure) {
                markFaulted();
                throw failure;
            }
        } finally {
            if (!retained) {
                leave();
            }
        }
    }

    /**
     * Only the dedicated owner normal-callback scope may replace ordinary recipe ticking.
     */
    public boolean deferRecipeWork(MachineWorkSlots slots) {
        var execution = scheduledExecution;
        return execution != null && execution.defer(slots);
    }

    /**
     * Captures the exact scanner callback before any acquisition; the scheduler owns its attempt.
     */
    public boolean deferRecipeScan(RecipeScanner scanner, ScanLimits limits) {
        var execution = scheduledExecution;
        return execution != null && execution.deferScan(scanner, limits);
    }

    /**
     * A check, not a lock spanning serialization; the caller must already hold exclusive ownership.
     */
    public void requirePersistenceBoundary() {
        requireHealthy();
        int phase = (int) GATE.getAcquire(this);
        if (phase == ASSEMBLING || phase == PERSISTING) {
            host.requireServerThread();
        } else if (phase != IDLE) {
            throw new IllegalStateException("Machine boundary is active");
        }
    }

    private void enterTransition() {
        host.requireServerThread();
        enter(TRANSITION);
    }

    private void enter(int phase) {
        if (!(boolean) GATE.compareAndSet(this, IDLE, phase)) {
            throw new IllegalStateException("Machine boundary overlaps execution or another lifecycle callback");
        }
    }

    private void leave() {
        GATE.setRelease(this, IDLE);
    }

    private void requireHealthy() {
        if (faulted) {
            throw new IllegalStateException("Machine has an unrecoverable runtime failure");
        }
    }

    private void requireLoaded() {
        requireHealthy();
        if (state != State.LOADED || broken) {
            throw new IllegalStateException("Machine is not loaded");
        }
    }

    private MachineLifecycleContext context() {
        if (lifecycleContext == null || lifecycleContext.formed() != formed)
            lifecycleContext = new MachineLifecycleContext(machine, identity, host, formed);
        return lifecycleContext;
    }

    private Captured capture() {
        if (capturedBindings == machine.components().orderedBindings() && capturedGlobals == registry.snapshot())
            return participantCapture;
        return capture(new RecipeWorkBudget(Long.MAX_VALUE));
    }

    @Nullable
    @SuppressWarnings("DataFlowIssue")
    private Captured capture(RecipeWorkBudget work) {
        var ordered = machine.components().orderedBindings(work);
        if (ordered == null) return null;
        var globals = registry.snapshot();
        if (ordered == capturedBindings && globals == capturedGlobals) return participantCapture;
        if (ordered != capturedBindings) {
            var listeners = new ObjectArrayList<MachineLifecycleListener>();
            var workSlots = new ObjectArrayList<MachineWorkSlots>();
            var seenSlots = new ReferenceOpenHashSet<MachineWorkSlots>();
            for (int index = 0; index < ordered.size(); index++) {
                var binding = ordered.get(index);
                if (!work.take()) return null;
                if (binding.component() instanceof MachineLifecycleListener listener) listeners.add(listener);
                if (binding.component() instanceof MachineWorkSlots slots && seenSlots.add(slots)) {
                    workSlots.add(slots);
                }
            }
            lastCaptured = new Captured(listeners, workSlots);
        }
        Captured complete = lastCaptured;
        if (!globals.isEmpty()) {
            if (!work.take((long) lastCaptured.listeners().size() + globals.size())) return null;
            var listeners = new ObjectArrayList<>(lastCaptured.listeners());
            listeners.addAll(globals);
            complete = new Captured(listeners, lastCaptured.workSlots());
        }
        capturedBindings = ordered;
        capturedGlobals = globals;
        participantCapture = complete;
        return complete;
    }

    private CleanupCapture captureForCleanup() {
        try {
            return new CleanupCapture(capture(), null);
        } catch (RuntimeException | Error failure) {
            markFaulted();
            // Graph corruption must remain fatal, but must not strand PN/global registrations.
            // Preserve the last ordered participants, then include newly assembled ones by identity.
            var listeners = new ObjectArrayList<MachineLifecycleListener>();
            var slots = new ObjectArrayList<MachineWorkSlots>();
            var seenListeners = new ReferenceOpenHashSet<MachineLifecycleListener>();
            var seenSlots = new ReferenceOpenHashSet<MachineWorkSlots>();
            if (lastCaptured != null) {
                var elements10 = lastCaptured.listeners();
                for (int index10 = 0; index10 < elements10.size(); index10++) {
                    var listener = elements10.get(index10);
                    if (seenListeners.add(listener)) {
                        listeners.add(listener);
                    }
                }
                var elements8 = lastCaptured.workSlots();
                for (int index8 = 0; index8 < elements8.size(); index8++) {
                    var prior = elements8.get(index8);
                    if (seenSlots.add(prior)) {
                        slots.add(prior);
                    }
                }
            }
            var elements15 = machine.components().assemblyBindings();
            for (int index15 = 0; index15 < elements15.size(); index15++) {
                var binding = elements15.get(index15);
                if (binding.component() instanceof MachineLifecycleListener listener && seenListeners.add(listener)) {
                    listeners.add(listener);
                }
                if (binding.component() instanceof MachineWorkSlots candidate && seenSlots.add(candidate)) {
                    if (candidate.owner() == machine) {
                        slots.add(candidate);
                    } else {
                        failure.addSuppressed(new IllegalStateException("Foreign work slots excluded from machine cleanup"));
                    }
                }
            }

            var elements4 = registry.snapshot();
            for (int index4 = 0; index4 < elements4.size(); index4++) {
                var listener = elements4.get(index4);
                if (seenListeners.add(listener)) {
                    listeners.add(listener);
                }
            }

            return new CleanupCapture(new Captured(listeners, slots), failure);
        }
    }

    @Nullable
    private Throwable unloadCaptured(MachineLifecycleEvent.UnloadReason reason, Captured captured, @Nullable Throwable failure) {
        state = State.UNLOADED;
        failure = publishAll(new MachineLifecycleEvent.Unloaded(context(), reason), captured.listeners(), failure);
        updateScanSources(machine.components().get(MachineHatches.TYPE), null);
        machine.components().remove(MachineHatches.TYPE);
        machine.components().remove(StructureComponents.TYPE);
        structureMatch = null;
        structureMismatchPosition = null;
        formed = false;
        if (failure != null) {
            markFaulted();
        }
        return failure;
    }

    public enum State {CREATED, LOADED, UNLOADED}

    /**
     * One deferred lifecycle ownership transfer, controlled only by its creating server thread.
     * This handle does not dispatch or join workers. Callers retain it through source exit and exact
     * compensation, using cleanup after retirement or faults before trying to release ownership.
     */
    public static final class ScheduledExecution {
        private final MachineLifecycle lifecycle;
        private final Thread owner = Thread.currentThread();
        private final ObjectArrayList<MachineWorkSlots> observedSlots = new ObjectArrayList<>();
        private final ReferenceOpenHashSet<MachineWorkSlots> observedSlotIdentities = new ReferenceOpenHashSet<>();
        private final ReferenceOpenHashSet<MachineWorkSlots> completedDeferred = new ReferenceOpenHashSet<>();
        private final ReferenceOpenHashSet<RecipeScanner> dispatchedScanners = new ReferenceOpenHashSet<>();
        private long worldTick;
        private EnvironmentSnapshot.Source<?> sampleSource;
        private Object sampleValue;
        private boolean samplingProbe;
        private Reference2ObjectOpenHashMap<EnvironmentSnapshot.Source<?>, Object> extraSamples;
        private boolean executing;
        private boolean finished;
        private boolean componentScope;
        @Nullable
        private WorkerAction workerAction;
        @Nullable
        private Thread callbackWorker;
        @Nullable
        private DeferredScan deferredScan;
        @Nullable
        private MachineWorkSlots deferred;
        @Nullable
        private Throwable failure;

        private ScheduledExecution(MachineLifecycle lifecycle, List<MachineWorkSlots> capturedSlots) {
            this.lifecycle = lifecycle;
            worldTick = lifecycle.host.sampledWorldTick();
            observe(capturedSlots);
        }

        // A machine has one exclusive execution lane. Most machines request at most one snapshot type.
        @SuppressWarnings("unchecked")
        private <T> @Nullable T sample(EnvironmentSnapshot.Source<T> source, boolean probing) {
            if (samplingProbe != probing) return null;
            if (sampleSource == source) return (T) sampleValue;
            return extraSamples == null ? null : (T) extraSamples.get(source);
        }

        private <T> void remember(EnvironmentSnapshot.Source<T> source, T value, boolean probing) {
            if (sampleSource == null || samplingProbe != probing) {
                if (extraSamples != null) extraSamples.clear();
                samplingProbe = probing;
                sampleSource = source;
                sampleValue = value;
            } else {
                if (extraSamples == null) extraSamples = new Reference2ObjectOpenHashMap<>(2);
                extraSamples.put(source, value);
            }
        }

        private void observe(List<MachineWorkSlots> slots) {
            for (int index7 = 0; index7 < slots.size(); index7++) {
                var candidate = slots.get(index7);
                if (observedSlotIdentities.add(candidate)) {
                    observedSlots.add(candidate);
                }
            }
        }

        /**
         * Returns false without calling the body once retirement or a fault revokes forward work.
         */
        public boolean run(Runnable execution) {
            requireOwner();
            if (!lifecycle.schedulingAllowed()) {
                return false;
            }
            invoke(execution);
            return true;
        }

        /**
         * Runs one consumed normal callback with the precise work-slot deferral hook enabled.
         */
        public boolean runComponent(Runnable execution) {
            requireOwner();
            if (deferred != null || deferredScan != null) {
                throw new IllegalStateException("Previous component work is still deferred");
            }
            if (!lifecycle.schedulingAllowed()) {
                return false;
            }
            componentScope = true;
            try {
                invoke(execution);
            } finally {
                componentScope = false;
            }
            return true;
        }

        /**
         * Transfers one exclusive callback chunk; the scheduler must prove exit before reclaiming it.
         */
        @SuppressWarnings("ReturnOfInnerClass") // This exact lifecycle handle owns the one-use worker claim.
        public WorkerAction delegateWorker(Runnable execution) {
            requireOwner();
            if (workerAction != null) throw new IllegalStateException("A machine callback is already delegated");
            workerAction = new WorkerAction(execution);
            return workerAction;
        }

        public void finishWorker(WorkerAction expected) {
            requireOwner(true);
            if (workerAction != expected)
                throw new IllegalArgumentException("Different worker claim");
            expected.reclaim();
            workerAction = null;
        }

        private boolean defer(MachineWorkSlots slots) {
            if (!callbackThread() || !executing || !componentScope || finished) {
                return false;
            }
            if (slots.owner() != lifecycle.machine) {
                throw new IllegalArgumentException("Deferred slots belong to another machine");
            }
            if (deferredScan != null)
                throw new IllegalStateException("A scanner attempt must settle before work slots");
            if (completedDeferred.contains(slots)) {
                return true;
            }
            if (deferred != null && deferred != slots) {
                throw new IllegalStateException("One normal callback deferred multiple work-slot hosts");
            }
            deferred = slots;
            observe(List.of(slots));
            return true;
        }

        private boolean deferScan(RecipeScanner scanner, ScanLimits limits) {
            if (!callbackThread() || !executing || !componentScope || finished) return false;
            var policy = lifecycle.machine.executionPolicy();
            if (Thread.currentThread() == owner && policy != null && !policy.scanAsync()) return false;
            if (scanner.host().owner() != lifecycle.machine)
                throw new IllegalArgumentException("Deferred scanner belongs to another machine");
            if (dispatchedScanners.contains(scanner)) return true;
            if (deferredScan != null)
                throw new IllegalStateException("One normal callback deferred multiple recipe scanners");
            if (deferred != null)
                throw new IllegalStateException("Work slots must settle before a later scan callback");
            dispatchedScanners.add(scanner);
            deferredScan = new DeferredScan(scanner, limits);
            return true;
        }

        public @Nullable DeferredScan deferredRecipeScan() {
            requireReader();
            return deferredScan;
        }

        public void finishDeferredRecipeScan(DeferredScan expected) {
            requireOwner();
            if (deferredScan != expected)
                throw new IllegalArgumentException("Different deferred scanner");
            if (expected.scanner().pendingScan() != null)
                throw new IllegalStateException("Scanner still owns its attempt");
            deferredScan = null;
        }

        @Nullable
        public MachineWorkSlots deferredRecipeWork() {
            requireReader();
            return deferred;
        }

        /**
         * Acknowledges exact finished work before any successor normal callback can run.
         */
        public void finishDeferredRecipeWork(MachineWorkSlots slots) {
            requireOwner();
            if (deferred != slots) {
                throw new IllegalArgumentException("Different deferred work-slot host");
            }
            slots.requireQuiescent();
            completedDeferred.add(slots);
            deferred = null;
        }

        /**
         * Mandatory confirmation/compensation remains callable after retirement or a runtime fault.
         */
        public void cleanup(Runnable cleanup) {
            requireOwner();
            invoke(cleanup);
        }

        private void invoke(Runnable execution) {
            long started = System.nanoTime();
            executing = true;
            try {
                execution.run();
            } catch (RuntimeException | Error observed) {
                record(observed);
                throw observed;
            } finally {
                lifecycle.machine.timing().callbacks.recordSince(started);
                executing = false;
            }
        }

        /**
         * Records an actual worker or business failure without releasing its cleanup obligation.
         */
        public void recordFailure(Throwable observed) {
            requireOwner();
            record(observed);
        }

        private void record(Throwable observed) {
            failure = append(failure, observed);
            lifecycle.markFaulted();
        }

        /**
         * Pending work is an ordinary false result and retains this exact handle and RUNNING gate.
         * Removed or replaced work slots cannot hide any obligations observed by this handle.
         */
        public boolean tryFinish() {
            requireOwner();
            if (workerAction != null) return false;
            executing = true;
            try {
                observe(lifecycle.capture().workSlots());
                if (deferred != null || deferredScan != null) {
                    return false;
                }
                boolean quiescent = true;
                for (int index = 0; index < observedSlots.size(); index++) {
                    var slots = observedSlots.get(index);
                    quiescent &= slots.quiescent();
                }
                if (!quiescent) {
                    return false;
                }
                finished = true;
                lifecycle.scheduledExecution = null;
                lifecycle.leave();
                return true;
            } catch (RuntimeException | Error observed) {
                record(observed);
                throw observed;
            } finally {
                executing = false;
            }
        }

        public boolean finished() {
            return finished;
        }

        @Nullable
        public Throwable failure() {
            return failure;
        }

        private void requireOwner() {
            requireOwner(false);
        }

        private void requireOwner(boolean workerReceipt) {
            if (Thread.currentThread() != owner || executing || finished || !workerReceipt && workerAction != null || lifecycle.scheduledExecution != this
                || (int) GATE.getAcquire(lifecycle) != RUNNING) {
                throw new IllegalStateException("Scheduled execution requires its idle captured owner");
            }
            lifecycle.host.requireServerThread();
        }

        private boolean callbackThread() {
            return Thread.currentThread() == owner || Thread.currentThread() == callbackWorker;
        }

        private void requireReader() {
            if (Thread.currentThread() == callbackWorker && executing && !finished && lifecycle.scheduledExecution == this)
                return;
            requireOwner();
        }

        public record DeferredScan(RecipeScanner scanner, ScanLimits limits) {
        }

        public final class WorkerAction implements Runnable {
            private static final int READY = 0, RUNNING = 1, EXITED = 2, RECLAIMED = 3;
            private static final VarHandle STATE;

            static {
                try {
                    STATE = MethodHandles.lookup().findVarHandle(WorkerAction.class, "state", int.class);
                } catch (ReflectiveOperationException failure) {
                    throw new ExceptionInInitializerError(failure);
                }
            }

            private final Runnable execution;
            @SuppressWarnings({"unused", "FieldMayBeFinal"})
            private int state = READY;

            private WorkerAction(Runnable execution) {
                this.execution = execution;
            }

            private void reclaim() {
                if ((int) STATE.compareAndExchangeAcquire(this, READY, RECLAIMED) == RUNNING)
                    throw new IllegalStateException("Machine worker has not exited");
            }

            @Override
            public void run() {
                if (workerAction != this || !STATE.compareAndSet(this, READY, RUNNING))
                    throw new IllegalStateException("Machine worker claim was already consumed");
                callbackWorker = Thread.currentThread();
                componentScope = true;
                try {
                    invoke(execution);
                } finally {
                    componentScope = false;
                    callbackWorker = null;
                    STATE.setRelease(this, EXITED);
                }
            }
        }
    }

    private record Captured(List<MachineLifecycleListener> listeners, List<MachineWorkSlots> workSlots) {
    }

    private record CleanupCapture(Captured captured, @Nullable Throwable failure) {
    }
}
