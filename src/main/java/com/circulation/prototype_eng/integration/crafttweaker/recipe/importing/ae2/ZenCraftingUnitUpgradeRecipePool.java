package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.CraftingUnitUpgradeRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CraftingUnitUpgradeRecipePool")
public final class ZenCraftingUnitUpgradeRecipePool extends ZenRecipePool {
    private ZenCraftingUnitUpgradeRecipePool(CraftingUnitUpgradeRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenCraftingUnitUpgradeRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenCraftingUnitUpgradeRecipePool create(String id, String title, String revision, @Nullable ZenCraftingUnitUpgradeImportCallback callback) {
        return new ZenCraftingUnitUpgradeRecipePool(new CraftingUnitUpgradeRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, inputState, outputState, upgrade) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, CraftTweakerMC.getBlockState(inputState), CraftTweakerMC.getBlockState(outputState), CraftTweakerMC.getIItemStack(upgrade))), revision);
    }
}
