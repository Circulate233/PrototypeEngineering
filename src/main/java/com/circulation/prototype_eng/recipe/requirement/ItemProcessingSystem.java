package com.circulation.prototype_eng.recipe.requirement;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey2LongMap;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.ItemProcessingRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.localization.RecipeText;
import com.circulation.prototype_eng.util.AEKeyLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.tileentity.TileEntityFurnace;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

public final class ItemProcessingSystem implements RecipeRequirementSystem<ItemProcessingRequirement> {
    private static final Predicate<AEItemKey> ANY_ITEM = _ -> true;

    @Override
    public @Nullable Object crossRecipeTickIo(ItemProcessingRequirement payload) {
        return null;
    }

    @Override
    public RequirementTransaction start(RecipeProcess process, RecipeRequirement<ItemProcessingRequirement> requirement) {
        var hatches = process.hatches().resources();
        var stock = new AEKeyLinkedOpenHashMap(6);
        var payload = requirement.payload();
        var filter = payload instanceof ItemProcessingRequirement.Tool tool && tool.thread() == CallbackThread.ASYNC
            ? tool.matches() : ANY_ITEM;
        ResourceInputResolver.collectAvailable(hatches, new ReferenceOpenHashSet<>(hatches.size()), stock, filter);
        int parallelism = RecipeParallelism.effective(process);
        String id = requirement.id().toString();
        long demand = switch (payload) {
            case ItemProcessingRequirement.Fuel fuel -> Math.multiplyExact(fuel.burnTicks(), parallelism);
            case ItemProcessingRequirement.Tool ignored -> parallelism;
        };
        if (stock.isEmpty())
            return new ReservedRequirement(RecipeText.ResourcesMissing.blocked(id, Long.toString(demand)), List.of());
        var consumption = new AEKey2LongMap.OpenHashMap();
        var returns = new AEKey2LongMap.OpenHashMap();
        long missing = RecipeOwnerCalls.call(() -> selectItems(payload, demand, stock, consumption, returns));
        if (missing != 0)
            return new ReservedRequirement(RecipeText.ResourcesMissing.blocked(id, Long.toString(missing)), List.of());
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

    private static long selectItems(ItemProcessingRequirement payload, long remaining, AEKeyLinkedOpenHashMap stock,
                                    AEKey2LongMap consumption, AEKey2LongMap returns) {
        // Later item callbacks must only run if the preceding items did not satisfy the demand.
        var entries = stock.object2LongEntrySet().fastIterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            var item = (AEItemKey) entry.getKey();
            var stack = item.toStack(1);
            long count;
            switch (payload) {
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
                    if (!stack.isItemStackDamageable() || tool.thread() == CallbackThread.OWNER && !tool.matches().test(item)) continue;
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
            if (remaining == 0) return 0;
        }
        return remaining;
    }
}
