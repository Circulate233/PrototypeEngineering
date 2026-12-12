package com.circulation.prototype_eng.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey2LongMap;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.ItemProcessingRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.localization.RecipeText;
import com.circulation.prototype_eng.util.AEKeyLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.tileentity.TileEntityFurnace;

import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ItemProcessingSystem implements RecipeRequirementSystem<ItemProcessingRequirement> {
    private static final RequirementThreading INPUT = RequirementThreading.onOwner(RequirementThreading.Step.ACQUIRE);

    @Override
    public RequirementThreading threading(ItemProcessingRequirement payload, RecipeStage stage) {
        return stage == RecipeStage.START ? INPUT : RequirementThreading.ASYNC;
    }

    @Override
    public @Nullable Object crossRecipeTickIo(ItemProcessingRequirement payload) {
        return null;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<ItemProcessingRequirement> requirement) {
        var hatches = process.hatches().resources();
        var stock = new AEKeyLinkedOpenHashMap(6);
        ResourceInputResolver.collectAvailable(hatches, new ReferenceOpenHashSet<>(), stock);
        var consumption = new AEKey2LongMap.OpenHashMap();
        var returns = new AEKey2LongMap.OpenHashMap();
        int parallelism = RecipeParallelism.effective(process);
        String id = requirement.id().toString();
        long remaining = switch (requirement.payload()) {
            case ItemProcessingRequirement.Fuel fuel -> Math.multiplyExact(fuel.burnTicks(), parallelism);
            case ItemProcessingRequirement.Tool ignored -> parallelism;
        };
        for (var entry : stock.object2LongEntrySet()) {
            if (!(entry.getKey() instanceof AEItemKey item)) continue;
            var stack = item.toStack(1);
            long count;
            switch (requirement.payload()) {
                case ItemProcessingRequirement.Fuel ignored -> {
                    int burn = TileEntityFurnace.getItemBurnTime(stack);
                    if (burn <= 0) continue;
                    count = Math.min(entry.getLongValue(), Math.ceilDiv(remaining, burn));
                    remaining = count > remaining / burn ? 0 : remaining - count * burn;
                    if (stack.getItem().hasContainerItem(stack)) {
                        var remainder = stack.getItem().getContainerItem(stack);
                        if (!remainder.isEmpty())
                            ResourceRequirementSystem.addChecked(returns, AEItemKey.of(remainder), Math.multiplyExact(count, remainder.getCount()));
                    }
                }
                case ItemProcessingRequirement.Tool tool -> {
                    if (!stack.isItemStackDamageable() || !tool.matches().test(item)) continue;
                    count = Math.min(remaining, entry.getLongValue());
                    remaining -= count;
                    long damage = (long) stack.getItemDamage() + tool.damage();
                    if (damage <= stack.getMaxDamage()) {
                        stack.setItemDamage((int) damage);
                        ResourceRequirementSystem.addChecked(returns, AEItemKey.of(stack), count);
                    }
                }
            }
            consumption.addTo(item, count);
            if (remaining == 0) break;
        }
        if (remaining != 0)
            return new ReservedRequirement(RecipeText.ResourcesMissing.blocked(id, Long.toString(remaining)), List.of());
        var tokens = new ObjectArrayList<ResourceReservation>();
        try {
            var result = ResourceRequirementSystem.reserve(hatches, consumption, true, true, false, id, tokens);
            if (result == ProcessResult.SUCCESS)
                result = ResourceRequirementSystem.reserve(hatches, returns, false, !returns.isEmpty(), false, id, tokens);
            return new ReservedRequirement(result, tokens);
        } catch (RuntimeException | Error failure) {
            ReservedRequirement.rollbackAfterFailure(tokens, failure);
            throw failure;
        }
    }

}
