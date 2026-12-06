package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.event.RecipeStartEvent;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.StartEvent")
@SuppressWarnings("unused")
public final class ZenRecipeStartEvent extends ZenRecipeLifecycleEvent {

    public ZenRecipeStartEvent(RecipeStartEvent event) {
        super(event);
    }
}
