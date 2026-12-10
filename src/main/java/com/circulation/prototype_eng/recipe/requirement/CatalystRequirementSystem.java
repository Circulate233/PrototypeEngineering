package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.CatalystRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveState;
import com.circulation.prototype_eng.api.storage.ImmutableResourceAmounts;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import com.circulation.prototype_eng.localization.RecipeText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class CatalystRequirementSystem implements RecipeRequirementSystem<CatalystRequirement> {
    @Override
    public boolean requiresOwnerThread() {
        return true;
    }

    @Override
    public @Nullable Object crossRecipeTickIo(CatalystRequirement payload) {
        return null;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<CatalystRequirement> requirement) {
        var path = process.requirementPath();
        var state = SelectiveState.getOrCreate(process);
        if (state.selection(path) != null) return RequirementTransaction.SUCCESS;

        var payload = requirement.payload();
        double percent = payload.consumptionPercent();
        boolean consumeOnMatch = percent == 100 || percent > 0 && process.random("catalyst:" + path).nextDouble() * 100 < percent;
        var reservations = new ObjectArrayList<ResourceReservation>();
        var hatches = process.hatches().resources();
        String id = requirement.id().toString();
        for (int index = 0; index < payload.candidates().size(); index++) {
            var candidate = payload.candidates().get(index);
            ProcessResult result;
            try {
                result = ResourceRequirementSystem.reserve(hatches,
                    ImmutableResourceAmounts.single(candidate.what(), candidate.amount()), true, true, false, id, reservations);
            } catch (RuntimeException | Error failure) {
                ReservedRequirement.rollbackAfterFailure(reservations, failure);
                throw failure;
            }
            if (result == ProcessResult.SUCCESS) {
                if (!consumeOnMatch) ResourceTransactions.rollback(reservations);
                return SelectiveRequirementSystem.beginEarlyEffects(process, state, path, index,
                    consumeOnMatch ? reservations : List.of(), payload.modifiers());
            }
            if (result instanceof ProcessResult.Blocked blocked
                && blocked.reason().equals(RecipeText.StorageChanged.getTranslationKey())) {
                return new ReservedRequirement(result, reservations);
            }
            if (!reservations.isEmpty()) {
                ResourceTransactions.rollback(reservations);
                reservations.clear();
            }
        }
        return SelectiveRequirementSystem.beginEarlyEffects(process, state, path, -1, List.of(), List.of());
    }

    @Override
    public RequirementTransaction end(RecipeProcess process, RecipeRequirement<CatalystRequirement> requirement) {
        var state = process.components().get(SelectiveState.TYPE);
        var selection = state == null ? null : state.selection(process.requirementPath());
        return selection == null || selection.completed() ? RequirementTransaction.SUCCESS
            : SelectiveRequirementSystem.finishEffects(selection);
    }
}
