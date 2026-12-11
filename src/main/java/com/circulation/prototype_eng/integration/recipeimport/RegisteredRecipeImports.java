package com.circulation.prototype_eng.integration.recipeimport;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.google.common.hash.Hashing;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class RegisteredRecipeImports {
    private RegisteredRecipeImports() {
    }

    public static String stackKey(ItemStack stack) {
        return stack.writeToNBT(new NBTTagCompound()).toString();
    }

    public static <T> List<MachineRecipe> read(String modId, ResourceLocation pool, String kind, Iterable<T> sources,
                                              Function<T, String> signature, BiFunction<ResourceLocation, T, RecipeBuilder> draft,
                                              @Nullable Creation<T> callback) {
        var ordered = new ObjectArrayList<Source<T>>();
        for (var source : sources) {
            try {
                ordered.add(new Source<>(signature.apply(source), source));
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Invalid {} {} source in pool {}", modId, kind, pool, failure);
            }
        }
        ordered.sort(Comparator.comparing(Source::signature));
        var counts = new Object2IntOpenHashMap<String>();
        var recipes = new ObjectArrayList<MachineRecipe>(ordered.size());
        for (var entry : ordered) {
            String fingerprint = Hashing.sha256().hashUnencodedChars(entry.signature()).toString();
            int duplicate = counts.addTo(fingerprint, 1);
            String sourceId = kind + "/" + fingerprint + (duplicate == 0 ? "" : "/" + duplicate);
            RecipeBuilder recipe;
            try {
                recipe = draft.apply(RecipeImportSupport.id(pool, sourceId), entry.recipe());
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Rejected {} {} in pool {}", modId, sourceId, pool, failure);
                continue;
            }
            if (recipe != null && (callback == null || callback.create(recipe, modId + ":" + sourceId, entry.recipe())))
                recipes.add(recipe.build());
        }
        return recipes;
    }

    @FunctionalInterface
    public interface Creation<T> {
        boolean create(RecipeBuilder recipe, String sourceId, T nativeRecipe);
    }

    private record Source<T>(String signature, T recipe) {
    }
}
