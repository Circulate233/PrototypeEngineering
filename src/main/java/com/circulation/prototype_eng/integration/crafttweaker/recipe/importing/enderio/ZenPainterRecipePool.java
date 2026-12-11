package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.importing.enderio.PainterRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.PainterRecipePool")
public final class ZenPainterRecipePool extends ZenRecipePool {
    private ZenPainterRecipePool(PainterRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenPainterRecipePool create(String id, String title, String revision, IItemStack paint) {
        return create(id, title, revision, paint, null);
    }

    @ZenMethod
    public static ZenPainterRecipePool create(String id, String title, String revision, IItemStack paint, @Nullable ZenEnderIoOnCreate callback) {
        return new ZenPainterRecipePool(new PainterRecipePool(new ResourceLocation(id), title, CraftTweakerMC.getItemStack(paint),
            callback == null ? null : (recipe, details) ->
                callback.create(new ZenRecipeBuilder(recipe), new ZenEnderIoRecipeDetails(details))), revision);
    }
}
