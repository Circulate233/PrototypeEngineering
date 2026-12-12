package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeCondition;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

public final class RecipeConditionSystem implements RecipeRequirementSystem<RecipeCondition> {
    @Override
    public RequirementThreading threading(RecipeCondition payload, RecipeStage stage) {
        return stage == RecipeStage.START && payload.requiresOwnerThread() ? OWNER_CHECK : RequirementThreading.ASYNC;
    }

    private static final RequirementThreading OWNER_CHECK = RequirementThreading.onOwner(RequirementThreading.Step.ACQUIRE);

    @Override
    public @Nullable Object crossRecipeTickIo(RecipeCondition payload) {
        return null;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<RecipeCondition> requirement) {
        var result = requirement.payload().check(process, RecipeParallelism.effective(process));
        return new ReservedRequirement(Objects.requireNonNull(result), List.of());
    }
}
