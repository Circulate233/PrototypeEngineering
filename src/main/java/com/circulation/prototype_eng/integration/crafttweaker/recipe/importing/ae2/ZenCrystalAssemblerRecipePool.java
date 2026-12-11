package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.CrystalAssemblerRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CrystalAssemblerRecipePool")
public final class ZenCrystalAssemblerRecipePool extends ZenRecipePool {
    private ZenCrystalAssemblerRecipePool(CrystalAssemblerRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenCrystalAssemblerRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenCrystalAssemblerRecipePool create(String id, String title, String revision, @Nullable ZenCrystalAssemblerImportCallback callback) {
        return new ZenCrystalAssemblerRecipePool(new CrystalAssemblerRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, fluidId, fluidAmount, itemAmounts, energyFePerTick) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, fluidId, fluidAmount, itemAmounts, energyFePerTick)), revision);
    }
}
