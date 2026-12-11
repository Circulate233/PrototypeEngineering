package com.circulation.prototype_eng.integration.recipeimport.botania;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import appbot.ae2.AEManaKey;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockStone;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import vazkii.botania.api.recipe.RecipeManaInfusion;
import vazkii.botania.api.recipe.RecipePetals;
import vazkii.botania.api.recipe.RecipePureDaisy;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotaniaRecipeSourcesTest {
    private static final ResourceLocation ID = new ResourceLocation("test", "botania");

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void petalApothecaryUsesWaterSeedsAndNativePartialTagMatching() {
        var ingredient = new ItemStack(Items.PAPER);
        var tag = new NBTTagCompound();
        tag.setString("petal", "white");
        ingredient.setTagCompound(tag);
        var nativeRecipe = new RecipePetals(new ItemStack(Items.BLAZE_POWDER, 2), ingredient);
        var recipes = BotaniaRecipeSources.petal(ID, List.of(nativeRecipe), (draft, sourceId, water) -> {
            assertTrue(sourceId.startsWith("botania:petal_apothecary/"));
            assertEquals(Fluid.BUCKET_VOLUME, water);
            draft.durationTicks(23);
            return true;
        });
        var recipe = recipes.getFirst();
        assertEquals(23, recipe.durationTicks());
        var resources = resources(recipe);
        var water = Objects.requireNonNull(AEFluidKey.of(new FluidStack(FluidRegistry.WATER, Fluid.BUCKET_VOLUME)));
        assertEquals(List.of(new GenericStack(water, Fluid.BUCKET_VOLUME)), resources.inputs());
        assertEquals(List.of(new GenericStack(key(new ItemStack(Items.BLAZE_POWDER)), 2)), resources.outputs());
        var petals = resources.dynamicInputs().getFirst().matcher();
        var tagged = ingredient.copy();
        Objects.requireNonNull(tagged.getTagCompound()).setBoolean("additional", true);
        assertTrue(petals.matches(key(tagged), null));
        assertFalse(petals.matches(key(new ItemStack(Items.PAPER)), null));
        var seeds = resources.dynamicInputs().getLast().matcher();
        assertTrue(seeds.matches(key(new ItemStack(Items.WHEAT_SEEDS)), null));
        assertTrue(seeds.matches(key(new ItemStack(Items.PUMPKIN_SEEDS)), null));
        assertFalse(seeds.matches(key(new ItemStack(Items.WHEAT)), null));
        assertTrue(BotaniaRecipeSources.petal(ID, List.of(nativeRecipe), (_, _, _) -> false).isEmpty());
    }

    @Test
    void manaInfusionConsumesManaAndKeepsTheCatalyst() {
        var source = new RecipeManaInfusion(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.IRON_INGOT), 155);
        source.setCatalyst(Blocks.IRON_BLOCK.getDefaultState());
        var recipe = BotaniaRecipeSources.infusionRecipe(ID, source, AEManaKey.KEY).build();
        var resources = resources(recipe);
        assertEquals(List.of(new GenericStack(AEManaKey.KEY, 155)), resources.inputs());
        assertEquals(List.of(new GenericStack(key(new ItemStack(Items.GOLD_INGOT)), 1)), resources.outputs());
        var catalyst = recipe.orderedRequirements().stream().map(RecipeRequirement::payload)
            .filter(ResourcePresenceRequirement.class::isInstance).findFirst().orElseThrow();
        assertEquals(List.of(new GenericStack(key(new ItemStack(Blocks.IRON_BLOCK)), 1)),
            assertInstanceOf(ResourcePresenceRequirement.class, catalyst).resources().inputs());
    }

    @Test
    void pureDaisyPreservesBlockMetadataAndSourceDuration() {
        var input = Blocks.STONE.getDefaultState().withProperty(BlockStone.VARIANT, BlockStone.EnumType.DIORITE);
        var output = Blocks.LOG.getDefaultState().withProperty(BlockOldLog.VARIANT, BlockPlanks.EnumType.SPRUCE);
        var source = new RecipePureDaisy(input, output, 67);
        var recipe = BotaniaRecipeSources.daisyRecipe(ID, source).build();
        var resources = resources(recipe);
        assertEquals(67, recipe.durationTicks());
        assertEquals(List.of(new GenericStack(key(new ItemStack(Blocks.LOG, 1, 1)), 1)), resources.outputs());
        var matcher = resources.dynamicInputs().getFirst().matcher();
        assertTrue(matcher.matches(key(new ItemStack(Blocks.STONE, 1, 3)), null));
        assertFalse(matcher.matches(key(new ItemStack(Blocks.STONE)), null));
    }

    @Test
    void orechidUsesTheFirstBlockInEachOreEntryAndRetainsWeights() {
        OreDictionary.registerOre("oreTestBotaniaIron", new ItemStack(Items.IRON_INGOT));
        OreDictionary.registerOre("oreTestBotaniaIron", new ItemStack(Blocks.IRON_ORE));
        OreDictionary.registerOre("oreTestBotaniaIron", new ItemStack(Blocks.GOLD_ORE));
        OreDictionary.registerOre("oreTestBotaniaCopper", new ItemStack(Blocks.COAL_ORE));
        var outputs = BotaniaFlowerSources.oreOutputs(Map.of("oreTestBotaniaIron", 15, "oreTestBotaniaCopper", 6,
            "oreTestBotaniaAbsent", 20));
        assertEquals(2, outputs.size());
        assertEquals(key(new ItemStack(Blocks.COAL_ORE)), outputs.getFirst().value().what());
        assertEquals(6, outputs.getFirst().weight());
        assertEquals(key(new ItemStack(Blocks.IRON_ORE)), outputs.getLast().value().what());
        assertEquals(15, outputs.getLast().weight());
    }

    private static ResourceRequirement resources(MachineRecipe recipe) {
        return recipe.orderedRequirements().stream().map(RecipeRequirement::payload).filter(ResourceRequirement.class::isInstance)
            .map(ResourceRequirement.class::cast).findFirst().orElseThrow();
    }

    private static AEItemKey key(ItemStack stack) {
        return Objects.requireNonNull(AEItemKey.of(stack));
    }
}
