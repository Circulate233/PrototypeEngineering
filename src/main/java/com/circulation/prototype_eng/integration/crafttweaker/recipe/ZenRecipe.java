package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import com.circulation.prototype_eng.api.data.DataComponents;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeParallelismSelection;
import crafttweaker.annotations.ZenRegister;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.List;

/**
 * A concrete recipe/revision binding. Later name declarations never modify this recipe.
 */
@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.Recipe")
public final class ZenRecipe {
    private final RecipeRegistry.Definition definition;
    private final RecipeProcessNbt codec;

    public ZenRecipe(MachineRecipe recipe, String revision) {
        this(RecipeProcessNbt.builder(recipe, revision)
                             .component(DataComponents.PROCESS, DataComponents.PROCESS_CODEC).build());
    }

    /**
     * Addons supply the complete frozen codec, including their components, overlays and validators.
     */
    public ZenRecipe(RecipeProcessNbt codec) {
        this.codec = codec;
        definition = new RecipeRegistry.Definition(codec.recipe(), codec.revision());
    }

    @ZenMethod
    public static ZenRecipe create(String id, String revision, int durationTicks, ZenRequirement[] requirements) {
        return new ZenRecipe(new MachineRecipe(ZenRecipeSupport.id(id), durationTicks, ZenRecipeSupport.requirements(requirements)), revision);
    }

    @ZenMethod
    public static ZenRecipe create(String id, String revision, int durationTicks, ZenRequirement[] requirements, boolean loadJEI) {
        return new ZenRecipe(new MachineRecipe(ZenRecipeSupport.id(id), durationTicks,
            ZenRecipeSupport.requirements(requirements), loadJEI), revision);
    }

    @ZenMethod
    public static ZenRecipe withGroups(String id, String revision, int durationTicks, ZenRequirement[] requirements,
                                       String[] groups, int maxConcurrentThreads) {
        return withSelection(id, revision, durationTicks, requirements, groups, maxConcurrentThreads,
            new ZenParallelismSelection(RecipeParallelismSelection.NONE));
    }

    @ZenMethod
    public static ZenRecipe withSelection(String id, String revision, int durationTicks, ZenRequirement[] requirements,
                                          String[] groups, int maxConcurrentThreads, ZenParallelismSelection selection) {
        return withSelection(id, revision, durationTicks, requirements, groups, maxConcurrentThreads, selection, true);
    }

    @ZenMethod
    public static ZenRecipe withGroups(String id, String revision, int durationTicks, ZenRequirement[] requirements,
                                       String[] groups, int maxConcurrentThreads, boolean loadJEI) {
        return withSelection(id, revision, durationTicks, requirements, groups, maxConcurrentThreads,
            new ZenParallelismSelection(RecipeParallelismSelection.NONE), loadJEI);
    }

    @ZenMethod
    public static ZenRecipe withSelection(String id, String revision, int durationTicks, ZenRequirement[] requirements,
                                          String[] groups, int maxConcurrentThreads, ZenParallelismSelection selection, boolean loadJEI) {
        var ids = new ObjectArrayList<ResourceLocation>(groups.length);
        for (var group : groups) ids.add(ZenRecipeSupport.id(group));
        return new ZenRecipe(new MachineRecipe(ZenRecipeSupport.id(id), durationTicks, ZenRecipeSupport.requirements(requirements),
            ids, maxConcurrentThreads, selection.value(), List.of(), List.of(), loadJEI), revision);
    }

    @ZenGetter("id")
    public String id() {
        return recipe().id().toString();
    }

    @ZenGetter("revision")
    public String revision() {
        return definition.revision();
    }

    public MachineRecipe recipe() {
        return definition.recipe();
    }

    public RecipeRegistry.Definition definition() {
        return definition;
    }

    public RecipeProcessNbt codec() {
        return codec;
    }
}
