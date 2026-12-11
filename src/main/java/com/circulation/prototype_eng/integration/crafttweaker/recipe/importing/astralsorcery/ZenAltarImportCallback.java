package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IItemStack;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.AltarOnCreate")
public interface ZenAltarImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String tier, int starlight, boolean nighttime, @Nullable String focus, @Nullable String upgradeTo, @Nullable IItemStack preview, boolean requiresAdapter);
}
