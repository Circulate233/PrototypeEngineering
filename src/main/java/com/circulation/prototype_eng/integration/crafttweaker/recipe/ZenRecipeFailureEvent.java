package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.FailureEvent")
@SuppressWarnings("unused")
public final class ZenRecipeFailureEvent extends ZenRecipeLifecycleEvent {
    private final RecipeFailureEvent typed;

    public ZenRecipeFailureEvent(RecipeFailureEvent event) {
        super(event);
        typed = event;
    }
    @ZenGetter("cause")
    public ZenText cause() {
        return new ZenText(typed.cause());
    }
    @ZenGetter("destructRecipe")
    public boolean destructRecipe() {
        return typed.destructRecipe();
    }
}
