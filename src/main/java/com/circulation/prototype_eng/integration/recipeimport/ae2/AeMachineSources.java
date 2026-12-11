package com.circulation.prototype_eng.integration.recipeimport.ae2;

import ae2.api.config.CondenserOutput;
import ae2.api.implementations.items.IStorageComponent;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import ae2.recipes.AERecipeTypes;
import ae2.recipes.handlers.ChargerRecipe;
import ae2.recipes.handlers.CrystalAssemblerRecipe;
import ae2.recipes.handlers.CrystalFixerRecipe;
import ae2.recipes.handlers.InscriberProcessType;
import ae2.recipes.handlers.InscriberRecipe;
import ae2.tile.misc.CondenserLogic;
import ae2.tile.misc.TileCharger;
import ae2.tile.misc.TileCondenser;
import ae2.tile.misc.TileCrystalAssembler;
import ae2.tile.misc.TileCrystalFixer;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ae2.ChargerRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.CondenserRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.CrystalAssemblerRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.CrystalFixerRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.InscriberRecipePool;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class AeMachineSources {
    private static final int INSCRIBER_TICKS = 200;
    private static final int CHARGER_TICKS = 5;
    private static final int FIXER_TICKS = 40;
    private static final int MACHINE_AE_PER_STEP = 10;
    private static final int FIXER_AE_PER_STEP = 50;

    private AeMachineSources() {
    }

    public static List<MachineRecipe> inscriber(ResourceLocation pool, @Nullable InscriberRecipePool.OnCreate callback) {
        long fe = AeImportSupport.fe(MACHINE_AE_PER_STEP);
        return RegisteredRecipeImports.read("ae2", pool, "inscriber", AERecipeTypes.INSCRIBER.getRecipes(),
            source -> source.getProcessType() + AeImportSupport.ingredientsKey(
                List.of(source.getTopOptional(), source.getMiddleInput(), source.getBottomOptional()))
                + RegisteredRecipeImports.stackKey(source.getResultItem()),
            (id, source) -> inscriberRecipe(id, source, fe),
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId,
                source.getProcessType().name().toLowerCase(Locale.ROOT), fe, AeImportSupport.examples(source.getTopOptional()),
                AeImportSupport.examples(source.getMiddleInput()), AeImportSupport.examples(source.getBottomOptional())));
    }

    static RecipeBuilder inscriberRecipe(ResourceLocation id, InscriberRecipe source, long fe) {
        var recipe = new RecipeBuilder(id, INSCRIBER_TICKS);
        var inputs = new ObjectArrayList<DynamicInputGroup>(3);
        inputs.add(AeImportSupport.ingredient(recipe, "middle", source.getMiddleInput(), 1));
        var top = source.getTopOptional();
        var bottom = source.getBottomOptional();
        boolean consumesPlates = source.getProcessType() == InscriberProcessType.PRESS;
        if (consumesPlates && (top == Ingredient.EMPTY || bottom == Ingredient.EMPTY))
            throw new IllegalArgumentException("AE press operation requires both plates");
        var plates = consumesPlates ? inputs : new ObjectArrayList<DynamicInputGroup>(2);
        if (top != Ingredient.EMPTY) plates.add(AeImportSupport.ingredient(recipe, "top", top, 1));
        if (bottom != Ingredient.EMPTY) plates.add(AeImportSupport.ingredient(recipe, "bottom", bottom, 1));
        AeImportSupport.resources(recipe, List.of(), inputs, List.of(RecipeImportSupport.item(source.getResultItem())));
        if (!consumesPlates && !plates.isEmpty()) AeImportSupport.presence(recipe, List.of(), plates);
        RecipeImportSupport.energy(recipe, fe);
        return recipe;
    }

    public static List<MachineRecipe> charger(ResourceLocation pool, @Nullable ChargerRecipePool.OnCreate callback) {
        long fe = AeImportSupport.fe(TileCharger.POWER_MAXIMUM_AMOUNT);
        return RegisteredRecipeImports.read("ae2", pool, "charger", AERecipeTypes.CHARGER.getRecipes(),
            source -> AeImportSupport.ingredientKey(source.getIngredient()) + RegisteredRecipeImports.stackKey(source.getResultItem()),
            (id, source) -> chargerRecipe(id, source, fe),
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId, fe, AeImportSupport.examples(source.getIngredient())));
    }

    static RecipeBuilder chargerRecipe(ResourceLocation id, ChargerRecipe source, long fe) {
        var recipe = new RecipeBuilder(id, CHARGER_TICKS);
        var input = AeImportSupport.itemGroup(recipe, "input", List.of(source.getIngredient().getMatchingStacks()), source::matches, 1);
        AeImportSupport.resources(recipe, List.of(), List.of(input), List.of(RecipeImportSupport.item(source.getResultItem())));
        RecipeImportSupport.energyTotal(recipe, fe);
        return recipe;
    }

    public static List<MachineRecipe> crystalAssembler(ResourceLocation pool, @Nullable CrystalAssemblerRecipePool.OnCreate callback) {
        long fe = AeImportSupport.fe(MACHINE_AE_PER_STEP);
        return RegisteredRecipeImports.read("ae2", pool, "crystal_assembler", AERecipeTypes.CRYSTAL_ASSEMBLER.getRecipes(),
            AeMachineSources::assemblerKey, (id, source) -> assemblerRecipe(id, source, fe),
            callback == null ? null : (recipe, sourceId, source) -> {
                var fluid = source.getFluid();
                var inputs = source.getInputs();
                int[] amounts = new int[inputs.size()];
                for (int i = 0; i < amounts.length; i++) amounts[i] = inputs.get(i).amount();
                return callback.create(recipe, sourceId, fluid == null ? "" : AeImportSupport.fluidName(fluid.fluid().getFluid()),
                    fluid == null ? 0 : fluid.amount(), amounts, fe);
            });
    }

    private static String assemblerKey(CrystalAssemblerRecipe source) {
        var key = new StringBuilder(RegisteredRecipeImports.stackKey(source.getResultItem()));
        for (var input : source.getInputs()) key.append('|').append(input.amount()).append(':').append(AeImportSupport.ingredientKey(input.ingredient()));
        var fluid = source.getFluid();
        if (fluid != null) key.append('|').append(fluid.amount()).append(':').append(fluid.fluid().toTag());
        return key.toString();
    }

    static RecipeBuilder assemblerRecipe(ResourceLocation id, CrystalAssemblerRecipe source, long fe) {
        var recipe = new RecipeBuilder(id, TileCrystalAssembler.MAX_PROCESSING_TIME);
        var groups = new ObjectArrayList<DynamicInputGroup>(source.getInputs().size());
        for (var input : source.getInputs())
            groups.add(AeImportSupport.ingredient(recipe, "item/" + groups.size(), input.ingredient(), input.amount()));
        var fluid = source.getFluid();
        var fixed = fluid == null ? List.<GenericStack>of() : List.of(new GenericStack(fluid.fluid(), fluid.amount()));
        AeImportSupport.resources(recipe, fixed, groups, List.of(RecipeImportSupport.item(source.getResultItem())));
        RecipeImportSupport.energy(recipe, fe);
        return recipe;
    }

    public static List<MachineRecipe> crystalFixer(ResourceLocation pool, @Nullable CrystalFixerRecipePool.OnCreate callback) {
        long fe = AeImportSupport.fe(TileCrystalFixer.MAX_PROGRESS * FIXER_AE_PER_STEP);
        return RegisteredRecipeImports.read("ae2", pool, "crystal_fixer", AERecipeTypes.CRYSTAL_FIXER.getRecipes(),
            source -> source.input().getRegistryName() + "|" + source.output().getRegistryName() + "|" + source.chance() + "|"
                + source.fuelAmount() + "|" + AeImportSupport.ingredientKey(source.fuel()),
            (id, source) -> fixerRecipe(id, source, fe),
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId, source.input().getDefaultState(),
                source.output().getDefaultState(), source.fuelAmount(), 100 * source.getChancePercent(), fe));
    }

    static RecipeBuilder fixerRecipe(ResourceLocation id, CrystalFixerRecipe source, long fe) {
        var recipe = new RecipeBuilder(id, FIXER_TICKS);
        var inputBlock = Item.getItemFromBlock(source.input());
        var input = AeImportSupport.itemGroup(recipe, "block", List.of(AeImportSupport.blockStack(source.input().getDefaultState())),
            stack -> stack.getItem() == inputBlock, 1);
        var fuel = AeImportSupport.ingredient(recipe, "fuel", source.fuel(), source.fuelAmount());
        var output = RecipeImportSupport.item(AeImportSupport.blockStack(source.output().getDefaultState()));
        AeImportSupport.resources(recipe, List.of(), List.of(input, fuel), List.of());
        AeImportSupport.resources(recipe, List.of(), List.of(), List.of(output), new ResourceChance(100 * source.getChancePercent(), null));
        RecipeImportSupport.energyTotal(recipe, fe);
        recipe.onResults((process, inputs, outputs) -> {
            long parallel = RecipeParallelism.effective(process);
            long succeeded = 0;
            for (var produced : outputs) {
                if (produced.what().equals(output.what()))
                    succeeded += Math.min(parallel - succeeded, produced.amount());
            }
            long remaining = parallel;
            for (var consumed : inputs) {
                if (!input.matcher().matches(consumed.what(), null)) continue;
                long used = Math.min(remaining, consumed.amount());
                long replaced = Math.min(succeeded, used);
                if (used > replaced) outputs.add(new GenericStack(consumed.what(), used - replaced));
                remaining -= used;
                succeeded -= replaced;
                if (remaining == 0) break;
            }
        });
        return recipe;
    }

    public static List<MachineRecipe> condenser(ResourceLocation pool, @Nullable CondenserRecipePool.OnCreate callback) {
        var recipes = new ObjectArrayList<MachineRecipe>(4);
        var componentSamples = new ObjectArrayList<ItemStack>();
        for (var item : ForgeRegistries.ITEMS) {
            if (item instanceof IStorageComponent) componentSamples.add(new ItemStack(item));
        }
        for (var mode : List.of(CondenserOutput.MATTER_BALLS, CondenserOutput.SINGULARITY)) {
            var output = Objects.requireNonNull(CondenserLogic.getOutputKey(mode));
            if (mode.requiredPower <= 0) throw new IllegalStateException("AE condenser output costs are not initialized");
            String name = mode.name().toLowerCase(Locale.ROOT);
            var viable = new ObjectArrayList<ItemStack>();
            for (var component : componentSamples) {
                if (hasCondenserCapacity(component, mode.requiredPower)) viable.add(component);
            }
            for (var type : List.of(AEKeyType.items(), AEKeyType.fluids())) {
                boolean fluid = type == AEKeyType.fluids();
                String variant = "condenser/" + name + (fluid ? "/fluid" : "/item");
                var recipe = new RecipeBuilder(RecipeImportSupport.id(pool, variant), 1);
                long amount = Math.multiplyExact((long) mode.requiredPower, type.getAmountPerOperation());
                var sample = fluid ? AEFluidKey.of(new FluidStack(FluidRegistry.WATER, 1)) : AEItemKey.of(new ItemStack(Blocks.COBBLESTONE));
                var group = AeImportSupport.group(recipe, "matter", List.of(Objects.requireNonNull(sample)), key -> key.getType() == type, amount);
                var component = AeImportSupport.itemGroup(recipe, "component", viable, stack -> hasCondenserCapacity(stack, mode.requiredPower), 1);
                AeImportSupport.resources(recipe, List.of(), List.of(group), List.of(new GenericStack(output, 1)));
                AeImportSupport.presence(recipe, List.of(), List.of(component));
                if (callback == null || callback.create(recipe, "ae2:" + variant, name, fluid, amount)) recipes.add(recipe.build());
            }
        }
        return recipes;
    }

    private static boolean hasCondenserCapacity(ItemStack stack, int requiredPower) {
        return stack.getItem() instanceof IStorageComponent component && component.isStorageComponent(stack)
            && (long) component.getBytes(stack) * TileCondenser.BYTE_MULTIPLIER >= requiredPower;
    }
}
