package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.integration.crafttweaker.ZenControllerContext;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.LifecycleEvent")
@SuppressWarnings("unused")
public class ZenRecipeLifecycleEvent {
    protected final RecipeEvent event;

    public ZenRecipeLifecycleEvent(RecipeEvent event) {
        this.event = event;
    }

    @ZenGetter("result")
    public ZenProcessResult result() {
        return new ZenProcessResult(event.result());
    }

    @ZenGetter("context")
    public ZenRecipeEventContext context() {
        return new ZenRecipeEventContext(event.process(), event.stage());
    }

    @ZenGetter("controller")
    public ZenControllerContext controller() {
        return new ZenControllerContext(event.machine());
    }

    @ZenGetter("inputs")
    public ZenInputList inputs() {
        return new ZenInputList(event.inputs());
    }

    @ZenGetter("outputs")
    public ZenInputList outputs() {
        return new ZenInputList(event.outputs());
    }

    @ZenGetter("phase")
    public String phase() {
        return event.phase().name();
    }

    @ZenGetter("probing")
    public boolean probing() {
        return event.probing();
    }

    @ZenGetter("parallelism")
    public int parallelism() {
        return event.parallelism();
    }

    @ZenGetter("recipeId")
    public String recipeId() {
        return event.process().recipe().id().toString();
    }

    @ZenMethod
    public void transaction(ZenRecipeEventTransaction transaction) {
        event.addTransaction(transaction.value());
    }

    @ZenMethod
    public void transaction(boolean async, ZenRecipeEventTransaction transaction) {
        event.addTransaction(CallbackThread.fromAsync(async), transaction.value());
    }

}
