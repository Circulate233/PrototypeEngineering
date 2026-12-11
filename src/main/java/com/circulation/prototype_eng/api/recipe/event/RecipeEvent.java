package com.circulation.prototype_eng.api.recipe.event;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceReservation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public abstract class RecipeEvent implements MachineEvent, RequirementTransaction {
    private final RecipeProcess process;
    private final Phase phase;
    private final RecipeStage stage;
    private final List<RequirementTransaction> effects = new ArrayList<>();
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
        effects.add(Objects.requireNonNull(transaction));
    }

    @Override
    public ProcessResult result() {
        if (result != ProcessResult.SUCCESS) return result;
        for (var effect : effects) if (effect.result() != ProcessResult.SUCCESS) return effect.result();
        return ProcessResult.SUCCESS;
    }

    @Override
    public final List<ResourceReservation> reservations() {
        var tokens = new ArrayList<ResourceReservation>();
        for (var effect : effects) tokens.addAll(effect.reservations());
        return tokens;
    }

    @Override
    public final void commit() {
        for (var effect : effects) effect.commit();
    }

    @Override
    public final void complete() {
        for (var effect : effects) effect.complete();
    }

    @Override
    public final void rollback() {
        Throwable failure = null;
        for (int index = effects.size() - 1; index >= 0; index--) {
            try {
                effects.get(index).rollback();
            } catch (RuntimeException | Error observed) {
                if (failure == null) failure = observed;
                else if (observed != failure) failure.addSuppressed(observed);
            }
        }
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException error) throw error;
    }

    public enum Phase {PRE, POST}
}
