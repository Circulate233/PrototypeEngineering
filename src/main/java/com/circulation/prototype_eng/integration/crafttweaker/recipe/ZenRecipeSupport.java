package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeEventHandler;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.attribute.AttributeModifier;
import com.circulation.prototype_eng.api.machine.attribute.NumericAttributeModifier;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveModifierDescriptor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

final class ZenRecipeSupport {
    private static final RequirementThreading OWNER_EVENT = RequirementThreading.onOwner(
        RequirementThreading.Step.ACQUIRE, RequirementThreading.Step.COMMIT, RequirementThreading.Step.ROLLBACK);

    private ZenRecipeSupport() {
    }

    static RecipeEventHandler event(boolean async, ZenRecipeEventCallback callback) {
        return new RecipeEventHandler() {
            @Override
            public RequirementThreading threading() {
                return async ? RequirementThreading.ASYNC : OWNER_EVENT;
            }

            @Override
            public RequirementTransaction acquire(RecipeProcess process, RecipeStage stage) {
                return callback.acquire(new ZenRecipeEventContext(process, stage)).value();
            }
        };
    }

    static ResourceLocation id(String value) {
        return new ResourceLocation(value);
    }

    static List<GenericStack> stacks(ZenResource[] values) {
        var result = new ObjectArrayList<GenericStack>(values.length);
        for (var value : values) result.add(value.stack());
        return result;
    }

    static @Nullable List<GenericStack> optionalStacks(@Nullable ZenResource[] values) {
        return values == null ? null : stacks(values);
    }

    static NumericAttributeModifier numericModifier(String id, double amount, String operation) {
        return new NumericAttributeModifier(id, amount, AttributeModifier.Operation.valueOf(operation));
    }

    static List<AEKey> keys(ZenResource[] values) {
        var result = new ObjectArrayList<AEKey>(values.length);
        for (var value : values) result.add(value.key());
        return result;
    }

    static List<RecipeRequirement<?>> requirements(ZenRequirement[] values) {
        var result = new ObjectArrayList<RecipeRequirement<?>>(values.length);
        for (var value : values) result.add(value.value());
        return result;
    }

    static List<SelectiveModifierDescriptor> modifiers(ZenSelectiveModifier[] values) {
        var result = new ObjectArrayList<SelectiveModifierDescriptor>(values.length);
        for (var value : values) result.add(value.value());
        return result;
    }
}
