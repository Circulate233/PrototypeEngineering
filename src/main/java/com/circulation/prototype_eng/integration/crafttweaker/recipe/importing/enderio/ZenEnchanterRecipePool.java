package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.importing.enderio.EnchanterRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.EnchanterRecipePool")
public final class ZenEnchanterRecipePool extends ZenRecipePool {
    private ZenEnchanterRecipePool(EnchanterRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenEnchanterRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenEnchanterRecipePool create(String id, String title, String revision, @Nullable ZenEnchanterOnCreate callback) {
        return new ZenEnchanterRecipePool(new EnchanterRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, details, xpLevelCost) ->
                callback.create(new ZenRecipeBuilder(recipe), new ZenEnderIoRecipeDetails(details), xpLevelCost)), revision);
    }
}
