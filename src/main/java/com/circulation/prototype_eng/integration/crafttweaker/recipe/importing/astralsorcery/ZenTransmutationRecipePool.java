package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.TransmutationRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.TransmutationRecipePool")
public final class ZenTransmutationRecipePool extends ZenRecipePool {
    private ZenTransmutationRecipePool(TransmutationRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenTransmutationRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenTransmutationRecipePool create(String id, String title, String revision, @Nullable ZenAstralImportCallback callback) {
        return new ZenTransmutationRecipePool(new TransmutationRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, source) -> callback.create(new ZenRecipeBuilder(recipe), source)), revision);
    }

    @ZenMethod
    public static ZenTransmutationRecipePool createWithDetails(String id, String title, String revision, ZenTransmutationImportCallback callback) {
        return new ZenTransmutationRecipePool(TransmutationRecipePool.withDetails(new ResourceLocation(id), title,
            (recipe, source, beamCost, starlight, focus, input, outputState) ->
                callback.create(new ZenRecipeBuilder(recipe), source, beamCost, starlight, focus, input.isEmpty() ? null : CraftTweakerMC.getIItemStack(input), CraftTweakerMC.getBlockState(outputState))), revision);
    }
}
