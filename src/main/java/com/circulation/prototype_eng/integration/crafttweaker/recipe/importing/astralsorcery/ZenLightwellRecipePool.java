package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.LightwellRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.LightwellRecipePool")
public final class ZenLightwellRecipePool extends ZenRecipePool {
    private ZenLightwellRecipePool(LightwellRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenLightwellRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenLightwellRecipePool create(String id, String title, String revision, @Nullable ZenLightwellImportCallback callback) {
        return new ZenLightwellRecipePool(new LightwellRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, source, catalyst, fluid, productionMultiplier, shatterMultiplier, color) ->
                callback.create(new ZenRecipeBuilder(recipe), source, CraftTweakerMC.getIItemStack(catalyst), CraftTweakerMC.getILiquidStack(fluid), productionMultiplier, shatterMultiplier, color)), revision);
    }

}
