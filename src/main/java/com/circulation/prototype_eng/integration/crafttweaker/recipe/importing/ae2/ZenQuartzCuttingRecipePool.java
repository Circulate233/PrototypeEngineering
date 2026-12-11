package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.QuartzCuttingRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.QuartzCuttingRecipePool")
public final class ZenQuartzCuttingRecipePool extends ZenRecipePool {
    private ZenQuartzCuttingRecipePool(QuartzCuttingRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenQuartzCuttingRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenQuartzCuttingRecipePool create(String id, String title, String revision, @Nullable ZenQuartzCuttingImportCallback callback) {
        return new ZenQuartzCuttingRecipePool(new QuartzCuttingRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, ingredientCount, output) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, ingredientCount, CraftTweakerMC.getIItemStack(output))), revision);
    }
}
