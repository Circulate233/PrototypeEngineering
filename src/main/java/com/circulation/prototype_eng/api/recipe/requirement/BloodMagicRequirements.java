package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.integration.bloodmagic.BloodMagicRequirementSystems;
import net.minecraft.util.ResourceLocation;

import java.util.Locale;
import java.util.Objects;

public final class BloodMagicRequirements {
    public static final RecipeRequirementType<LifeEssence> LIFE_ESSENCE = new RecipeRequirementType<>(
        new ResourceLocation(Tags.MOD_ID, "life_essence"), new BloodMagicRequirementSystems.LifeEssenceSystem());
    public static final RecipeRequirementType<DemonWill> DEMON_WILL = new RecipeRequirementType<>(
        new ResourceLocation(Tags.MOD_ID, "demon_will"), new BloodMagicRequirementSystems.DemonWillSystem());

    private BloodMagicRequirements() {
    }

    public static RecipeRequirement<LifeEssence> lifeEssence(ResourceLocation id, int input, int inputPerTick,
                                                             int outputPerTick, int output) {
        return LIFE_ESSENCE.requirement(id, new LifeEssence(input, inputPerTick, outputPerTick, output));
    }

    public static RecipeRequirement<DemonWill> demonWillInput(ResourceLocation id, WillType type, double amount, double minimumRemaining) {
        return DEMON_WILL.requirement(id, new DemonWill(type, amount, minimumRemaining, false));
    }

    public static RecipeRequirement<DemonWill> demonWillOutput(ResourceLocation id, WillType type, double amount, double maximumAfter) {
        return DEMON_WILL.requirement(id, new DemonWill(type, amount, maximumAfter, true));
    }

    public enum WillType {
        DEFAULT, CORROSIVE, DESTRUCTIVE, VENGEFUL, STEADFAST;

        public static WillType parse(String value) {
            return valueOf(value.toUpperCase(Locale.ROOT));
        }

        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record LifeEssence(int input, int inputPerTick, int outputPerTick, int output) {
        public LifeEssence {
            if (input < 0 || inputPerTick < 0 || outputPerTick < 0 || output < 0
                || (input | inputPerTick | outputPerTick | output) == 0)
                throw new IllegalArgumentException("LP requires at least one positive quantity and no negative quantities");
        }
    }

    public record DemonWill(WillType type, double amount, double limit, boolean output) {
        public DemonWill {
            Objects.requireNonNull(type);
            if (!Double.isFinite(amount) || amount < 0 || !Double.isFinite(limit) || limit < 0
                || amount == 0 && (output || limit == 0) || output && limit < amount)
                throw new IllegalArgumentException("Invalid demon will quantity or balance limit");
        }
    }
}
