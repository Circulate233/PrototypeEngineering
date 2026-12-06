package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.Result")
@SuppressWarnings("unused")
public record ZenProcessResult(ProcessResult value) {
    @ZenMethod
    public static ZenProcessResult success() {
        return new ZenProcessResult(ProcessResult.SUCCESS);
    }

    @ZenMethod
    public static ZenProcessResult blocked(ZenText reason) {
        return new ZenProcessResult(new ProcessResult.Blocked(reason.value()));
    }

    @ZenMethod
    public static ZenProcessResult failure(boolean destructRecipe, ZenText reason) {
        return new ZenProcessResult(destructRecipe ? new ProcessResult.Failure(reason.value()) : new ProcessResult.Blocked(reason.value(), true));
    }

    @ZenMethod
    public static ZenProcessResult blocked(String reason) {
        return blocked(ZenText.literal(reason));
    }

    @ZenMethod
    public static ZenProcessResult failure(boolean destructRecipe, String reason) {
        return failure(destructRecipe, ZenText.literal(reason));
    }

    @ZenGetter("successful")
    public boolean successful() {
        return value == ProcessResult.SUCCESS;
    }

    @ZenGetter("blocked")
    public boolean blocked() {
        return value instanceof ProcessResult.Blocked;
    }

    @ZenGetter("failed")
    public boolean failed() {
        return value.failed();
    }

    @ZenGetter("destructRecipe")
    public boolean destructRecipe() {
        return value instanceof ProcessResult.Failure;
    }

    @ZenGetter("message")
    public ZenText message() {
        return new ZenText(value.message());
    }
}
