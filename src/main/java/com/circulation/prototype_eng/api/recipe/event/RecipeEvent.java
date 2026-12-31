package com.circulation.prototype_eng.api.recipe.event;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public abstract class RecipeEvent implements MachineEvent, RequirementTransaction {
    private final RecipeProcess process;
    private final Phase phase;
    private final RecipeStage stage;
    private record Effect(CallbackThread thread, RequirementTransaction transaction) {
    }

    private List<Effect> effects = List.of();
    private ProcessResult result = ProcessResult.SUCCESS;
    private boolean stopped;
    protected RecipeEvent(RecipeProcess process, Phase phase, RecipeStage stage) {
        this.process = process;
        this.phase = phase;
        this.stage = stage;
    }

    public final RecipeProcess process() {
        return process;
    }

    @Override
    public final MachineInstance machine() {
        return process.owner();
    }

    public final RecipeStage stage() {
        return stage;
    }

    public final Phase phase() {
        return phase;
    }

    public final int parallelism() {
        return RecipeParallelism.effective(process);
    }

    public final List<GenericStack> inputs() {
        return process.state().started() ? process.outputs().inputs() : process.heldInputs();
    }

    public final List<GenericStack> outputs() {
        return process.outputs().outputs();
    }

    public final boolean probing() {
        return process.probing();
    }

    public final boolean propagationStopped() {
        return stopped;
    }

    public void acceptResult(ProcessResult value) {
        Objects.requireNonNull(value, "Recipe callback result");
        if (value != ProcessResult.SUCCESS) {
            result = value;
            stopped = true;
        }
    }

    public void addTransaction(RequirementTransaction transaction) {
        addTransaction(RecipeOwnerCalls.onWorker() ? CallbackThread.ASYNC : CallbackThread.OWNER, transaction);
    }

    public void addTransaction(CallbackThread thread, RequirementTransaction transaction) {
        if (effects.isEmpty()) effects = new ObjectArrayList<>(2);
        effects.add(new Effect(Objects.requireNonNull(thread), Objects.requireNonNull(transaction)));
    }

    @Override
    public ProcessResult result() {
        return result == ProcessResult.SUCCESS ? visit(RequirementTransaction::result) : result;
    }

    @Override
    public final List<ResourceReservation> reservations() {
        if (effects.isEmpty()) return List.of();
        var tokens = new ObjectArrayList<ResourceReservation>();
        visit(tx -> {
            tokens.addAll(tx.reservations());
            return ProcessResult.SUCCESS;
        });
        return tokens;
    }

    @Override
    public final void commit() {
        visit(tx -> {
            tx.commit();
            return ProcessResult.SUCCESS;
        });
    }

    @Override
    public final void complete() {
        visit(tx -> {
            tx.complete();
            return ProcessResult.SUCCESS;
        });
    }

    private ProcessResult visit(Function<RequirementTransaction, ProcessResult> action) {
        for (int i = 0, size = effects.size(); i < size; ) {
            var effect = effects.get(i++);
            ProcessResult outcome;
            if (effect.thread == CallbackThread.OWNER && RecipeOwnerCalls.onWorker()) {
                int first = i - 1;
                while (i < size && effects.get(i).thread == CallbackThread.OWNER) i++;
                int end = i;
                outcome = RecipeOwnerCalls.call(() -> {
                    for (int j = first; j < end; j++) {
                        var step = action.apply(effects.get(j).transaction);
                        if (step != ProcessResult.SUCCESS) return step;
                    }
                    return ProcessResult.SUCCESS;
                });
            } else outcome = action.apply(effect.transaction);
            if (outcome != ProcessResult.SUCCESS) return outcome;
        }
        return ProcessResult.SUCCESS;
    }

    @Override
    public final void rollback() {
        var failure = rollback(effects.size(), 0, null);
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException error) throw error;
    }

    private @Nullable Throwable rollback(int end, int start, @Nullable Throwable failure) {
        for (int index = end - 1; index >= start; index--) {
            try {
                var effect = effects.get(index);
                if (effect.thread == CallbackThread.OWNER && RecipeOwnerCalls.onWorker()) {
                    int limit = index + 1;
                    while (index > start && effects.get(index - 1).thread == CallbackThread.OWNER) index--;
                    int first = index;
                    var previous = failure;
                    failure = RecipeOwnerCalls.call(() -> rollback(limit, first, previous));
                } else effect.transaction.rollback();
            } catch (RuntimeException | Error observed) {
                if (failure == null) failure = observed;
                else if (observed != failure) failure.addSuppressed(observed);
            }
        }
        return failure;
    }

    public enum Phase {PRE, POST}
}
