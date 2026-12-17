package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.network.recipe.NetworkRecipeWork;
import com.circulation.prototype_eng.recipe.requirement.AttributeRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.CatalystRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.CheckpointRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.EnergyRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.InventoryInputSystem;
import com.circulation.prototype_eng.recipe.requirement.NetworkRecipeWorkSystem;
import com.circulation.prototype_eng.recipe.requirement.RandomAmountSystem;
import com.circulation.prototype_eng.recipe.requirement.RecipeConditionSystem;
import com.circulation.prototype_eng.recipe.requirement.RecipeEventRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.ResourcePresenceRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.ResourceRequirementSystem;
import com.circulation.prototype_eng.recipe.requirement.SelectiveRequirementSystem;
import net.minecraft.util.ResourceLocation;

/**
 * Built-in execution responsibilities; downstream types use the same public registration path.
 */
public final class RecipeRequirements {
    public static final RecipeRequirementType<CatalystRequirement> CATALYST =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "catalyst"), new CatalystRequirementSystem());
    public static final RecipeRequirementType<RecipeCondition> CONDITION =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "condition"), new RecipeConditionSystem());
    public static final RecipeRequirementType<RandomResourceAmount> RANDOM_AMOUNT = new RecipeRequirementType<>(
        new ResourceLocation(Tags.MOD_ID, "random_amount"), new RandomAmountSystem());
    public static final RecipeRequirementType<InventoryInputRequirement> INVENTORY_INPUT =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "inventory_input"), new InventoryInputSystem());
    public static final RecipeRequirementType<RecipeEventRequirement> EVENTS =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "event"), new RecipeEventRequirementSystem());
    public static final RecipeRequirementType<AttributeRequirement> ATTRIBUTES =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "attribute_modifier"), new AttributeRequirementSystem());
    public static final RecipeRequirementType<CheckpointRequirement> CHECKPOINT =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "checkpoint"), new CheckpointRequirementSystem());
    public static final RecipeRequirementType<ResourceRequirement> RESOURCES =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "resources"), new ResourceRequirementSystem());
    public static final RecipeRequirementType<ResourcePresenceRequirement> RESOURCE_PRESENCE =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "resource_presence"), new ResourcePresenceRequirementSystem());
    public static final RecipeRequirementType<EnergyRequirement> ENERGY =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "energy"), new EnergyRequirementSystem());
    public static final RecipeRequirementType<NetworkRecipeWork.Binding> NETWORK =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "network_work"), new NetworkRecipeWorkSystem());
    public static final RecipeRequirementType<SelectiveRequirement> SELECTIVE =
        new RecipeRequirementType<>(new ResourceLocation(Tags.MOD_ID, "selective"), new SelectiveRequirementSystem());

    private RecipeRequirements() {
    }
}
