package com.circulation.prototype_eng.api.recipe.requirement;

import ae2.api.stacks.AEItemKey;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.recipe.requirement.ItemProcessingSystem;
import net.minecraft.util.ResourceLocation;

import java.util.Objects;
import java.util.function.Predicate;

public sealed interface ItemProcessingRequirement {
    RecipeRequirementType<ItemProcessingRequirement> TYPE =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "item_processing"), new ItemProcessingSystem());

    record Fuel(long burnTicks) implements ItemProcessingRequirement {
        public Fuel {
            if (burnTicks <= 0) throw new IllegalArgumentException("Fuel burn time must be positive");
        }
    }

    record Tool(Predicate<AEItemKey> matches, int damage) implements ItemProcessingRequirement {
        public Tool {
            Objects.requireNonNull(matches);
            if (damage <= 0) throw new IllegalArgumentException("Tool damage must be positive");
        }
    }

    static RecipeRequirement<ItemProcessingRequirement> fuel(ResourceLocation id, long burnTicks) {
        return TYPE.requirement(id, new Fuel(burnTicks));
    }

    static RecipeRequirement<ItemProcessingRequirement> tool(ResourceLocation id, Predicate<AEItemKey> matches, int damage) {
        return TYPE.requirement(id, new Tool(matches, damage));
    }
}
