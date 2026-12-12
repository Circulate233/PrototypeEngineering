package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import net.minecraft.util.text.ITextComponent;

import java.util.Objects;

public final class RecipeFailureEvent extends RecipeEvent {
    private final boolean canChangeProgress;
    private final double progress;
    private ProcessResult outcome;
    private double retryProgress;

    public RecipeFailureEvent(RecipeProcess process, RecipeStage stage, ProcessResult result) {
        this(process, stage, result, true);
    }

    public RecipeFailureEvent(RecipeProcess process, RecipeStage stage, ProcessResult result, boolean rejectedByStage) {
        super(process, Phase.POST, stage);
        if (result == ProcessResult.SUCCESS)
            throw new IllegalArgumentException("Failure event requires a rejected stage");
        outcome = Objects.requireNonNull(result);
        var state = process.state();
        canChangeProgress = rejectedByStage && state.lifecycle() == RecipeProcess.Lifecycle.RUNNING && !process.isMaterialCycle();
        progress = retryProgress = state.progress();
    }

    public ITextComponent cause() {
        return outcome.message();
    }

    public boolean destructRecipe() {
        return outcome instanceof ProcessResult.Failure;
    }

    /**
     * True when this running recipe's own stage failed and its progress may change if it is kept.
     */
    public boolean canChangeProgress() {
        return canChangeProgress;
    }

    public double progress() {
        return progress;
    }

    /**
     * Scaled progress to use if the process remains running. A terminal result keeps the old progress.
     */
    public double retryProgress() {
        return retryProgress;
    }

    public void resetProgress() {
        setRetryProgress(0);
    }

    /**
     * Subtracts work from the current retry target, down to zero.
     */
    public void regressProgress(double amount) {
        if (!Double.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid recipe progress loss");
        setRetryProgress(Math.max(0, retryProgress - amount));
    }

    /**
     * Sets the retry target between zero and the progress before failure.
     */
    public void setRetryProgress(double target) {
        if (!canChangeProgress) throw new IllegalStateException("This failure cannot change recipe progress");
        if (!Double.isFinite(target) || target < 0 || target > progress)
            throw new IllegalArgumentException("Recipe retry progress outside the current work interval");
        retryProgress = target;
    }

    @Override
    public ProcessResult result() {
        return outcome;
    }

    @Override
    public void acceptResult(ProcessResult value) {
        Objects.requireNonNull(value, "Failure callback result");
        if (value != ProcessResult.SUCCESS) outcome = value;
    }

    @Override
    public void addTransaction(CallbackThread thread, RequirementTransaction transaction) {
        throw new IllegalStateException("Failure notification follows rollback and cannot acquire effects");
    }
}
