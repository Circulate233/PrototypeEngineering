package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RandomResourceAmount;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.util.AEKeyLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

public final class RandomAmountSystem implements RecipeRequirementSystem<RandomResourceAmount> {
    private static RequirementTransaction transfer(RecipeProcess process, RecipeRequirement<RandomResourceAmount> requirement, boolean input) {
        var range = requirement.payload();
        var amount = range.sample(process.random("amount:" + process.requirementPath()), RecipeParallelism.effective(process));
        if (amount == 0) return RequirementTransaction.SUCCESS;
        var amounts = new AEKeyLinkedOpenHashMap(1);
        amounts.addTo(range.key(), amount);
        var tokens = new ObjectArrayList<ResourceReservation>();
        try {
            var result = ResourceRequirementSystem.reserve(process.hatches().resources(), amounts, input, true, false, requirement.id().toString(), tokens);
            return new ReservedRequirement(result, tokens);
        } catch (RuntimeException | Error failure) {
            ReservedRequirement.rollbackAfterFailure(tokens, failure);
            throw failure;
        }
    }

    @Override
    public @Nullable Object crossRecipeTickIo(RandomResourceAmount payload) {
        return null;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<RandomResourceAmount> requirement) {
        return requirement.payload().input() ? transfer(process, requirement, true) : RequirementTransaction.SUCCESS;
    }

    @Override
    public RequirementTransaction end(RecipeProcess process, RecipeRequirement<RandomResourceAmount> requirement) {
        return !requirement.payload().input() && !process.outputs().owns(process.requirementPath())
            ? transfer(process, requirement, false) : RequirementTransaction.SUCCESS;
    }
}
