package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.PureDaisyRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.botania.PureDaisyRecipePool")
public final class ZenPureDaisyRecipePool extends ZenRecipePool {
    private ZenPureDaisyRecipePool(PureDaisyRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenPureDaisyRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenPureDaisyRecipePool create(String id, String title, String revision, @Nullable ZenPureDaisyImportCallback callback) {
        return new ZenPureDaisyRecipePool(new PureDaisyRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, durationTicks, inputOre, inputState, outputState, requiresAdapter) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, durationTicks, inputOre, inputState == null ? null : CraftTweakerMC.getBlockState(inputState), CraftTweakerMC.getBlockState(outputState), requiresAdapter)), revision);
    }
}
