package com.circulation.prototype_eng.integration.recipeimport.enderio;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoOnCreate;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoRecipeDetails;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import crazypants.enderio.base.capacitor.DefaultCapacitorData;
import crazypants.enderio.base.recipe.IMachineRecipe;
import crazypants.enderio.base.recipe.MachineRecipeRegistry;
import crazypants.enderio.base.recipe.RecipeLevel;
import crazypants.enderio.machines.capacitor.CapacitorKey;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

final class EnderIoImports {
    static final String MOD_ID = "enderio";

    private EnderIoImports() {
    }

    static void require() {
        RecipeImportSupport.requireMod(MOD_ID);
        RecipeImportSupport.requireMod("enderiomachines");
    }

    static Collection<? extends IMachineRecipe> registered(String machine) {
        return MachineRecipeRegistry.instance.getRecipesForMachine(machine).values();
    }

    static int rate(CapacitorKey key) {
        return key.get(DefaultCapacitorData.BASIC_CAPACITOR);
    }

    static RecipeBuilder powered(ResourceLocation id, int energy, int rate) {
        var recipe = new RecipeBuilder(id, RecipeImportSupport.duration((double) energy / rate));
        RecipeImportSupport.energyTotal(recipe, energy);
        return recipe;
    }

    static EnderIoRecipeDetails details(String sourceId, RecipeLevel tier, int energy, String variant) {
        return new EnderIoRecipeDetails(sourceId, tier.name().toLowerCase(Locale.ROOT), energy, 0, variant, 0);
    }

    static void add(List<MachineRecipe> result, RecipeBuilder recipe, EnderIoRecipeDetails details, @Nullable EnderIoOnCreate callback) {
        if (callback == null || callback.create(recipe, details)) result.add(recipe.build());
    }

    static DynamicInputGroup itemGroup(RecipeBuilder recipe, String name, Iterable<ItemStack> examples,
                                       Predicate<ItemStack> accepts, int amount) {
        var keys = new ObjectLinkedOpenHashSet<AEKey>();
        for (var stack : examples) {
            var key = AEItemKey.of(stack);
            if (key != null) keys.add(key);
        }
        var matcher = new NamedResourceMatcher(RecipeImportSupport.id(recipe.id(), name),
            (key, _) -> key instanceof AEItemKey item && accepts.test(item.toStack(1)));
        return new DynamicInputGroup(matcher, keys.getFirst(), amount, new ObjectArrayList<>(keys), Integer.MAX_VALUE);
    }

    static void resources(RecipeBuilder recipe, List<GenericStack> fixed, List<DynamicInputGroup> groups, List<GenericStack> outputs) {
        if (groups.isEmpty()) {
            RecipeImportSupport.resources(recipe, fixed, outputs, List.of());
            return;
        }
        requirement(recipe, "resources", new ResourceRequirement(fixed, List.of(), List.of(), outputs,
            false, ResourceChance.ALWAYS, null, List.of(), groups));
    }

    static void requirement(RecipeBuilder recipe, String name, ResourceRequirement resources) {
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, name), resources));
    }

    static void presence(RecipeBuilder recipe, List<GenericStack> fixed, List<DynamicInputGroup> groups) {
        var resources = new ResourceRequirement(fixed, List.of(), List.of(), List.of(), false, ResourceChance.ALWAYS, null, List.of(), groups);
        recipe.addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(RecipeImportSupport.requirementId(recipe, "tool"),
            new ResourcePresenceRequirement(resources)));
    }
}
