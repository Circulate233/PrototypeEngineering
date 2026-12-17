package com.circulation.prototype_eng.integration.jei;

import com.circulation.prototype_eng.api.client.jei.RecipePoolJeiRecipe;
import com.circulation.prototype_eng.mixin.client.HeiRecipeRegistryAccessor;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.config.Config;
import mezz.jei.gui.recipes.RecipesGui;
import mezz.jei.ingredients.IngredientInformation;
import mezz.jei.recipes.RecipeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HEI 4.35.1 registration and visibility checks.
 */
@SideOnly(Side.CLIENT)
final class HeiRecipeGeneration {
    private HeiRecipeGeneration() {
    }

    static boolean categoryDisabled(String uid) {
        return Config.isRecipeCategoryDisabled(uid);
    }

    /**
     * Candidates are fresh objects: failed hidden objects must never be added again.
     */
    static <R> boolean install(Access<R> access, List<R> previous, List<R> next) {
        return install(access, previous, next, () -> {});
    }

    static <R> boolean install(Access<R> access, List<R> previous, List<R> next, Runnable publish) {
        try {
            for (int index4 = 0; index4 < next.size(); index4++) {
                var recipe = next.get(index4);
                access.add(recipe);
                if (!access.confirmed(recipe, true)) {
                    hideAll(access, previous, next);
                    return false;
                }
            }
            for (int index1 = 0; index1 < previous.size(); index1++) {
                var recipe = previous.get(index1);
                access.hide(recipe);
            }
            publish.run();
            if (!access.confirmedAll(next)) {
                hideAll(access, previous, next);
                return false;
            }
            return true;
        } catch (RuntimeException | Error failure) {
            try {
                hideAll(access, previous, next);
            } catch (RuntimeException | Error cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    static <R> void hideAll(Access<R> access, List<R> previous, List<R> next) {
        var failure = hide(access, previous, null);
        failure = hide(access, next, failure);
        if (failure instanceof RuntimeException problem) throw problem;
        if (failure instanceof Error problem) throw problem;
    }

    private static <R> Throwable hide(Access<R> access, List<R> recipes, Throwable failure) {
        for (int index = 0; index < recipes.size(); index++) {
            var recipe = recipes.get(index);
            try {
                access.hide(recipe);
            } catch (RuntimeException | Error problem) {
                if (failure == null) failure = problem;
                else if (failure != problem) failure.addSuppressed(problem);
            }
        }
        return failure;
    }

    static void closeLayout(Minecraft minecraft, RecipesGui gui) {
        if (minecraft.currentScreen == gui) {
            gui.close();
        }
    }

    interface Access<R> {
        void add(R recipe);

        void hide(R recipe);

        boolean confirmed(R recipe, boolean immediateTail);

        default boolean confirmedAll(List<R> recipes) {
            for (var recipe : recipes) if (!confirmed(recipe, false)) return false;
            return true;
        }
    }

    static final class NativeAccess implements Access<RecipePoolJeiRecipe> {
        private final RecipeRegistry registry;

        NativeAccess(RecipeRegistry registry) {
            this.registry = registry;
        }

        @Override
        @SuppressWarnings("deprecation") // HEI 4.35.1 runtime wrapper/category add API.
        public void add(RecipePoolJeiRecipe recipe) {
            registry.addRecipe(recipe, recipe.page().getUid());
        }

        @Override
        public void hide(RecipePoolJeiRecipe recipe) {
            if (!categoryDisabled(recipe.page().getUid())) registry.hideRecipe(recipe, recipe.page().getUid());
        }

        @Override
        public boolean confirmed(RecipePoolJeiRecipe recipe, boolean immediateTail) {
            var ids = ((HeiRecipeRegistryAccessor) registry).prototype_eng$recipeIds();
            if (!ids.containsKey(recipe)) return false;
            return immediateTail
                ? registry.getRecipeById(ids.getLong(recipe), recipe.page()) == recipe
                : confirmedAll(List.of(recipe));
        }

        @Override
        public boolean confirmedAll(List<RecipePoolJeiRecipe> recipes) {
            var categories = new HashMap<String, List<RecipePoolJeiRecipe>>();
            var focuses = new HashMap<FocusKey, FocusCheck>();
            var nativeRegistry = (HeiRecipeRegistryAccessor) registry;
            var ids = nativeRegistry.prototype_eng$recipeIds();
            for (var recipe : recipes) {
                var category = recipe.page();
                if (!ids.containsKey(recipe) || registry.getRecipeCategory(category.getUid()) != category) return false;
                categories.computeIfAbsent(category.getUid(), _ -> new ArrayList<>()).add(recipe);
                var ingredients = registry.getIngredients(recipe);
                collectFocuses(recipe, ingredients.getInputIngredients(), IFocus.Mode.INPUT, focuses);
                collectFocuses(recipe, ingredients.getOutputIngredients(), IFocus.Mode.OUTPUT, focuses);
            }
            for (var group : categories.values()) {
                var visible = new ReferenceOpenHashSet<IRecipeWrapper>(registry.getRecipeWrappers(group.getFirst().page()));
                if (!visible.containsAll(group)) return false;
            }
            for (var entry : focuses.entrySet()) {
                var check = entry.getValue();
                var candidates = new ReferenceOpenHashSet<IRecipeWrapper>(registry.getRecipeWrappers(
                    check.recipes.getFirst().page(), registry.createFocus(entry.getKey().mode, check.ingredient)));
                if (!candidates.containsAll(check.recipes)) return false;
            }
            return true;
        }

        @SuppressWarnings({"rawtypes", "unchecked"})
        private void collectFocuses(RecipePoolJeiRecipe recipe, Map<IIngredientType, List> entries, IFocus.Mode mode,
                                    Map<FocusKey, FocusCheck> groups) {
            var ingredientRegistry = ((HeiRecipeRegistryAccessor) registry).prototype_eng$ingredientRegistry();
            for (var ingredients : entries.values()) {
                for (Object ingredient : ingredients) {
                    if (ingredient == null) continue;
                    var helper = ingredientRegistry.getIngredientHelper(ingredient);
                    var keys = new ArrayList<String>(IngredientInformation.getUniqueIdsWithWildcard(helper, ingredient));
                    var key = new FocusKey(recipe.page().getUid(), mode, keys);
                    groups.computeIfAbsent(key, _ -> new FocusCheck(ingredient, new ArrayList<>())).recipes.add(recipe);
                }
            }
        }

        private record FocusKey(String category, IFocus.Mode mode, List<String> keys) {
        }

        private record FocusCheck(Object ingredient, List<RecipePoolJeiRecipe> recipes) {
        }
    }
}
