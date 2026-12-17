package com.circulation.prototype_eng.integration.recipeimport.tconstruct;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.tconstruct.MeltingRecipePool;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RecipeSourceOrder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.smeltery.MeltingRecipe;

import java.util.List;

public final class TConstructMeltingSource {
    private TConstructMeltingSource() {
    }

    public static List<MachineRecipe> read(ResourceLocation poolId) {
        return read(poolId, null);
    }

    public static List<MachineRecipe> read(ResourceLocation poolId, @Nullable MeltingRecipePool.OnCreate onCreate) {
        RecipeImportSupport.requireMod("tconstruct");
        var sourceRecipes = TinkerRegistry.getAllMeltingRecipies();
        return convertAll(poolId, sourceRecipes, onCreate);
    }

    static List<MachineRecipe> convertAll(ResourceLocation poolId, List<MeltingRecipe> sourceRecipes,
                                          @Nullable MeltingRecipePool.OnCreate onCreate) {
        var result = new ObjectArrayList<MachineRecipe>(sourceRecipes.size());
        for (int index = 0; index < sourceRecipes.size(); index++) {
            var source = sourceRecipes.get(index);
            RecipeBuilder recipe;
            try {
                recipe = draft(RecipeImportSupport.id(poolId, "melting/" + new RecipeSourceOrder().key(source.getClass().getName(), new RecipeSourceOrder().stacks(source.input.getInputs()), source.input.amountNeeded, source.getResult(), source.getTemperature(), source.getUsableTemperature()).fingerprint()), source);
            } catch (RuntimeException exception) {
                PrototypeEngineering.LOGGER.error("Rejected TConstruct melting recipe {} in pool {}", index, poolId, exception);
                continue;
            }
            if (onCreate == null || onCreate.create(recipe, source.getTemperature(), source.getUsableTemperature()))
                result.add(recipe.build());
        }
        return RecipeImportSupport.distinct(result);
    }

    public static MachineRecipe convert(ResourceLocation id, MeltingRecipe source) {
        return draft(id, source).build();
    }

    private static RecipeBuilder draft(ResourceLocation id, MeltingRecipe source) {
        var input = source.input;
        if (input.amountNeeded <= 0)
            throw new IllegalArgumentException("Melting input must consume a positive number of items");
        var candidates = new ObjectArrayList<AEKey>();
        var displayedInputs = input.getInputs();
        for (int candidateIndex = 0; candidateIndex < displayedInputs.size(); candidateIndex++) {
            var stack = displayedInputs.get(candidateIndex);
            if (!stack.isEmpty()) candidates.add(AEItemKey.of(stack));
        }
        if (candidates.isEmpty()) throw new IllegalArgumentException("Melting input has no displayed candidates");
        var matcher = new NamedResourceMatcher(RecipeImportSupport.id(id, "input"), (candidate, _) -> {
            if (!(candidate instanceof AEItemKey item)) return false;
            var stack = item.getReadOnlyStack().copy();
            stack.setCount(input.amountNeeded);
            return source.matches(stack);
        });
        var dynamicInput = new DynamicInputGroup(matcher, candidates.getFirst(), input.amountNeeded,
            candidates, Integer.MAX_VALUE);
        var output = RecipeImportSupport.fluid(source.getResult());
        var resources = new ResourceRequirement(List.of(), List.of(), List.of(), List.of(output), false,
            ResourceChance.ALWAYS, null, List.of(), List.of(dynamicInput));
        var recipe = new RecipeBuilder(id, Math.max(1, Math.round(source.temperature / 10F)));
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.id(id, "resources"), resources));
        return recipe;
    }

}
