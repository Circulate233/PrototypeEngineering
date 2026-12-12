package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.event.RecipeCheckEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFinishEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeStartEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import crafttweaker.annotations.ZenRegister;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.Builder")
public record ZenRecipeBuilder(RecipeBuilder value) {

    @ZenMethod
    public static ZenRecipeBuilder create(String id, int durationTicks) {
        return new ZenRecipeBuilder(new RecipeBuilder(ZenRecipeSupport.id(id), durationTicks));
    }

    @ZenMethod
    public static ZenRecipeBuilder from(ZenRecipe recipe) {
        return new ZenRecipeBuilder(RecipeBuilder.from(recipe.recipe()));
    }

    @ZenGetter("id")
    public String id() {
        return value.id().toString();
    }

    @ZenGetter("duration")
    public int duration() {
        return value.durationTicks();
    }

    @ZenGetter("requirements")
    public ZenRequirement[] requirements() {
        var requirements = value.requirements();
        var result = new ZenRequirement[requirements.size()];
        for (int i = 0; i < result.length; i++) result[i] = new ZenRequirement(requirements.get(i));
        return result;
    }

    @ZenMethod
    public ZenRecipeBuilder durationTicks(int ticks) {
        value.durationTicks(ticks);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder setRequirements(ZenRequirement[] requirements) {
        value.requirements(ZenRecipeSupport.requirements(requirements));
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder addRequirement(ZenRequirement requirement) {
        value.addRequirement(requirement.value());
        return this;
    }

    @ZenMethod
    public ZenRequirement requirement(String id) {
        return new ZenRequirement(value.requirement(ZenRecipeSupport.id(id)));
    }

    @ZenMethod
    public ZenRequirement resources(String id) {
        var requirementId = ZenRecipeSupport.id(id);
        value.resources(requirementId);
        return new ZenRequirement(value.requirement(requirementId));
    }

    @ZenMethod
    public ZenRequirement energy(String id) {
        var requirementId = ZenRecipeSupport.id(id);
        value.energy(requirementId);
        return new ZenRequirement(value.requirement(requirementId));
    }

    @ZenMethod
    public ZenRecipeBuilder replaceRequirement(ZenRequirement requirement) {
        value.replaceRequirement(requirement.value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder removeRequirement(String id) {
        value.removeRequirement(ZenRecipeSupport.id(id));
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder addInput(String id, ZenResource input) {
        value.addInput(ZenRecipeSupport.id(id), input.stack());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder addOutput(String id, ZenResource output) {
        value.addOutput(ZenRecipeSupport.id(id), output.stack());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder addInputPerTick(String id, ZenResource input) {
        value.addInputPerTick(ZenRecipeSupport.id(id), input.stack());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder addOutputPerTick(String id, ZenResource output) {
        value.addOutputPerTick(ZenRecipeSupport.id(id), output.stack());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder removeInput(String id, int index) {
        value.removeInput(ZenRecipeSupport.id(id), index);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder removeOutput(String id, int index) {
        value.removeOutput(ZenRecipeSupport.id(id), index);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder removeInputPerTick(String id, int index) {
        value.removeInputPerTick(ZenRecipeSupport.id(id), index);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder removeOutputPerTick(String id, int index) {
        value.removeOutputPerTick(ZenRecipeSupport.id(id), index);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder clearInputs(String id) {
        value.clearInputs(ZenRecipeSupport.id(id));
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder clearInputs() {
        value.clearInputs();
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder clearOutputs(String id) {
        value.clearOutputs(ZenRecipeSupport.id(id));
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder clearOutputs() {
        value.clearOutputs();
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder energy(String id, long input, long inputPerTick, long outputPerTick, long output) {
        value.energy(ZenRecipeSupport.id(id), input, inputPerTick, outputPerTick, output);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder groups(String[] groups) {
        var ids = new ObjectArrayList<ResourceLocation>(groups.length);
        for (var group : groups) ids.add(ZenRecipeSupport.id(group));
        value.recipeGroups(ids);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder maxThreads(int maxThreads) {
        value.maxConcurrentThreads(maxThreads);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder parallelism(ZenParallelismSelection selection) {
        value.parallelismSelection(selection.value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder randomInput(String id, ZenResource resource, long minimum, long maximum) {
        value.randomInput(ZenRecipeSupport.id(id), resource.key(), minimum, maximum);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder randomOutput(String id, ZenResource resource, long minimum, long maximum) {
        value.randomOutput(ZenRecipeSupport.id(id), resource.key(), minimum, maximum);
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onResults(ZenResultCallback callback) {
        return onResults(false, callback);
    }

    @ZenMethod
    public ZenRecipeBuilder onResults(boolean async, ZenResultCallback callback) {
        value.onResults(CallbackThread.fromAsync(async), (process, inputs, outputs) -> callback.prepare(new ZenRecipeEventContext(process, RecipeStage.START),
            new ZenInputList(inputs), new ZenOutputList(outputs)));
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeOutputs(ZenRecipeOutputHandler handler) {
        return onRecipeOutputs(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeOutputs(boolean async, ZenRecipeOutputHandler handler) {
        value.onEvent(RecipeOutputEvent.class, CallbackThread.fromAsync(async),
            event -> handler.handle(new ZenRecipeOutputEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePreCheck(ZenRecipeCheckHandler handler) {
        return onRecipePreCheck(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePreCheck(boolean async, ZenRecipeCheckHandler handler) {
        value.onEvent(RecipeCheckEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.PRE) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeCheckEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePostCheck(ZenRecipeCheckHandler handler) {
        return onRecipePostCheck(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePostCheck(boolean async, ZenRecipeCheckHandler handler) {
        value.onEvent(RecipeCheckEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.POST) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeCheckEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePreTick(ZenRecipeTickHandler handler) {
        return onRecipePreTick(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePreTick(boolean async, ZenRecipeTickHandler handler) {
        value.onEvent(RecipeTickEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.PRE) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeTickEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePostTick(ZenRecipeTickHandler handler) {
        return onRecipePostTick(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipePostTick(boolean async, ZenRecipeTickHandler handler) {
        value.onEvent(RecipeTickEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.POST) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeTickEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeCheck(ZenRecipeCheckHandler handler) {
        return onRecipeCheck(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeCheck(boolean async, ZenRecipeCheckHandler handler) {
        value.onEvent(RecipeCheckEvent.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenRecipeCheckEvent(event)).value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeStart(ZenRecipeStartHandler handler) {
        return onRecipeStart(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeStart(boolean async, ZenRecipeStartHandler handler) {
        value.onEvent(RecipeStartEvent.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenRecipeStartEvent(event)).value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeTick(ZenRecipeTickHandler handler) {
        return onRecipeTick(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeTick(boolean async, ZenRecipeTickHandler handler) {
        value.onEvent(RecipeTickEvent.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenRecipeTickEvent(event)).value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeFinish(ZenRecipeFinishHandler handler) {
        return onRecipeFinish(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeFinish(boolean async, ZenRecipeFinishHandler handler) {
        value.onEvent(RecipeFinishEvent.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenRecipeFinishEvent(event)).value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeFailure(ZenRecipeFailureHandler handler) {
        return onRecipeFailure(false, handler);
    }

    @ZenMethod
    public ZenRecipeBuilder onRecipeFailure(boolean async, ZenRecipeFailureHandler handler) {
        value.onEvent(RecipeFailureEvent.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenRecipeFailureEvent(event)).value());
        return this;
    }

    @ZenMethod
    public ZenRecipeBuilder event(String id, String stage, ZenRecipeEventCallback callback) {
        return event(id, stage, true, callback);
    }

    @ZenMethod
    public ZenRecipeBuilder event(String id, String stage, boolean async, ZenRecipeEventCallback callback) {
        value.event(ZenRecipeSupport.id(id), RecipeStage.valueOf(stage), ZenRecipeSupport.event(async, callback));
        return this;
    }

    @ZenMethod
    public ZenRecipe build(String revision) {
        return new ZenRecipe(value.build(), revision);
    }
}
