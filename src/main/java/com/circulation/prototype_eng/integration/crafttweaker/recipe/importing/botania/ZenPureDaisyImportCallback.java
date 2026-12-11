package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.block.IBlockState;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.PureDaisyOnCreate")
public interface ZenPureDaisyImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, int durationTicks, String inputOre, @Nullable IBlockState inputState, IBlockState outputState, boolean requiresAdapter);
}
