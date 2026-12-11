package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.item.ItemStack;

final class ZenAeRecipeInputs {
    private ZenAeRecipeInputs() {
    }

    static IItemStack[] stacks(ItemStack[] source) {
        var result = new IItemStack[source.length];
        for (int i = 0; i < source.length; i++) result[i] = CraftTweakerMC.getIItemStack(source[i]);
        return result;
    }
}
