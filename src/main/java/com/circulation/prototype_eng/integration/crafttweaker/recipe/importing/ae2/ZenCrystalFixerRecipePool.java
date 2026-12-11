package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.CrystalFixerRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CrystalFixerRecipePool")
public final class ZenCrystalFixerRecipePool extends ZenRecipePool {
    private ZenCrystalFixerRecipePool(CrystalFixerRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenCrystalFixerRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenCrystalFixerRecipePool create(String id, String title, String revision, @Nullable ZenCrystalFixerImportCallback callback) {
        return new ZenCrystalFixerRecipePool(new CrystalFixerRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, inputState, outputState, fuelAmount, successPercent, energyFe) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, CraftTweakerMC.getBlockState(inputState), CraftTweakerMC.getBlockState(outputState), fuelAmount, successPercent, energyFe)), revision);
    }
}
