package com.circulation.prototype_eng.integration.recipeimport.botania;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.botania.BreweryRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.ElvenTradeRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.ManaAlchemyRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.ManaConjurationRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.ManaInfusionRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.MiniFlowerRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.PetalApothecaryRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.PureDaisyRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.RunicAltarRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.TerraPlateRecipePool;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.botania.BotaniaIntegration;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.BotaniaAPI;
import vazkii.botania.api.brew.IBrewContainer;
import vazkii.botania.api.recipe.RecipeBrew;
import vazkii.botania.api.recipe.RecipeManaInfusion;
import vazkii.botania.api.recipe.RecipePetals;
import vazkii.botania.api.recipe.RecipePureDaisy;
import vazkii.botania.common.block.ModBlocks;
import vazkii.botania.common.block.tile.TileTerraPlate;
import vazkii.botania.common.core.helper.ItemNBTHelper;
import vazkii.botania.common.item.ModItems;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class BotaniaRecipeSources {
    static final String MOD_ID = "botania";
    private static final int ELVEN_TRADE_MANA = 500;
    private static final Pattern SEED_NAME = Pattern.compile("(?:(?:[A-Z-_.:]|^)seed|(?:[a-z-_.:]|^)Seed)(?:[sA-Z-_.:]|$)");

    private BotaniaRecipeSources() {
    }

    public static List<MachineRecipe> petal(ResourceLocation pool, @Nullable PetalApothecaryRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return petal(pool, BotaniaAPI.petalRecipes, callback);
    }

    static List<MachineRecipe> petal(ResourceLocation pool, Iterable<RecipePetals> sources,
                                     @Nullable PetalApothecaryRecipePool.OnCreate callback) {
        return RegisteredRecipeImports.read(MOD_ID, pool, "petal_apothecary", sources,
            source -> signature(source.getInputs(), List.of(source.getOutput()), ""),
            (id, source) -> {
                var groups = itemGroups(id, source.getInputs(), true);
                groups.add(group(id, "seed", List.of(new ItemStack(Items.WHEAT_SEEDS), new ItemStack(Items.BEETROOT_SEEDS),
                    new ItemStack(Items.MELON_SEEDS), new ItemStack(Items.PUMPKIN_SEEDS)), BotaniaRecipeSources::isSeed));
                var water = RecipeImportSupport.fluid(new FluidStack(FluidRegistry.WATER, Fluid.BUCKET_VOLUME));
                return recipe(id, 1, List.of(water), groups, List.of(source.getOutput()));
            }, callback == null ? null : (recipe, sourceId, _) -> callback.create(recipe, sourceId, Fluid.BUCKET_VOLUME));
    }

    static boolean isSeed(ItemStack input) {
        return SEED_NAME.matcher(input.getTranslationKey()).find();
    }

    public static List<MachineRecipe> daisy(ResourceLocation pool, @Nullable PureDaisyRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return RegisteredRecipeImports.read(MOD_ID, pool, "pure_daisy", BotaniaAPI.pureDaisyRecipes,
            source -> signature(List.of(source.getInput()), List.of(), stateKey(source.getOutputState()) + "/" + source.getTime()),
            (id, source) -> {
                if (daisyNeedsAdapter(source) && callback == null) {
                    PrototypeEngineering.LOGGER.warn("Skipped Botania recipe {}: a world recipe needs an import callback", id);
                    return null;
                }
                return daisyRecipe(id, source);
            }, callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId, source.getTime(),
                source.getInput() instanceof String ore ? ore : "", daisyInputState(source.getInput()),
                source.getOutputState(), daisyNeedsAdapter(source)));
    }

    static RecipeBuilder daisyRecipe(ResourceLocation id, RecipePureDaisy source) {
        var input = source.getInput();
        var keys = new ObjectArrayList<DynamicInputGroup>(1);
        if (input instanceof String ore) {
            keys.add(itemGroup(id, "input/0", ore, false));
        } else if (input instanceof Block block) {
            var variants = new ObjectArrayList<ItemStack>();
            for (var state : block.getBlockState().getValidStates()) {
                var stack = stateItem(state);
                if (!stack.isEmpty()) variants.add(stack);
            }
            if (!variants.isEmpty()) keys.add(group(id, "input/0", variants,
                candidate -> Block.getBlockFromItem(candidate.getItem()) == block));
        } else {
            var state = (IBlockState) input;
            var stack = stateItem(state);
            if (!stack.isEmpty()) keys.add(group(id, "input/0", List.of(stack),
                candidate -> Block.getBlockFromItem(candidate.getItem()) == state.getBlock() && candidate.getMetadata() == stack.getMetadata()));
        }
        var out = stateItem(source.getOutputState());
        return recipe(id, source.getTime(), List.of(), keys, out.isEmpty() ? List.of() : List.of(out));
    }

    private static boolean daisyNeedsAdapter(RecipePureDaisy source) {
        return source.getClass() != RecipePureDaisy.class || !representable(source.getOutputState())
            || switch (source.getInput()) {
                case Block block -> stateItem(block.getDefaultState()).isEmpty();
                case IBlockState state -> !representable(state);
                default -> false;
            };
    }

    private static boolean representable(IBlockState state) {
        var stack = stateItem(state);
        return !stack.isEmpty() && state.getBlock().getStateFromMeta(stack.getMetadata()) == state;
    }

    private static @Nullable IBlockState daisyInputState(Object input) {
        return switch (input) {
            case IBlockState state -> state;
            case Block block -> block.getDefaultState();
            default -> null;
        };
    }

    public static List<MachineRecipe> runes(ResourceLocation pool, @Nullable RunicAltarRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return RegisteredRecipeImports.read(MOD_ID, pool, "runic_altar", BotaniaAPI.runeAltarRecipes,
            source -> signature(source.getInputs(), List.of(source.getOutput()), Integer.toString(source.getManaUsage())),
            (id, source) -> {
                var groups = itemGroups(id, source.getInputs(), true);
                var inputs = new ObjectArrayList<>(mana(source.getManaUsage()));
                inputs.add(RecipeImportSupport.item(new ItemStack(ModBlocks.livingrock)));
                var outputs = new ObjectArrayList<ItemStack>();
                outputs.add(source.getOutput());
                for (var input : source.getInputs()) {
                    if (input instanceof ItemStack stack && stack.getItem() == ModItems.rune) {
                        var rune = stack.copy();
                        rune.setCount(1);
                        outputs.add(rune);
                    }
                }
                return recipe(id, 1, inputs, groups, outputs);
            }, callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId, source.getManaUsage(),
                hasReusableRunes(source.getInputs())));
    }

    private static boolean hasReusableRunes(List<Object> inputs) {
        for (var input : inputs) {
            if (input instanceof ItemStack stack && stack.getItem() == ModItems.rune) return true;
        }
        return false;
    }

    public static List<MachineRecipe> infusion(ResourceLocation pool, @Nullable ManaInfusionRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return infusions(pool, "mana_infusion", BotaniaAPI.manaInfusionRecipes,
            source -> !hasCatalyst(source, RecipeManaInfusion.alchemyState) && !hasCatalyst(source, RecipeManaInfusion.conjurationState)
                && !BotaniaAPI.miniFlowerRecipes.contains(source),
            callback == null ? null : (recipe, sourceId, source) ->
                callback.create(recipe, sourceId, source.getManaToConsume(), source.getCatalyst()));
    }

    public static List<MachineRecipe> alchemy(ResourceLocation pool, @Nullable ManaAlchemyRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return infusions(pool, "mana_alchemy", BotaniaAPI.manaInfusionRecipes,
            source -> hasCatalyst(source, RecipeManaInfusion.alchemyState) && !BotaniaAPI.miniFlowerRecipes.contains(source),
            callback == null ? null : (recipe, sourceId, source) ->
                callback.create(recipe, sourceId, source.getManaToConsume(), source.getCatalyst()));
    }

    public static List<MachineRecipe> conjuration(ResourceLocation pool, @Nullable ManaConjurationRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return infusions(pool, "mana_conjuration", BotaniaAPI.manaInfusionRecipes,
            source -> hasCatalyst(source, RecipeManaInfusion.conjurationState) && !BotaniaAPI.miniFlowerRecipes.contains(source),
            callback == null ? null : (recipe, sourceId, source) ->
                callback.create(recipe, sourceId, source.getManaToConsume(), source.getCatalyst()));
    }

    public static List<MachineRecipe> miniFlower(ResourceLocation pool, @Nullable MiniFlowerRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return infusions(pool, "mini_flower", BotaniaAPI.miniFlowerRecipes, _ -> true,
            callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, sourceId,
                source.getManaToConsume(), source.getCatalyst(), flowerId(source.getInput()), flowerId(source.getOutput())));
    }

    private static boolean hasCatalyst(RecipeManaInfusion source, @Nullable IBlockState catalyst) {
        return catalyst != null && source.getCatalyst() == catalyst;
    }

    private static List<MachineRecipe> infusions(ResourceLocation pool, String kind, List<RecipeManaInfusion> sources,
                                                Predicate<RecipeManaInfusion> matching,
                                                @Nullable RegisteredRecipeImports.Creation<RecipeManaInfusion> callback) {
        var selected = new ObjectArrayList<RecipeManaInfusion>();
        for (var source : sources) {
            if (matching.test(source)) selected.add(source);
        }
        var manaKey = BotaniaIntegration.manaKey();
        return RegisteredRecipeImports.read(MOD_ID, pool, kind, selected,
            source -> signature(List.of(source.getInput()), List.of(source.getOutput()),
                stateKey(source.getCatalyst()) + "/" + source.getManaToConsume()),
            (id, source) -> infusionRecipe(id, source, manaKey), callback);
    }

    private static String flowerId(Object ingredient) {
        return ingredient instanceof String name ? name : BotaniaAPI.internalHandler.getStackSubTileKey((ItemStack) ingredient);
    }

    static RecipeBuilder infusionRecipe(ResourceLocation id, RecipeManaInfusion source, AEKey manaKey) {
        var group = group(id, "input/0", variants(source.getInput()), source::matches);
        var recipe = recipe(id, 1, mana(source.getManaToConsume(), manaKey), List.of(group), List.of(source.getOutput()));
        if (source.getCatalyst() != null) {
            var catalyst = RecipeImportSupport.item(stateItem(source.getCatalyst()));
            recipe.addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(
                RecipeImportSupport.requirementId(recipe, "catalyst"), new ResourcePresenceRequirement(List.of(catalyst))));
        }
        return recipe;
    }

    public static List<MachineRecipe> trade(ResourceLocation pool, @Nullable ElvenTradeRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return RegisteredRecipeImports.read(MOD_ID, pool, "elven_trade", BotaniaAPI.elvenTradeRecipes,
            source -> signature(source.getInputs(), source.getOutputs(), ""),
            (id, source) -> recipe(id, 1, mana(ELVEN_TRADE_MANA), itemGroups(id, source.getInputs(), false), source.getOutputs()),
            callback == null ? null : (recipe, sourceId, _) -> callback.create(recipe, sourceId, ELVEN_TRADE_MANA));
    }

    public static List<MachineRecipe> brewery(ResourceLocation pool, @Nullable BreweryRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        var containers = List.of(new ItemStack(ModItems.vial), new ItemStack(ModItems.vial, 1, 1),
            new ItemStack(ModItems.incenseStick), new ItemStack(ModItems.bloodPendant));
        var entries = new ObjectArrayList<BrewEntry>();
        for (var source : BotaniaAPI.brewRecipes) {
            for (var stack : containers) {
                try {
                    var output = source.getOutput(stack.copy());
                    if (output.isEmpty()) continue;
                    int mana = ((IBrewContainer) stack.getItem()).getManaCost(source.getBrew(), stack);
                    entries.add(new BrewEntry(source, stack, output, mana));
                } catch (RuntimeException failure) {
                    PrototypeEngineering.LOGGER.error("Rejected Botania brew {} for {} in pool {}",
                        source.getBrew().getKey(), stack, pool, failure);
                }
            }
        }
        return RegisteredRecipeImports.read(MOD_ID, pool, "brewery", entries, BrewEntry::signature,
            (id, entry) -> {
                var inputs = new ObjectArrayList<>(mana(entry.mana()));
                inputs.add(RecipeImportSupport.item(entry.container()));
                return recipe(id, 1, inputs, itemGroups(id, entry.source().getInputs(), false), List.of(entry.output()));
            }, callback == null ? null : (recipe, sourceId, entry) -> callback.create(recipe, sourceId, entry.source().getBrew().getKey(),
                entry.source().getManaUsage(), entry.mana(), entry.container().copy()));
    }

    public static List<MachineRecipe> terraPlate(ResourceLocation pool, @Nullable TerraPlateRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        var def = RecipeImportSupport.id(pool, "terra_plate/terrasteel");
        var inputs = new ObjectArrayList<>(mana(TileTerraPlate.MAX_MANA));
        for (int metadata = 0; metadata < 3; metadata++)
            inputs.add(RecipeImportSupport.item(new ItemStack(ModItems.manaResource, 1, metadata)));
        var recipe = recipe(def, 1, inputs, List.of(), List.of(new ItemStack(ModItems.manaResource, 1, 4)));
        return callback == null || callback.create(recipe, "botania:terra_plate/terrasteel", TileTerraPlate.MAX_MANA)
            ? List.of(recipe.build()) : List.of();
    }

    static List<GenericStack> mana(int amount) {
        return mana(amount, BotaniaIntegration.manaKey());
    }

    private static List<GenericStack> mana(int amount, AEKey key) {
        if (amount < 0) throw new IllegalArgumentException("Negative Botania mana cost");
        return amount == 0 ? List.of() : List.of(new GenericStack(key, amount));
    }

    static ItemStack stateItem(IBlockState state) {
        var block = state.getBlock();
        return new ItemStack(block, 1, block.damageDropped(state));
    }

    private static ObjectArrayList<DynamicInputGroup> itemGroups(ResourceLocation id, List<?> inputs, boolean nbtMatters) {
        var groups = new ObjectArrayList<DynamicInputGroup>(inputs.size());
        for (int i = 0; i < inputs.size(); i++)
            groups.add(itemGroup(id, "input/" + i, inputs.get(i), nbtMatters));
        return groups;
    }

    private static DynamicInputGroup itemGroup(ResourceLocation id, String path, Object input, boolean nbtMatters) {
        var variants = variants(input);
        if (input instanceof ItemStack stack) {
            return group(id, path, variants, actual -> stack.getItem() == actual.getItem()
                && stack.getItemDamage() == actual.getItemDamage()
                && (!nbtMatters || ItemNBTHelper.matchTag(stack.getTagCompound(), actual.getTagCompound())));
        }
        return group(id, path, variants, actual -> {
            for (var candidate : variants) {
                if (OreDictionary.itemMatches(candidate, actual, false)) return true;
            }
            return false;
        });
    }

    private static List<ItemStack> variants(Object input) {
        return switch (input) {
            case ItemStack stack -> List.of(stack);
            case String ore -> OreDictionary.getOres(ore, false);
            default -> throw new IllegalArgumentException("Unsupported Botania item ingredient " + input);
        };
    }

    private static DynamicInputGroup group(ResourceLocation id, String path, List<ItemStack> variants, Predicate<ItemStack> predicate) {
        var keys = new ObjectLinkedOpenHashSet<AEKey>(variants.size());
        for (var stack : variants) {
            var key = AEItemKey.of(stack);
            if (key != null) keys.add(key);
        }
        if (keys.isEmpty()) throw new IllegalArgumentException("Botania ingredient has no item candidates");
        return new DynamicInputGroup(new NamedResourceMatcher(RecipeImportSupport.id(id, path),
            (candidate, _) -> candidate instanceof AEItemKey key && predicate.test(key.getReadOnlyStack())),
            keys.first(), 1, new ObjectArrayList<>(keys), Integer.MAX_VALUE);
    }

    private static RecipeBuilder recipe(ResourceLocation id, int ticks, List<GenericStack> inputs, List<DynamicInputGroup> groups,
                                        List<ItemStack> outputs) {
        var stacks = new ObjectArrayList<GenericStack>(outputs.size());
        for (var output : outputs) stacks.add(RecipeImportSupport.item(output));
        var recipe = new RecipeBuilder(id, ticks);
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"),
            new ResourceRequirement(inputs, List.of(), List.of(), stacks, false, ResourceChance.ALWAYS, null, List.of(), groups)));
        return recipe;
    }

    private static String signature(List<?> inputs, List<ItemStack> outputs, String data) {
        var text = new StringBuilder(data);
        for (var input : inputs) {
            text.append('|').append(switch (input) {
                case ItemStack stack -> RegisteredRecipeImports.stackKey(stack);
                case IBlockState state -> stateKey(state);
                case Block block -> Objects.requireNonNull(block.getRegistryName()).toString();
                default -> input.toString();
            });
        }
        text.append("->");
        for (var output : outputs) text.append('|').append(RegisteredRecipeImports.stackKey(output));
        return text.toString();
    }

    private static String stateKey(@Nullable IBlockState state) {
        return state == null ? "" : NBTUtil.writeBlockState(new NBTTagCompound(), state).toString();
    }

    private record BrewEntry(RecipeBrew source, ItemStack container, ItemStack output, int mana) {
        String signature() {
            return BotaniaRecipeSources.signature(source.getInputs(), List.of(output),
                source.getBrew().getKey() + "/" + mana + "/" + RegisteredRecipeImports.stackKey(container));
        }
    }

}
