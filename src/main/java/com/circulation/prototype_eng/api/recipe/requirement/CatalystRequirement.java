package com.circulation.prototype_eng.api.recipe.requirement;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveModifierDescriptor;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.util.ResourceLocation;

import java.util.List;
import java.util.Objects;

/**
 * An optional START input. One quantity activates the modifiers for the entire process.
 */
public record CatalystRequirement(List<GenericStack> candidates, double consumptionPercent,
                                  List<SelectiveModifierDescriptor> modifiers, List<String> tooltips) {
    public CatalystRequirement {
        candidates = List.copyOf(candidates);
        if (candidates.isEmpty()) throw new IllegalArgumentException("At least one catalyst candidate is required");
        for (int index = 0; index < candidates.size(); index++) {
            var candidate = candidates.get(index);
            Objects.requireNonNull(candidate.what(), "Catalyst key");
            if (candidate.amount() <= 0) throw new IllegalArgumentException("Catalyst quantity must be positive");
        }
        if (!Double.isFinite(consumptionPercent) || consumptionPercent < 0 || consumptionPercent > 100) {
            throw new IllegalArgumentException("Catalyst consumption percentage must be between 0 and 100");
        }
        modifiers = List.copyOf(modifiers);
        tooltips = List.copyOf(tooltips);
        var ids = new ObjectOpenHashSet<ResourceLocation>(modifiers.size());
        for (int index = 0; index < modifiers.size(); index++) {
            var id = modifiers.get(index).id();
            if (!ids.add(id)) throw new IllegalArgumentException("Duplicate catalyst modifier id " + id);
        }
    }

    public CatalystRequirement(GenericStack input, double consumptionPercent,
                               List<SelectiveModifierDescriptor> modifiers, List<String> tooltips) {
        this(List.of(input), consumptionPercent, modifiers, tooltips);
    }

    public static RecipeRequirement<CatalystRequirement> of(ResourceLocation id, GenericStack input,
                                                            double consumptionPercent,
                                                            List<SelectiveModifierDescriptor> modifiers) {
        return RecipeRequirements.CATALYST.requirement(id, new CatalystRequirement(input, consumptionPercent, modifiers, List.of()));
    }

    public static RecipeRequirement<CatalystRequirement> of(ResourceLocation id, GenericStack input,
                                                            double consumptionPercent,
                                                            List<SelectiveModifierDescriptor> modifiers, String... tooltips) {
        return RecipeRequirements.CATALYST.requirement(id, new CatalystRequirement(input, consumptionPercent, modifiers, List.of(tooltips)));
    }
}
