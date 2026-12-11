package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.block.IBlockState;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.MiniFlowerOnCreate")
public interface ZenMiniFlowerImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, int mana, @Nullable IBlockState catalyst, String flowerId, String miniFlowerId);
}
