package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import ae2.api.stacks.GenericStack;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.List;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.InputList")
@SuppressWarnings("unused")
public final class ZenInputList {
    private final List<GenericStack> values;

    ZenInputList(List<GenericStack> immutableInputs) {
        values = immutableInputs;
    }

    @ZenGetter("size")
    public int size() {
        return values.size();
    }

    @ZenMethod
    public ZenResource get(int index) {
        var stack = values.get(index);
        return new ZenResource(stack.what(), stack.amount());
    }
}
