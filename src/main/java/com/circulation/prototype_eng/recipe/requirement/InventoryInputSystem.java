package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.InventoryInputRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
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
        ResourceInputResolver.collectAvailable(hatches, new ReferenceOpenHashSet<>(), amounts);
        var inventory = new ObjectArrayList<GenericStack>(amounts.size());
        for (var entry : amounts.object2LongEntrySet())
            inventory.add(new GenericStack(entry.getKey(), entry.getLongValue()));
        var available = List.copyOf(inventory);
        int parallelism = RecipeParallelism.effective(process);
        var input = requirement.payload();
        var check = Objects.requireNonNull(input.checkThread() == CallbackThread.OWNER
            ? RecipeOwnerCalls.call(() -> input.check().evaluate(available, parallelism)) : input.check().evaluate(available, parallelism));
        if (check != ProcessResult.SUCCESS) return new ReservedRequirement(check, List.of());
        var selected = new ObjectArrayList<GenericStack>();
        if (input.consumptionThread() == CallbackThread.OWNER)
            RecipeOwnerCalls.run(() -> input.consumption().select(available, parallelism, selected));
        else input.consumption().select(available, parallelism, selected);
        amounts.clear();
        for (var stack : selected) {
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
}
