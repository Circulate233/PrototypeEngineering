package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.integration.astralsorcery.StarlightRequirements;
import net.minecraft.util.ResourceLocation;

public final class AstralRequirements {
    public static final RecipeRequirementType<Starlight> STARLIGHT = new RecipeRequirementType<>(
        new ResourceLocation(Tags.MOD_ID, "starlight"), new StarlightRequirements.TransferSystem());

    private AstralRequirements() {
    }

    public static RecipeRequirement<Starlight> starlight(ResourceLocation id, int input, int inputPerTick, int outputPerTick, int output) {
        return STARLIGHT.requirement(id, new Starlight(input, inputPerTick, outputPerTick, output));
    }

    public static RecipeRequirement<RecipeCondition> constellation(ResourceLocation id, String name) {
        return RecipeRequirements.CONDITION.requirement(id, StarlightRequirements.constellation(name));
    }

    public static RecipeRequirement<RecipeCondition> starlightFocus(ResourceLocation id, String name) {
        return RecipeRequirements.CONDITION.requirement(id, StarlightRequirements.focus(name));
    }

    public record Starlight(int input, int inputPerTick, int outputPerTick, int output) {
        public Starlight {
            if (input < 0 || inputPerTick < 0 || outputPerTick < 0 || output < 0 || (input | inputPerTick | outputPerTick | output) == 0)
                throw new IllegalArgumentException("At least one starlight quantity must be positive and none may be negative");
        }
    }
}
