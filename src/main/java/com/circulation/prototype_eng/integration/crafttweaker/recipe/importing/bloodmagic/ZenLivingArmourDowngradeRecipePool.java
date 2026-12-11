package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.LivingArmourDowngradeRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.LivingArmourDowngradeRecipePool")
public final class ZenLivingArmourDowngradeRecipePool extends ZenRecipePool {
    private ZenLivingArmourDowngradeRecipePool(LivingArmourDowngradeRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenLivingArmourDowngradeRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenLivingArmourDowngradeRecipePool create(String id, String title, String revision, @Nullable ZenLivingArmourDowngradeImportCallback callback) {
        return new ZenLivingArmourDowngradeRecipePool(new LivingArmourDowngradeRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, upgradeId, level, upgradeCost, key) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, upgradeId, level, upgradeCost, CraftTweakerMC.getIItemStack(key))), revision);
    }
}
