package com.circulation.prototype_eng.api.recipe.event;

import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import net.minecraft.util.text.ITextComponent;

import java.util.Objects;

public final class RecipeFailureEvent extends RecipeEvent {
    private ProcessResult outcome;

    public RecipeFailureEvent(RecipeProcess process, RecipeStage stage, ProcessResult result) {
        super(process, Phase.POST, stage);
        if (result == ProcessResult.SUCCESS) throw new IllegalArgumentException("Failure event requires a rejected stage");
        outcome = Objects.requireNonNull(result);
    }

    public ITextComponent cause() {
        return outcome.message();
    }

    public boolean destructRecipe() {
        return outcome instanceof ProcessResult.Failure;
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
    public void addTransaction(RequirementTransaction transaction) {
        throw new IllegalStateException("Failure notification follows rollback and cannot acquire effects");
    }
}
