package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.ChargerRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.ChargerRecipePool")
public final class ZenChargerRecipePool extends ZenRecipePool {
    private ZenChargerRecipePool(ChargerRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenChargerRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenChargerRecipePool create(String id, String title, String revision, @Nullable ZenChargerImportCallback callback) {
        return new ZenChargerRecipePool(new ChargerRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, energyFe, input) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, energyFe, ZenAeRecipeInputs.stacks(input))), revision);
    }
}
