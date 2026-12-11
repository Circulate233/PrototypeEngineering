package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.event.RecipeCheckEvent;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenSetter;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.CheckEvent")
@SuppressWarnings("unused")
public final class ZenRecipeCheckEvent extends ZenRecipeLifecycleEvent {
    private final RecipeCheckEvent typed;

    public ZenRecipeCheckEvent(RecipeCheckEvent event) {
        super(event);
        typed = event;
    }

    @ZenSetter("parallelism")
    public void parallelism(int value) {
        typed.setParallelism(value);
    }
}
