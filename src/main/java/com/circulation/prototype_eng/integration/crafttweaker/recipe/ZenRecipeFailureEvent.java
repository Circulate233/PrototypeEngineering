package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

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

    @ZenGetter("canChangeProgress")
    public boolean canChangeProgress() {
        return typed.canChangeProgress();
    }

    @ZenGetter("progress")
    public double progress() {
        return typed.progress();
    }

    @ZenGetter("retryProgress")
    public double retryProgress() {
        return typed.retryProgress();
    }

    @ZenMethod
    public void resetProgress() {
        typed.resetProgress();
    }

    @ZenMethod
    public void regressProgress(double amount) {
        typed.regressProgress(amount);
    }

    @ZenMethod
    public void setRetryProgress(double target) {
        typed.setRetryProgress(target);
    }
}
