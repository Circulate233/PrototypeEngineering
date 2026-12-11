package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.block.IBlockState;
import crafttweaker.api.item.IItemStack;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.TransmutationOnCreate")
public interface ZenTransmutationImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, double beamCost, int starlight, @Nullable String focus, @Nullable IItemStack input, IBlockState outputState);
}
