package com.circulation.prototype_eng.integration.recipeimport.bloodmagic;

import WayofTime.bloodmagic.api.impl.BloodMagicRecipeRegistrar;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloodMagicRecipeSourcesTest {
    private static final ResourceLocation POOL = new ResourceLocation("test", "blood_magic");

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void altarReadsNativeRecipesAndFiltersWithTierAndLpParameters() {
        var registry = new BloodMagicRecipeRegistrar();
        registry.addBloodAltar(Ingredient.fromItems(Items.COAL, Items.REDSTONE), new ItemStack(Items.GOLD_NUGGET, 2),
            1, 103, 20, 7);
        registry.addBloodAltar(Ingredient.fromItems(Items.EMERALD), new ItemStack(Items.DIAMOND), 3, 40, 20, 3);
        var sources = new ArrayList<>(registry.getAltarRecipes());
        var accepted = BloodMagicRecipeSources.altar(POOL, sources, (draft, sourceId, tier, lp, consumption, drain) -> {
            assertTrue(sourceId.startsWith("bloodmagic:altar/"));
            if (tier > 2) return false;
            assertEquals(103, lp);
            assertEquals(20, consumption);
            assertEquals(7, drain);
            draft.durationTicks(draft.durationTicks() + 1);
            return true;
        });
        var recipe = accepted.getFirst();
        assertEquals(1, accepted.size());
        assertEquals(Math.ceilDiv(103, 20) + 1, recipe.durationTicks());
        var pool = RecipePoolType.SINGLE_INPUT.create(POOL, "test.title", accepted);
        assertEquals(accepted, pool.recipes());
        var resources = assertInstanceOf(ResourceRequirement.class, recipe.orderedRequirements().stream()
            .filter(requirement -> requirement.type() == RecipeRequirements.RESOURCES).findFirst().orElseThrow().payload());
        assertEquals(List.of(new GenericStack(key(new ItemStack(Items.GOLD_NUGGET)), 2)), resources.outputs());
        var matcher = resources.dynamicInputs().getFirst().matcher();
        assertTrue(matcher.matches(key(new ItemStack(Items.REDSTONE)), null));
        assertFalse(matcher.matches(key(new ItemStack(Items.DIAMOND)), null));
        var lp = assertInstanceOf(BloodMagicRequirements.LifeEssence.class, recipe.orderedRequirements().stream()
            .filter(requirement -> requirement.type() == BloodMagicRequirements.LIFE_ESSENCE).findFirst().orElseThrow().payload());
        assertEquals(103, lp.input());
        var reverse = BloodMagicRecipeSources.altar(POOL, sources.reversed(), (_, _, tier, _, _, _) -> tier == 2);
        assertEquals(recipe.id(), reverse.getFirst().id());
    }

    @Test
    void sacrificeCraftRequiresAnExplicitAdapterForEntityHealth() {
        var registry = new BloodMagicRecipeRegistrar();
        registry.addSacrificeCraft(new ItemStack(Items.GOLD_NUGGET), 5.5);
        assertTrue(BloodMagicRecipeSources.sacrificeCraft(POOL, registry, null).isEmpty());
        var recipes = BloodMagicRecipeSources.sacrificeCraft(POOL, registry, (recipe, _, health) -> {
            assertEquals(5.5, health);
            recipe.addRequirement(BloodMagicRequirements.lifeEssence(new ResourceLocation("test", "converted_cost"),
                55, 0, 0, 0));
            return true;
        });
        var recipe = recipes.getFirst();
        assertEquals(1, recipes.size());
        var requirement = assertInstanceOf(BloodMagicRequirements.LifeEssence.class, recipe.orderedRequirements().stream()
            .filter(entry -> entry.type() == BloodMagicRequirements.LIFE_ESSENCE).findFirst().orElseThrow().payload());
        assertEquals(55, requirement.input());
        var resources = assertInstanceOf(ResourceRequirement.class, recipe.orderedRequirements().stream()
            .filter(entry -> entry.type() == RecipeRequirements.RESOURCES).findFirst().orElseThrow().payload());
        assertTrue(resources.dynamicInputs().isEmpty());
        assertEquals(List.of(new GenericStack(key(new ItemStack(Items.GOLD_NUGGET)), 1)), resources.outputs());
    }

    private static AEItemKey key(ItemStack stack) {
        return Objects.requireNonNull(AEItemKey.of(stack));
    }
}
