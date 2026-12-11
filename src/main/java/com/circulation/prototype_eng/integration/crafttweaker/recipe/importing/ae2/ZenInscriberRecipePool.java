package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.InscriberRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.InscriberRecipePool")
public final class ZenInscriberRecipePool extends ZenRecipePool {
    private ZenInscriberRecipePool(InscriberRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenInscriberRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenInscriberRecipePool create(String id, String title, String revision, @Nullable ZenInscriberImportCallback callback) {
        return new ZenInscriberRecipePool(new InscriberRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mode, energyFePerTick, top, middle, bottom) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mode, energyFePerTick, ZenAeRecipeInputs.stacks(top), ZenAeRecipeInputs.stacks(middle), ZenAeRecipeInputs.stacks(bottom))), revision);
    }
}
