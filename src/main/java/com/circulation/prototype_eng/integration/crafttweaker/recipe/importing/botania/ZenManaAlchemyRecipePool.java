package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.ManaAlchemyRecipePool;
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
@ZenClass("mods.prototype_eng.recipe.importing.botania.ManaAlchemyRecipePool")
public final class ZenManaAlchemyRecipePool extends ZenRecipePool {
    private ZenManaAlchemyRecipePool(ManaAlchemyRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenManaAlchemyRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenManaAlchemyRecipePool create(String id, String title, String revision, @Nullable ZenManaAlchemyImportCallback callback) {
        return new ZenManaAlchemyRecipePool(new ManaAlchemyRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana, catalyst) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana, catalyst == null ? null : CraftTweakerMC.getBlockState(catalyst))), revision);
    }
}
