package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.integration.crafttweaker.ZenControllerContext;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.OutputEvent")
@SuppressWarnings("unused")
public record ZenRecipeOutputEvent(RecipeOutputEvent value) {
    @ZenGetter("inputs")
    public ZenInputList inputs() {
        return new ZenInputList(value.inputs());
    }

    @ZenGetter("outputs")
    public ZenOutputList outputs() {
        return new ZenOutputList(value.outputs());
    }

    @ZenGetter("context")
    public ZenRecipeEventContext context() {
        return new ZenRecipeEventContext(value.process(), RecipeStage.START);
    }

    @ZenGetter("controller")
    public ZenControllerContext controller() {
        return new ZenControllerContext(value.machine());
    }
}
