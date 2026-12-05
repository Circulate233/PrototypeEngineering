package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import ae2.api.stacks.GenericStack;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.List;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.OutputList")
@SuppressWarnings("unused")
public final class ZenOutputList {
    private final List<GenericStack> values;

    ZenOutputList(List<GenericStack> values) {
        this.values = values;
    }

    @ZenGetter("size")
    public int size() {
        return values.size();
    }

    @ZenMethod
    public ZenResource get(int index) {
        var value = values.get(index);
        return new ZenResource(value.what(), value.amount());
    }

    @ZenMethod
    public void set(int index, ZenResource value) {
        values.set(index, new GenericStack(value.key(), value.amount()));
    }

    @ZenMethod
    public void insert(int index, ZenResource value) {
        values.add(index, new GenericStack(value.key(), value.amount()));
    }

    @ZenMethod
    public void add(ZenResource value) {
        insert(size(), value);
    }

    @ZenMethod
    public void remove(int index) {
        values.remove(index);
    }

    @ZenMethod
    public void clear() {
        values.clear();
    }
}
