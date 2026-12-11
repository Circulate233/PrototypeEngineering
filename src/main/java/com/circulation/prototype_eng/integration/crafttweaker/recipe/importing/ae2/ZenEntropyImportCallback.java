package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import org.jetbrains.annotations.Nullable;
import crafttweaker.api.block.IBlockState;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.EntropyOnCreate")
public interface ZenEntropyImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String mode, @Nullable IBlockState inputState, @Nullable IBlockState outputState, String inputFluid, String outputFluid, boolean requiresAdapter);
}
