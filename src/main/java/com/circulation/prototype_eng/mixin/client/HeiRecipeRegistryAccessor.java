package com.circulation.prototype_eng.mixin.client;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.ingredients.IngredientRegistry;
import mezz.jei.recipes.RecipeRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RecipeRegistry.class, remap = false)
public interface HeiRecipeRegistryAccessor {
    @Accessor("recipeIds")
    Object2LongMap<IRecipeWrapper> prototype_eng$recipeIds();

    @Accessor("ingredientRegistry")
    IngredientRegistry prototype_eng$ingredientRegistry();
}
