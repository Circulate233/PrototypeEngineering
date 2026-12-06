package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.event.RecipeFinishEvent;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.FinishEvent")
@SuppressWarnings("unused")
public final class ZenRecipeFinishEvent extends ZenRecipeLifecycleEvent {

    public ZenRecipeFinishEvent(RecipeFinishEvent event) {
        super(event);
    }
}
