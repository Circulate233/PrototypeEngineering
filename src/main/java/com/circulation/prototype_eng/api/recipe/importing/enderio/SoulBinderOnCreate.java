package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.RecipeBuilder;

@FunctionalInterface
public interface SoulBinderOnCreate {
    boolean create(RecipeBuilder recipe, EnderIoRecipeDetails details, int xpPointCost);
}
