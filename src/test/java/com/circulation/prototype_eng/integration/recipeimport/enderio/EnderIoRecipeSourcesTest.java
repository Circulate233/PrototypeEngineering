package com.circulation.prototype_eng.integration.recipeimport.enderio;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.enderio.core.common.util.NNList;
import com.enderio.core.common.util.stackable.Things;
import crazypants.enderio.base.recipe.MachineRecipeInput;
import crazypants.enderio.base.recipe.Recipe;
import crazypants.enderio.base.recipe.RecipeBonusType;
import crazypants.enderio.base.recipe.RecipeInput;
import crazypants.enderio.base.recipe.RecipeLevel;
import crazypants.enderio.base.recipe.RecipeOutput;
import crazypants.enderio.base.recipe.enchanter.EnchanterRecipe;
import crazypants.enderio.base.xp.XpUtil;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnderIoRecipeSourcesTest {
    @BeforeAll
    static void registerGameData() {
        Bootstrap.register();
    }

    @Test
    void sagMillUsesNativeItemMatchingAndRollsEachItemInTheOutputSeparately() {
        var ingredient = new ItemStack(Items.STICK, 2);
        var tag = new NBTTagCompound();
        tag.setString("variant", "native");
        ingredient.setTagCompound(tag);
        var result = new ItemStack(Items.QUARTZ, 3);
        var source = new Recipe(new RecipeInput(ingredient), 801, RecipeBonusType.MULTIPLY_OUTPUT, RecipeLevel.ADVANCED,
            new RecipeOutput(result, 0.25f));
        var recipes = EnderIoMachineSources.processing(new ResourceLocation("test", "sag"), "sag_mill", List.of(source), 20,
            (draft, details) -> {
                assertEquals(source.getEnergyRequired(), details.energyInput());
                draft.durationTicks(37);
                return true;
            });
        var recipe = recipes.getFirst();
        assertEquals(37, recipe.durationTicks());
        var resources = resources(recipe);
        var input = resources.getFirst().dynamicInputs().getFirst();
        assertEquals(ingredient.getCount(), input.amount());
        assertTrue(input.matcher().matches(AEItemKey.of(ingredient), null));
        assertFalse(input.matcher().matches(AEItemKey.of(Items.STICK), null));
        var chanceOutputs = resources.subList(1, resources.size());
        assertEquals(result.getCount(), chanceOutputs.size());
        for (var output : chanceOutputs) {
            assertEquals(source.getOutputs()[0].getChance() * 100.0, output.chance().percent());
            assertEquals(List.of(new GenericStack(Objects.requireNonNull(AEItemKey.of(result)), 1)), output.outputs());
        }
    }

    @Test
    void enchanterPassesTheNativeLevelCostAndUsesItsLiquidEquivalent() {
        int itemsPerLevel = 3;
        int enchantmentLevel = 2;
        var lapis = new Things().add(new ItemStack(Items.DYE, 1, EnumDyeColor.BLUE.getDyeDamage()));
        var source = new EnchanterRecipe(RecipeLevel.NORMAL, new Things().add(Items.STRING), itemsPerLevel, Enchantments.POWER, 1.0) {
            @Override
            public int getXPCost(@Nonnull NNList<MachineRecipeInput> inputs) {
                return 8 + MachineRecipeInput.getInputForSlot(1, inputs).getCount();
            }

            @Override
            public int getLapizForLevel(int level) {
                return level * 2;
            }

            @Override
            public @Nonnull Things getLapis() {
                return lapis;
            }
        };
        var input = new NNList<>(new MachineRecipeInput(1, new ItemStack(Items.STRING, itemsPerLevel * enchantmentLevel)));
        int expectedCost = source.getXPCost(input);
        var recipes = EnderIoMachineSources.enchanter(new ResourceLocation("test", "enchanter"), List.of(source), FluidRegistry.WATER,
            (_, details, xpLevelCost) -> {
                if (details.enchantmentLevel() != enchantmentLevel) return false;
                assertEquals(expectedCost, xpLevelCost);
                return true;
            });
        assertEquals(1, recipes.size());
        var resource = resources(recipes.getFirst()).getFirst();
        long expectedLiquid = XpUtil.experienceToLiquid(XpUtil.getExperienceForLevelL(expectedCost));
        assertEquals(List.of(new GenericStack(Objects.requireNonNull(AEFluidKey.of(FluidRegistry.WATER)), expectedLiquid)), resource.inputs());
        assertEquals(itemsPerLevel * enchantmentLevel, resource.dynamicInputs().get(1).amount());
        assertEquals(source.getLapizForLevel(enchantmentLevel), resource.dynamicInputs().get(2).amount());
        var output = (AEItemKey) resource.outputs().getFirst().what();
        assertEquals(enchantmentLevel, EnchantmentHelper.getEnchantments(output.toStack(1)).get(Enchantments.POWER));
    }

    private static List<ResourceRequirement> resources(MachineRecipe recipe) {
        return recipe.orderedRequirements().stream().filter(entry -> entry.type() == RecipeRequirements.RESOURCES)
            .map(entry -> (ResourceRequirement) entry.payload()).toList();
    }
}
