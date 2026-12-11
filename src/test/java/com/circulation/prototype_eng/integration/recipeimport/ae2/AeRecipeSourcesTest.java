package com.circulation.prototype_eng.integration.recipeimport.ae2;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import ae2.recipes.AERecipeTypes;
import ae2.recipes.entropy.EntropyMode;
import ae2.recipes.entropy.EntropyRecipe;
import ae2.recipes.entropy.PropertyValueMatcher;
import ae2.recipes.game.StorageCellUpgradeRecipe;
import ae2.recipes.handlers.ChargerRecipe;
import ae2.recipes.handlers.CrystalAssemblerRecipe;
import ae2.recipes.handlers.CrystalFixerRecipe;
import ae2.recipes.handlers.InscriberProcessType;
import ae2.recipes.handlers.InscriberRecipe;
import ae2.recipes.quartzcutting.QuartzCuttingRecipe;
import ae2.recipes.transform.TransformCircumstance;
import ae2.recipes.transform.TransformRecipe;
import com.circulation.prototype_eng.api.machine.MultithreadController;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ae2.ChargerRecipePool;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.google.gson.JsonPrimitive;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AeRecipeSourcesTest {
    private static final ResourceLocation ID = new ResourceLocation("ae_import_test", "recipe");

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void chargerPoolReadsTheLiveAeRegistryAndAppliesTheCreationCallback() {
        var draft = new ChargerRecipePool(ID, "test.pool", (recipe, _, _, input) -> {
            if (!input[0].getDisplayName().equals("Import charger input")) return false;
            recipe.durationTicks(37);
            return true;
        });
        var stack = new ItemStack(Items.DIAMOND);
        stack.setStackDisplayName("Import charger input");
        var result = new ItemStack(Items.EMERALD);
        var source = new ChargerRecipe(Ingredient.fromStacks(stack), result);
        AERecipeTypes.CHARGER.register(source);
        try {
            var recipes = draft.recipes();
            assertEquals(1, recipes.size());
            var recipe = recipes.getFirst();
            assertEquals(37, recipe.durationTicks());
            var materials = (ResourceRequirement) recipe.orderedRequirements().stream()
                .filter(requirement -> requirement.type() == RecipeRequirements.RESOURCES).findFirst().orElseThrow().payload();
            assertEquals(List.of(RecipeImportSupport.item(result)), materials.outputs());
        } finally {
            AERecipeTypes.CHARGER.remove(source);
        }
    }

    @Test
    void inscriberChecksReusablePlatesButConsumesAssemblyParts() {
        var top = Ingredient.fromItems(Items.IRON_INGOT);
        var middle = Ingredient.fromItems(Items.REDSTONE);
        var bottom = Ingredient.fromItems(Items.GOLD_INGOT);
        var product = new ItemStack(Items.DIAMOND);
        var inscribe = AeMachineSources.inscriberRecipe(ID, new InscriberRecipe(middle, product, top, bottom, InscriberProcessType.INSCRIBE), 12);
        var press = AeMachineSources.inscriberRecipe(ID, new InscriberRecipe(middle, product, top, bottom, InscriberProcessType.PRESS), 12);

        var retained = inscribe.requirements().stream().filter(r -> r.type() == RecipeRequirements.RESOURCE_PRESENCE).findFirst().orElseThrow();
        var plates = ((ResourcePresenceRequirement) retained.payload()).resources().dynamicInputs();
        assertTrue(plates.getFirst().matcher().matches(item(Items.IRON_INGOT).what(), null));
        assertTrue(plates.getLast().matcher().matches(item(Items.GOLD_INGOT).what(), null));
        assertEquals(1, resources(inscribe).dynamicInputs().size());
        assertEquals(3, resources(press).dynamicInputs().size());
        assertTrue(press.requirements().stream().noneMatch(r -> r.type() == RecipeRequirements.RESOURCE_PRESENCE));
    }

    @Test
    void assemblerKeepsRegisteredItemAmountsAndLongFluidQuantity() {
        var water = Objects.requireNonNull(AEFluidKey.of(new FluidStack(FluidRegistry.WATER, 1)));
        var input = new CrystalAssemblerRecipe.SizedIngredient(Ingredient.fromItems(Items.COAL, Items.STICK), 6);
        var fluid = new CrystalAssemblerRecipe.SizedFluidIngredient(water, 3_000_000_000L);
        var nativeRecipe = new CrystalAssemblerRecipe(List.of(input), fluid, new ItemStack(Items.DIAMOND, 3));
        var resources = resources(AeMachineSources.assemblerRecipe(ID, nativeRecipe, 12));
        var group = resources.dynamicInputs().getFirst();
        assertEquals(input.amount(), group.amount());
        assertTrue(group.matcher().matches(item(Items.COAL).what(), null));
        assertTrue(group.matcher().matches(item(Items.STICK).what(), null));
        assertFalse(group.matcher().matches(item(Items.DIAMOND).what(), null));
        assertEquals(List.of(new GenericStack(water, fluid.amount())), resources.inputs());
        assertEquals(List.of(RecipeImportSupport.item(nativeRecipe.getResultItem())), resources.outputs());
    }

    @Test
    void crystalFixerKeepsFuelSpentAndReturnsOnlyTheBlocksThatDidNotChange() {
        var source = new CrystalFixerRecipe(Blocks.STONE, Blocks.IRON_ORE, Ingredient.fromItems(Items.COAL), 2, 5000);
        var nativeResult = RecipeImportSupport.item(new ItemStack(source.output()));
        var recipe = AeMachineSources.fixerRecipe(ID, source, 500).build();
        var fuel = item(Items.COAL);
        var first = RecipeImportSupport.item(new ItemStack(Blocks.STONE));
        var second = RecipeImportSupport.item(new ItemStack(Blocks.STONE, 1, 1));
        var outputs = new ArrayList<>(List.of(nativeResult));
        recipe.resultEvents().getFirst().prepare(process(recipe, 2),
            List.of(first, second, new GenericStack(fuel.what(), 2L * source.fuelAmount())), outputs);
        assertEquals(List.of(nativeResult, second), outputs);
    }

    @Test
    void entropyUsesInventoryFluidForSourceWaterAndLeavesFlowingWaterForAnAdapter() {
        var output = new EntropyRecipe.Output(Optional.of(new EntropyRecipe.BlockOutput(Blocks.ICE, -1, false, Map.of())),
            Optional.empty(), List.of());
        var source = new EntropyRecipe(EntropyMode.COOL, new EntropyRecipe.Input(Optional.of(
            new EntropyRecipe.BlockInput(Blocks.WATER, Map.of("level", PropertyValueMatcher.read(new JsonPrimitive("0"))))), Optional.empty()), output);
        var flowing = new EntropyRecipe(EntropyMode.COOL, new EntropyRecipe.Input(Optional.of(
            new EntropyRecipe.BlockInput(Blocks.FLOWING_WATER, Map.of("level", PropertyValueMatcher.read(new JsonPrimitive("1"))))), Optional.empty()), output);
        var water = AeWorldSources.entropyEntries(source).getFirst();
        var flow = AeWorldSources.entropyEntries(flowing).getFirst();
        assertFalse(water.requiresAdapter());
        assertEquals(FluidRegistry.WATER, water.inputFluid());
        assertEquals(List.of(RecipeImportSupport.item(new ItemStack(Blocks.ICE))), water.outputs());
        assertTrue(flow.requiresAdapter());
    }

    @Test
    void eachParallelExplosionResultGetsItsOwnPairFrequency() {
        var preview = new ItemStack(Items.ENDER_PEARL, 2);
        preview.setStackDisplayName("Retained result data");
        var transformed = new TransformRecipe(List.of(Ingredient.fromItems(Items.COAL)), preview, TransformCircumstance.explosion());
        var recipe = AeWorldSources.transformRecipe(ID, transformed, preview, true).build();
        var display = RecipeImportSupport.item(preview);
        int parallel = 128;
        var outputs = new ArrayList<>(List.of(new GenericStack(display.what(), display.amount() * parallel)));
        recipe.resultEvents().getFirst().prepare(process(recipe, parallel), List.of(), outputs);
        var frequencies = new HashSet<Long>();
        for (var output : outputs) {
            assertEquals(preview.getCount(), output.amount());
            var item = ((AEItemKey) output.what()).toStack(1);
            assertEquals(preview.getDisplayName(), item.getDisplayName());
            var tag = item.getTagCompound();
            assertNotNull(tag);
            assertTrue(tag.hasKey("entangled_singularity_id"));
            assertTrue(frequencies.add(tag.getLong("entangled_singularity_id")));
        }
        assertEquals(parallel, frequencies.size());
    }

    @Test
    void quartzCuttingReturnsTheActualKnifeWithNativeWear() {
        var knife = new Item().setMaxDamage(4).setMaxStackSize(1).setRegistryName(new ResourceLocation("ae_import_test", "cutting_knife"));
        var tool = new ItemStack(knife);
        tool.setItemDamage(1);
        var parts = NonNullList.from(Ingredient.EMPTY, Ingredient.fromItems(Items.QUARTZ), Ingredient.fromStacks(tool));
        var source = new QuartzCuttingRecipe(new ItemStack(Items.GOLD_NUGGET), parts);
        var recipe = AeCraftingSources.cuttingRecipe(ID, source).build();
        var product = item(Items.GOLD_NUGGET);
        var outputs = new ArrayList<>(List.of(product));
        recipe.resultEvents().getFirst().prepare(process(recipe, 1), List.of(RecipeImportSupport.item(tool), item(Items.QUARTZ)), outputs);
        var expectedKnife = tool.copy();
        expectedKnife.setItemDamage(tool.getItemDamage() + 1);
        assertEquals(List.of(product, RecipeImportSupport.item(expectedKnife)), outputs);
        assertEquals(1, tool.getItemDamage());
    }

    @Test
    void quartzCuttingAssignsOverlappingIngredientsAcrossAllParallelRuns() {
        var broad = Ingredient.fromItems(Items.QUARTZ, Items.WATER_BUCKET);
        var narrow = Ingredient.fromItems(Items.QUARTZ);
        var source = new QuartzCuttingRecipe(new ItemStack(Items.GOLD_NUGGET), NonNullList.from(Ingredient.EMPTY, broad, narrow));
        var recipe = AeCraftingSources.cuttingRecipe(ID, source).build();
        var outputs = new ArrayList<>(List.of(new GenericStack(item(Items.GOLD_NUGGET).what(), 2)));
        var inputs = List.of(new GenericStack(item(Items.QUARTZ).what(), 2), new GenericStack(item(Items.WATER_BUCKET).what(), 2));
        recipe.resultEvents().getFirst().prepare(process(recipe, 2), inputs, outputs);
        assertEquals(new GenericStack(item(Items.BUCKET).what(), 2), outputs.getLast());
    }

    @Test
    void storageCellUpgradePreservesDifferentTagsAcrossTheSameParallelBatch() {
        var source = new StorageCellUpgradeRecipe(Items.PAPER, Items.IRON_INGOT, Items.BOOK, Items.GOLD_INGOT);
        var recipe = AeCraftingSources.cellUpgradeRecipe(ID, source).build();
        var originalA = new ItemStack(source.getInputCell());
        originalA.setStackDisplayName("First cell");
        var originalB = new ItemStack(source.getInputCell());
        originalB.setStackDisplayName("Second cell");
        var returned = item(source.getResultComponent());
        var outputs = new ArrayList<>(List.of(new GenericStack(item(source.getResultCell()).what(), 2),
            new GenericStack(returned.what(), 2)));
        var input = List.of(RecipeImportSupport.item(originalA), RecipeImportSupport.item(originalB),
            new GenericStack(item(source.getInputComponent()).what(), 2));
        recipe.resultEvents().getFirst().prepare(process(recipe, 2), input, outputs);
        assertEquals(new GenericStack(returned.what(), 2), outputs.getFirst());
        var names = outputs.subList(1, outputs.size()).stream()
            .map(s -> ((AEItemKey) s.what()).toStack(1).getDisplayName()).toList();
        assertEquals(List.of(originalA.getDisplayName(), originalB.getDisplayName()), names);
    }

    private static GenericStack item(Item item) {
        return RecipeImportSupport.item(new ItemStack(item));
    }

    private static ResourceRequirement resources(RecipeBuilder recipe) {
        return (ResourceRequirement) recipe.requirements().stream().filter(r -> r.type() == RecipeRequirements.RESOURCES)
            .findFirst().orElseThrow().payload();
    }

    private static RecipeProcess process(MachineRecipe recipe, int parallel) {
        var process = new RecipeProcess(new MultithreadController(), recipe, 6);
        process.attributes().setResolvedBase(StandardMachineAttributes.PROCESS_PARALLELISM, parallel);
        return process;
    }
}
