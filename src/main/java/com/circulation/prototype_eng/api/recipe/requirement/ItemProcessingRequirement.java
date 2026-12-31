package com.circulation.prototype_eng.api.recipe.requirement;

import ae2.api.stacks.AEItemKey;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.recipe.requirement.ItemProcessingSystem;
import net.minecraft.util.ResourceLocation;

import java.util.Objects;
import java.util.function.Predicate;

public sealed interface ItemProcessingRequirement {
    RecipeRequirementType<ItemProcessingRequirement> TYPE =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "item_processing"), new ItemProcessingSystem());

    static RecipeRequirement<ItemProcessingRequirement> fuel(ResourceLocation id, long burnTicks) {
        return TYPE.requirement(id, new Fuel(burnTicks));
    }

    static RecipeRequirement<ItemProcessingRequirement> tool(ResourceLocation id, Predicate<AEItemKey> matches, int damage) {
        return TYPE.requirement(id, new Tool(matches, damage));
    }

    static RecipeRequirement<ItemProcessingRequirement> tool(ResourceLocation id, CallbackThread thread,
                                                            Predicate<AEItemKey> matches, int damage) {
        return TYPE.requirement(id, new Tool(thread, matches, damage));
    }

    record Fuel(long burnTicks) implements ItemProcessingRequirement {
        public Fuel {
            if (burnTicks <= 0) throw new IllegalArgumentException("Fuel burn time must be positive");
        }
    }

    /** Async matchers are pure filters over item keys, before Forge tests damageability. */
    record Tool(CallbackThread thread, Predicate<AEItemKey> matches, int damage) implements ItemProcessingRequirement {
        public Tool(Predicate<AEItemKey> matches, int damage) {
            this(CallbackThread.ASYNC, matches, damage);
        }

        public Tool {
            Objects.requireNonNull(thread);
            Objects.requireNonNull(matches);
            if (damage <= 0) throw new IllegalArgumentException("Tool damage must be positive");
        }
    }
}
