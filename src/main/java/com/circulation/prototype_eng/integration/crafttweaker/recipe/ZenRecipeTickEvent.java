package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.TickEvent")
@SuppressWarnings("unused")
public final class ZenRecipeTickEvent extends ZenRecipeLifecycleEvent {

    public ZenRecipeTickEvent(RecipeTickEvent event) {
        super(event);
    }
}
