package com.circulation.prototype_eng.recipe.requirement;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.InventoryInputRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.util.AEKeyLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

public final class InventoryInputSystem implements RecipeRequirementSystem<InventoryInputRequirement> {
    @Override
    public @Nullable Object crossRecipeTickIo(InventoryInputRequirement payload) {
        return null;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<InventoryInputRequirement> requirement) {
        var hatches = process.hatches().resources();
        var amounts = new AEKeyLinkedOpenHashMap(6);
        ResourceInputResolver.collectAvailable(hatches, new ReferenceOpenHashSet<>(hatches.size()), amounts);
        var inventory = new GenericStack[amounts.size()];
        var entries = amounts.object2LongEntrySet().fastIterator();
        for (int i = 0; i < inventory.length; i++) {
            var entry = entries.next();
            inventory[i] = new GenericStack(entry.getKey(), entry.getLongValue());
        }
        var available = List.of(inventory);
        int parallelism = RecipeParallelism.effective(process);
        var input = requirement.payload();
        var selected = new ObjectArrayList<GenericStack>();
        var check = input.checkThread() == CallbackThread.OWNER && input.consumptionThread() == CallbackThread.OWNER
            && RecipeOwnerCalls.onWorker() ? RecipeOwnerCalls.call(() -> select(input, available, parallelism, selected))
            : select(input, available, parallelism, selected);
        if (check != ProcessResult.SUCCESS) return new ReservedRequirement(check, List.of());
        amounts.clear();
        for (int i = 0; i < selected.size(); i++) {
            var stack = selected.get(i);
            if (stack.amount() <= 0) throw new IllegalArgumentException("Inventory input must be positive");
            ResourceRequirementSystem.addChecked(amounts, stack.what(), stack.amount());
        }
        var reservations = new ObjectArrayList<ResourceReservation>();
        try {
            var result = ResourceRequirementSystem.reserve(hatches, amounts, true, !amounts.isEmpty(), false,
                requirement.id().toString(), reservations);
            return new ReservedRequirement(result, reservations);
        } catch (RuntimeException | Error failure) {
            ReservedRequirement.rollbackAfterFailure(reservations, failure);
            throw failure;
        }
    }

    private static ProcessResult select(InventoryInputRequirement input, List<GenericStack> available,
                                        int parallelism, List<GenericStack> selected) {
        var check = input.checkThread() == CallbackThread.OWNER && RecipeOwnerCalls.onWorker()
            ? RecipeOwnerCalls.call(() -> input.check().evaluate(available, parallelism)) : input.check().evaluate(available, parallelism);
        if (Objects.requireNonNull(check) != ProcessResult.SUCCESS) return check;
        if (input.consumptionThread() == CallbackThread.OWNER && RecipeOwnerCalls.onWorker())
            RecipeOwnerCalls.run(() -> input.consumption().select(available, parallelism, selected));
        else input.consumption().select(available, parallelism, selected);
        return ProcessResult.SUCCESS;
    }
}
