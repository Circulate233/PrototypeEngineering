package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.importing.enderio.SagMillRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.SagMillRecipePool")
public final class ZenSagMillRecipePool extends ZenRecipePool {
    private ZenSagMillRecipePool(SagMillRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenSagMillRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenSagMillRecipePool create(String id, String title, String revision, @Nullable ZenEnderIoOnCreate callback) {
        return new ZenSagMillRecipePool(new SagMillRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, details) ->
                callback.create(new ZenRecipeBuilder(recipe), new ZenEnderIoRecipeDetails(details))), revision);
    }
}
