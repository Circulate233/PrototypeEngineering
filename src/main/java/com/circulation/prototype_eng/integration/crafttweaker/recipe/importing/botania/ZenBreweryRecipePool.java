package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.BreweryRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.botania.BreweryRecipePool")
public final class ZenBreweryRecipePool extends ZenRecipePool {
    private ZenBreweryRecipePool(BreweryRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenBreweryRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenBreweryRecipePool create(String id, String title, String revision, @Nullable ZenBreweryImportCallback callback) {
        return new ZenBreweryRecipePool(new BreweryRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, brewId, baseMana, mana, container) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, brewId, baseMana, mana, CraftTweakerMC.getIItemStack(container))), revision);
    }
}
