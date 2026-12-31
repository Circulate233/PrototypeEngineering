package com.circulation.prototype_eng.scheduler;

import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.scheduler.ExecutionMode;
import com.circulation.prototype_eng.api.scheduler.ScheduledTask;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedDeadline;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedExecution;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedMachineTask;
import com.circulation.prototype_eng.scheduler.planned.PlannedTaskExecutor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class MachineRecipeExecutionFactory implements TaskScheduler.PlannedFactory {
    private final Supplier<List<TaskScheduler.PlannedCandidate>> candidates;
    private final Supplier<Runnable> preparation;
    private final LongSupplier tick;
    private final BooleanSupplier tickOpen;
    private final Predicate<MachineInstance> concurrentAdmission;

    MachineRecipeExecutionFactory(Supplier<List<TaskScheduler.PlannedCandidate>> candidates, Supplier<Runnable> preparation,
                                  LongSupplier tick, BooleanSupplier tickOpen, Predicate<MachineInstance> concurrentAdmission) {
        this.candidates = candidates;
        this.preparation = preparation;
        this.tick = tick;
        this.tickOpen = tickOpen;
        this.concurrentAdmission = concurrentAdmission;
    }

    @Nullable
    private static MachineInstance machine(ScheduledTask task) {
        return task instanceof PlannedMachineTask host ? host.plannedMachine() : null;
    }

    @Override
    public boolean owns(ScheduledTask task) {
        var machine = machine(task);
        return machine != null && owns(task, machine);
    }

    private boolean owns(ScheduledTask task, MachineInstance machine) {
        if (machine.lifecycle() == null) {
            return false;
        }
        var mode = task.executionMode();
        return mode == ExecutionMode.PLANNED_PARALLEL
            || mode == ExecutionMode.CONCURRENT && concurrentAdmission.test(machine);
    }

    @Override
    @Nullable
    public PlannedExecution capture(PlannedTaskExecutor tasks, PlannedDeadline forwardDeadline) {
        var elements = candidates.get();
        if (elements.isEmpty()) return null;
        var captured = new ObjectArrayList<MachineRecipeExecution.Candidate>();
        ReferenceOpenHashSet<MachineInstance> unique = null;
        for (int index = 0; index < elements.size(); index++) {
            var candidate = elements.get(index);
            if (!candidate.current().getAsBoolean()) {
                continue;
            }
            var machine = machine(candidate.task());
            if (machine == null || !owns(candidate.task(), machine)) {
                continue;
            }
            var lifecycle = machine.lifecycle();
            var machineMode = machine.executionMode();
            var policy = machine.executionPolicy();
            if (!captured.isEmpty()) {
                if (unique == null) {
                    unique = new ReferenceOpenHashSet<>(elements.size());
                    unique.add(captured.getFirst().machine());
                }
                if (!unique.add(machine))
                    throw new IllegalStateException("Machine registered through multiple scheduled hosts");
            }
            captured.add(new MachineRecipeExecution.Candidate(machine, lifecycle,
                () -> candidate.current().getAsBoolean() && candidate.task().executionMode() == candidate.mode()
                    && machine(candidate.task()) == machine
                    && machine.lifecycle() == lifecycle && machine.executionMode() == machineMode
                    && machine.executionPolicy() == policy, policy,
                policy != null && (policy.workAsync() || policy.scanAsync())
                    ? candidate.task().affinityKeys() : Set.of()));
        }
        if (captured.isEmpty()) {
            return null;
        }
        long capturedTick = tick.getAsLong();
        return new MachineRecipeExecution(tasks, captured, forwardDeadline, preparation.get(),
            () -> tickOpen.getAsBoolean() && tick.getAsLong() == capturedTick);
    }
}
