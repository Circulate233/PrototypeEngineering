package com.circulation.prototype_eng.integration.recipeimport.ae2;

import ae2.items.tools.powered.EntropyManipulatorItem;
import ae2.recipes.AERecipeTypes;
import ae2.recipes.entropy.EntropyRecipe;
import ae2.recipes.transform.TransformRecipe;
import ae2.tile.qnb.TileQuantumBridge;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ae2.CraftingUnitUpgradeRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.EntropyRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.ExplosionTransformRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.ae2.FluidTransformRecipePool;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import ae2.api.stacks.GenericStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class AeWorldSources {
    private static final String ENTANGLED_FREQUENCY = "entangled_singularity_id";
    private static final long MACHINE_FREQUENCY_RANGE = 1L << 62;

    private AeWorldSources() {
    }

    public static List<MachineRecipe> fluidTransform(ResourceLocation pool, @Nullable FluidTransformRecipePool.OnCreate callback) {
        return transforms(pool, false, callback == null ? null : (recipe, sourceId, entry) ->
            callback.create(recipe, sourceId, AeImportSupport.fluidName(entry.source.getCircumstance().getFluid()), entry.entangled));
    }

    public static List<MachineRecipe> explosionTransform(ResourceLocation pool, @Nullable ExplosionTransformRecipePool.OnCreate callback) {
        return transforms(pool, true, callback == null ? null : (recipe, sourceId, entry) -> callback.create(recipe, sourceId, entry.entangled));
    }

    private static List<MachineRecipe> transforms(ResourceLocation pool, boolean explosion,
                                                  @Nullable RegisteredRecipeImports.Creation<TransformEntry> callback) {
        var entries = new ObjectArrayList<TransformEntry>();
        for (var source : AERecipeTypes.TRANSFORM.getRecipes()) {
            if (source.getCircumstance().isExplosion() != explosion) continue;
            var preview = source.getResultItem();
            boolean entangled = TileQuantumBridge.isValidEntangledSingularity(preview);
            if (entangled) {
                var data = preview.getTagCompound();
                if (data != null) {
                    data.removeTag(ENTANGLED_FREQUENCY);
                    if (data.isEmpty()) preview.setTagCompound(null);
                }
            }
            entries.add(new TransformEntry(source, preview, entangled));
        }
        return RegisteredRecipeImports.read("ae2", pool, explosion ? "explosion_transform" : "fluid_transform", entries,
            entry -> AeImportSupport.ingredientsKey(entry.source.getIngredients()) + "|" + RegisteredRecipeImports.stackKey(entry.preview)
                + "|" + AeImportSupport.fluidName(entry.source.getCircumstance().getFluid()),
            (id, entry) -> transformRecipe(id, entry.source, entry.preview, entry.entangled), callback);
    }

    static RecipeBuilder transformRecipe(ResourceLocation id, TransformRecipe source, ItemStack preview, boolean entangled) {
        var recipe = new RecipeBuilder(id, 1);
        var inputs = new ObjectArrayList<DynamicInputGroup>(source.getIngredients().size());
        for (var input : source.getIngredients())
            inputs.add(AeImportSupport.ingredient(recipe, "input/" + inputs.size(), input, 1));
        if (inputs.isEmpty()) throw new IllegalArgumentException("AE transformation has no input");
        var fluid = source.getCircumstance().getFluid();
        if (fluid != null) {
            var bath = RecipeImportSupport.fluid(new FluidStack(fluid, Fluid.BUCKET_VOLUME));
            AeImportSupport.presence(recipe, List.of(bath), List.of());
        }
        var display = RecipeImportSupport.item(preview);
        AeImportSupport.resources(recipe, List.of(), inputs, List.of(display));
        if (entangled) {
            recipe.onResults((process, _, outputs) -> {
                int parallel = RecipeParallelism.effective(process);
                if (!AeImportSupport.removeOutput(outputs, display.what(), Math.multiplyExact(display.amount(), parallel))) return;
                long batch = process.random("ae2:entangled_frequency").nextLong();
                for (int run = 0; run < parallel; run++) {
                    var pair = preview.copy();
                    var tag = pair.getTagCompound();
                    if (tag == null) {
                        tag = new NBTTagCompound();
                        pair.setTagCompound(tag);
                    }
                    tag.setLong(ENTANGLED_FREQUENCY, MACHINE_FREQUENCY_RANGE | ((batch + run) & (MACHINE_FREQUENCY_RANGE - 1)));
                    outputs.add(RecipeImportSupport.item(pair));
                }
            });
        }
        return recipe;
    }

    public static List<MachineRecipe> entropy(ResourceLocation pool, @Nullable EntropyRecipePool.OnCreate callback) {
        long fe = AeImportSupport.fe(EntropyManipulatorItem.ENERGY_PER_USE);
        var entries = new ObjectArrayList<EntropyEntry>();
        for (var source : AERecipeTypes.ENTROPY.getRecipes()) entries.addAll(entropyEntries(source));
        return RegisteredRecipeImports.read("ae2", pool, "entropy", entries, EntropyEntry::signature, (id, entry) -> {
            if (entry.requiresAdapter && callback == null) {
                PrototypeEngineering.LOGGER.warn("AE entropy recipe {} needs a machine adapter for its world block state", id);
                return null;
            }
            var recipe = new RecipeBuilder(id, 1);
            AeImportSupport.resources(recipe, entry.input == null ? List.of() : List.of(entry.input), List.of(), entry.outputs);
            RecipeImportSupport.energyTotal(recipe, fe);
            return recipe;
        }, callback == null ? null : (recipe, sourceId, entry) -> callback.create(recipe, sourceId, entry.mode,
            entry.inputState, entry.outputState, AeImportSupport.fluidName(entry.inputFluid),
            AeImportSupport.fluidName(entry.outputFluid), entry.requiresAdapter));
    }

    @SuppressWarnings("deprecation")
    static List<EntropyEntry> entropyEntries(EntropyRecipe source) {
        var block = source.input().block().map(EntropyRecipe.BlockInput::block).orElse(null);
        var fluid = source.input().fluid().map(EntropyRecipe.FluidInput::fluid).orElse(null);
        if (block == null && fluid != null) block = fluid.getBlock();
        if (block == null) {
            var fluidStack = fluid == null ? null : new FluidStack(fluid, Fluid.BUCKET_VOLUME);
            return List.of(entropyEntry(source, Blocks.AIR.getDefaultState(), fluidStack,
                fluidStack == null ? null : RecipeImportSupport.fluid(fluidStack)));
        }
        var entries = new ObjectArrayList<EntropyEntry>();
        var seen = new ObjectOpenHashSet<GenericStack>();
        IBlockState unmatched = null;
        for (var state : block.getBlockState().getValidStates()) {
            var inputFluid = fluid != null ? fluid : fluidAt(state);
            var stack = inputFluid == null ? null : new FluidStack(inputFluid, Fluid.BUCKET_VOLUME);
            if (!source.matches(source.mode(), state, stack)) continue;
            var item = AeImportSupport.blockStack(state);
            GenericStack input = null;
            if (inputFluid != null) {
                if (state == block.getDefaultState() && isFluidSource(state)) input = RecipeImportSupport.fluid(stack);
            } else if (!item.isEmpty() && (item.getHasSubtypes() ? block.getStateFromMeta(item.getMetadata()) : block.getDefaultState()) == state) {
                input = RecipeImportSupport.item(item);
            }
            if (input == null) {
                if (unmatched == null) unmatched = state;
            } else if (seen.add(input)) {
                entries.add(entropyEntry(source, state, stack, input));
            }
        }
        if (entries.isEmpty() && unmatched != null) {
            var inputFluid = fluid != null ? fluid : fluidAt(unmatched);
            entries.add(entropyEntry(source, unmatched,
                inputFluid == null ? null : new FluidStack(inputFluid, Fluid.BUCKET_VOLUME), null));
        }
        return entries;
    }

    private static EntropyEntry entropyEntry(EntropyRecipe source, IBlockState state, @Nullable FluidStack inputFluid,
                                             @Nullable GenericStack input) {
        var outputs = new ObjectArrayList<GenericStack>();
        var outputState = source.getOutputBlockState(state);
        var outputFluid = source.getOutputFluidStack(inputFluid);
        boolean requiresAdapter = input == null;
        if (outputState != null && outputState.getBlock() != Blocks.AIR) {
            var stateFluid = fluidAt(outputState);
            if (stateFluid != null) {
                if (outputFluid == null) outputFluid = new FluidStack(stateFluid, Fluid.BUCKET_VOLUME);
            } else {
                var stack = AeImportSupport.blockStack(outputState);
                if (stack.isEmpty()) requiresAdapter = true;
                else outputs.add(RecipeImportSupport.item(stack));
            }
        }
        if (outputFluid != null) outputs.add(RecipeImportSupport.fluid(outputFluid));
        for (var drop : source.getDrops()) outputs.add(RecipeImportSupport.item(drop));
        return new EntropyEntry(source.mode().name().toLowerCase(Locale.ROOT), state, outputState, input,
            inputFluid == null ? null : inputFluid.getFluid(), outputFluid == null ? null : outputFluid.getFluid(), outputs, requiresAdapter);
    }

    private static boolean isFluidSource(IBlockState state) {
        return !state.getPropertyKeys().contains(BlockLiquid.LEVEL) || state.getValue(BlockLiquid.LEVEL) == 0;
    }

    private static @Nullable Fluid fluidAt(IBlockState state) {
        if (state.getBlock() instanceof BlockLiquid)
            return state.getMaterial() == Material.LAVA ? FluidRegistry.LAVA : FluidRegistry.WATER;
        return FluidRegistry.lookupFluidForBlock(state.getBlock());
    }

    public static List<MachineRecipe> craftingUnitUpgrade(ResourceLocation pool, @Nullable CraftingUnitUpgradeRecipePool.OnCreate callback) {
        return RegisteredRecipeImports.read("ae2", pool, "crafting_unit_upgrade", AERecipeTypes.CRAFTING_UNIT_TRANSFORM.getRecipes(),
            source -> source.baseBlock().getRegistryName() + "|" + source.upgradedBlock().getRegistryName() + "|" + source.upgradeItem().getRegistryName(),
            (id, source) -> {
                var recipe = new RecipeBuilder(id, 1);
                var base = RecipeImportSupport.item(AeImportSupport.blockStack(source.baseBlock().getDefaultState()));
                var output = RecipeImportSupport.item(AeImportSupport.blockStack(source.upgradedBlock().getDefaultState()));
                AeImportSupport.resources(recipe, List.of(base, AeImportSupport.item(source.upgradeItem())), List.of(), List.of(output));
                return recipe;
            },
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId,
                source.baseBlock().getDefaultState(), source.upgradedBlock().getDefaultState(), new ItemStack(source.upgradeItem())));
    }

    record EntropyEntry(String mode, IBlockState inputState, @Nullable IBlockState outputState, @Nullable GenericStack input,
                        @Nullable Fluid inputFluid, @Nullable Fluid outputFluid, List<GenericStack> outputs, boolean requiresAdapter) {
        String signature() {
            return mode + "|" + AeImportSupport.stateKey(inputState) + "|" + input + "|"
                + (outputState == null ? "" : AeImportSupport.stateKey(outputState)) + "|" + outputs + "|" + AeImportSupport.fluidName(inputFluid);
        }
    }

    private record TransformEntry(TransformRecipe source, ItemStack preview, boolean entangled) {
    }
}
