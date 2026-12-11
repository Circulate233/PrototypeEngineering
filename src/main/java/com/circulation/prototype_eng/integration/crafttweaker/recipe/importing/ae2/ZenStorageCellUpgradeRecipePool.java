package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.StorageCellUpgradeRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.ae2.StorageCellUpgradeRecipePool")
public final class ZenStorageCellUpgradeRecipePool extends ZenRecipePool {
    private ZenStorageCellUpgradeRecipePool(StorageCellUpgradeRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenStorageCellUpgradeRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenStorageCellUpgradeRecipePool create(String id, String title, String revision, @Nullable ZenStorageCellUpgradeImportCallback callback) {
        return new ZenStorageCellUpgradeRecipePool(new StorageCellUpgradeRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, inputCell, inputComponent, outputCell, returnedComponent) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, CraftTweakerMC.getIItemStack(inputCell), CraftTweakerMC.getIItemStack(inputComponent), CraftTweakerMC.getIItemStack(outputCell), CraftTweakerMC.getIItemStack(returnedComponent))), revision);
    }
}
