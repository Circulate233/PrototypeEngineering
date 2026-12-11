package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.MiniFlowerRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.botania.MiniFlowerRecipePool")
public final class ZenMiniFlowerRecipePool extends ZenRecipePool {
    private ZenMiniFlowerRecipePool(MiniFlowerRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenMiniFlowerRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenMiniFlowerRecipePool create(String id, String title, String revision, @Nullable ZenMiniFlowerImportCallback callback) {
        return new ZenMiniFlowerRecipePool(new MiniFlowerRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana, catalyst, flowerId, miniFlowerId) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana, catalyst == null ? null : CraftTweakerMC.getBlockState(catalyst), flowerId, miniFlowerId)), revision);
    }
}
