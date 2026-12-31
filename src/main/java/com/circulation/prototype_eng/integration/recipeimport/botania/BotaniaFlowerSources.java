package com.circulation.prototype_eng.integration.recipeimport.botania;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.botania.MarimorphosisRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.OrechidIgnemRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.botania.OrechidRecipePool;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.probability.WeightedSampling.Weighted;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions;
import com.circulation.prototype_eng.api.recipe.requirement.FuzzyInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RandomOutputPool;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeCondition;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.localization.RecipeText;
import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.block.BlockStone;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.state.BotaniaStateProps;
import vazkii.botania.api.state.enums.BiomeStoneVariant;
import vazkii.botania.common.block.ModFluffBlocks;
import vazkii.botania.common.block.subtile.functional.SubTileOrechid;
import vazkii.botania.common.block.subtile.functional.SubTileOrechidIgnem;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class BotaniaFlowerSources {
    private static final int MARIMORPHOSIS_MANA = 12;
    private static final int MARIMORPHOSIS_TICKS = 2;
    private static final BiomeDictionary.Type[] STONE_BIOMES = {
        BiomeDictionary.Type.FOREST, BiomeDictionary.Type.PLAINS, BiomeDictionary.Type.MOUNTAIN,
        BiomeDictionary.Type.MUSHROOM, BiomeDictionary.Type.SWAMP, BiomeDictionary.Type.SANDY,
        BiomeDictionary.Type.COLD, BiomeDictionary.Type.MESA
    };

    private BotaniaFlowerSources() {
    }

    public static List<MachineRecipe> orechid(ResourceLocation pool, @Nullable OrechidRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(BotaniaRecipeSources.MOD_ID);
        return orechid(pool, new SubTileOrechid(), false, callback == null ? null : callback::create);
    }

    public static List<MachineRecipe> orechidIgnem(ResourceLocation pool, @Nullable OrechidIgnemRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(BotaniaRecipeSources.MOD_ID);
        return orechid(pool, new SubTileOrechidIgnem(), true, callback == null ? null : callback::create);
    }

    private static List<MachineRecipe> orechid(ResourceLocation pool, SubTileOrechid flower, boolean nether,
                                               @Nullable OreCreation callback) {
        String type = nether ? "orechid_ignem" : "orechid";
        var weights = flower.getOreMap();
        var outputs = oreOutputs(weights);
        if (outputs.isEmpty()) {
            PrototypeEngineering.LOGGER.warn("Botania {} has no usable ore outputs in pool {}", type, pool);
            return List.of();
        }
        var id = RecipeImportSupport.id(pool, type);
        int mana = flower.getCost();
        int ticks = flower.getDelay();
        var inputs = new ObjectArrayList<>(BotaniaRecipeSources.mana(mana));
        inputs.add(RecipeImportSupport.item(new ItemStack(nether ? Blocks.NETHERRACK : Blocks.STONE)));
        var recipe = weighted(id, ticks, inputs, List.of(), outputs);
        if (nether) {
            var error = ProcessResult.blocked(new TextComponentTranslation(RecipeText.EnvironmentDimension.getTranslationKey(),
                new TextComponentTranslation("advancements.nether.root.title")));
            recipe.addRequirement(RecipeRequirements.CONDITION.requirement(RecipeImportSupport.requirementId(recipe, "nether"),
                RecipeCondition.onOwner((process, _) -> {
                    var lifecycle = process.owner().lifecycle();
                    if (lifecycle == null) return RecipeText.EnvironmentUnavailable.blocked();
                    var host = lifecycle.host();
                    host.requireServerThread();
                    return host.world().provider.isNether() ? ProcessResult.SUCCESS : error;
                })));
        }
        if (callback != null) {
            var metadata = new NBTTagCompound();
            for (var entry : weights.entrySet()) metadata.setInteger(entry.getKey(), entry.getValue());
            if (!callback.create(recipe, "botania:" + type, mana, ticks, metadata)) return List.of();
        }
        return List.of(recipe.build());
    }

    static List<Weighted<GenericStack>> oreOutputs(Map<String, Integer> weights) {
        var ordered = new ObjectArrayList<>(weights.entrySet());
        ordered.sort(Map.Entry.comparingByKey());
        var outputs = new ObjectArrayList<Weighted<GenericStack>>(ordered.size());
        for (var entry : ordered) {
            if (entry.getValue() <= 0) continue;
            for (var stack : OreDictionary.getOres(entry.getKey(), false)) {
                if (stack.getItem() instanceof ItemBlock blockItem) {
                    try {
                        var state = blockItem.getBlock().getStateFromMeta(stack.getItemDamage());
                        outputs.add(new Weighted<>(RecipeImportSupport.item(BotaniaRecipeSources.stateItem(state)), entry.getValue()));
                    } catch (RuntimeException failure) {
                        PrototypeEngineering.LOGGER.error("Cannot import Botania ore choice {} ({})", entry.getKey(), stack, failure);
                    }
                    break;
                }
            }
        }
        return outputs;
    }

    public static List<MachineRecipe> marimorphosis(ResourceLocation pool, @Nullable MarimorphosisRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(BotaniaRecipeSources.MOD_ID);
        var byWeights = new Int2ObjectAVLTreeMap<ObjectArrayList<ResourceLocation>>();
        for (var biome : ForgeRegistries.BIOMES.getValuesCollection()) {
            var types = BiomeDictionary.getTypes(biome);
            int mask = 0;
            for (int i = 0; i < STONE_BIOMES.length; i++) {
                if (types.contains(STONE_BIOMES[i])) mask |= 1 << i;
            }
            byWeights.computeIfAbsent(mask, _ -> new ObjectArrayList<>()).add(Objects.requireNonNull(biome.getRegistryName()));
        }
        var stoneKeys = new ObjectArrayList<AEKey>();
        for (var variant : BlockStone.EnumType.values())
            stoneKeys.add(RecipeImportSupport.item(new ItemStack(Blocks.STONE, 1, variant.getMetadata())).what());
        var stones = List.of(new FuzzyInputGroup(stoneKeys, 1));
        var mana = BotaniaRecipeSources.mana(MARIMORPHOSIS_MANA);
        var variants = BiomeStoneVariant.values();
        var recipes = new ObjectArrayList<MachineRecipe>(byWeights.size());
        for (var entry : byWeights.int2ObjectEntrySet()) {
            int mask = entry.getIntKey();
            String source = "marimorphosis/" + mask;
            var id = RecipeImportSupport.id(pool, source);
            var outputs = new ObjectArrayList<Weighted<GenericStack>>(STONE_BIOMES.length);
            for (int i = 0; i < STONE_BIOMES.length; i++) {
                var state = ModFluffBlocks.biomeStoneA.getDefaultState().withProperty(BotaniaStateProps.BIOMESTONE_VARIANT, variants[i]);
                outputs.add(new Weighted<>(RecipeImportSupport.item(BotaniaRecipeSources.stateItem(state)), stoneWeight(mask, i)));
            }
            var recipe = weighted(id, MARIMORPHOSIS_TICKS, mana, stones, outputs);
            var biomes = entry.getValue();
            biomes.sort(Comparator.naturalOrder());
            recipe.addRequirement(EnvironmentConditions.biome(RecipeImportSupport.requirementId(recipe, "biome"),
                biomes.toArray(ResourceLocation[]::new)));
            if (callback != null) {
                var favored = new String[Integer.bitCount(mask)];
                for (int i = 0, j = 0; i < STONE_BIOMES.length; i++) {
                    if ((mask & (1 << i)) != 0) favored[j++] = STONE_BIOMES[i].getName();
                }
                if (!callback.create(recipe, "botania:" + source, MARIMORPHOSIS_MANA, MARIMORPHOSIS_TICKS, favored)) continue;
            }
            recipes.add(recipe.build());
        }
        return recipes;
    }

    private static int stoneWeight(int biomeMask, int index) {
        return (biomeMask & (1 << index)) != 0 ? 12 : 1;
    }

    private static RecipeBuilder weighted(ResourceLocation id, int ticks, List<GenericStack> inputs, List<FuzzyInputGroup> fuzzy,
                                          List<Weighted<GenericStack>> outputs) {
        var recipe = new RecipeBuilder(id, ticks);
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"),
            new ResourceRequirement(inputs, List.of(), List.of(), List.of(), false, ResourceChance.ALWAYS,
                new RandomOutputPool(outputs, 1), fuzzy, List.of())));
        return recipe;
    }

    @FunctionalInterface
    private interface OreCreation {
        boolean create(RecipeBuilder recipe, String sourceId, int mana, int durationTicks, NBTTagCompound oreWeights);
    }
}
