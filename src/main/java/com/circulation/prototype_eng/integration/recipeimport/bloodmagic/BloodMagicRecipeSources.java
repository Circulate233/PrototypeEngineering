package com.circulation.prototype_eng.integration.recipeimport.bloodmagic;

import WayofTime.bloodmagic.alchemyArray.AlchemyArrayEffectBinding;
import WayofTime.bloodmagic.alchemyArray.AlchemyArrayEffectCrafting;
import WayofTime.bloodmagic.api.impl.BloodMagicAPI;
import WayofTime.bloodmagic.api.impl.BloodMagicRecipeRegistrar;
import WayofTime.bloodmagic.api.impl.recipe.RecipeBloodAltar;
import WayofTime.bloodmagic.api.impl.recipe.RecipeSacrificeCraft;
import WayofTime.bloodmagic.core.registry.AlchemyArrayRecipeRegistry;
import WayofTime.bloodmagic.core.registry.AlchemyTableRecipeRegistry;
import WayofTime.bloodmagic.core.registry.LivingArmourDowngradeRecipeRegistry;
import WayofTime.bloodmagic.recipe.alchemyTable.AlchemyTableRecipe;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.AlchemyArrayRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.AlchemyTableRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.AltarRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.BindingRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.LivingArmourDowngradeRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.SacrificeCraftRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.TartaricForgeRecipePool;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.requirement.BloodMagicRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.google.common.hash.Hashing;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class BloodMagicRecipeSources {
    private static final String MOD_ID = "bloodmagic";
    private static final int FORGE_TICKS = 100;
    private static final int ARRAY_TICKS = 200;
    private static final int BINDING_TICKS = 300;

    private BloodMagicRecipeSources() {
    }

    public static List<MachineRecipe> altar(ResourceLocation pool, @Nullable AltarRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return altar(pool, BloodMagicAPI.INSTANCE.getRecipeRegistrar().getAltarRecipes(), callback);
    }

    static List<MachineRecipe> altar(ResourceLocation pool, Iterable<RecipeBloodAltar> nativeRecipes,
                                     @Nullable AltarRecipePool.OnCreate callback) {
        return read(pool, "altar", nativeRecipes, source -> signature(List.of(source.getInput()), source.getOutput(),
            source.getMinimumTier().toInt() + "/" + source.getSyphon() + "/" + source.getConsumeRate() + "/" + source.getDrainRate()),
            (id, source) -> {
                int lp = source.getSyphon();
                int rate = source.getConsumeRate();
                if (source.getInput() == Ingredient.EMPTY) throw new IllegalArgumentException("Altar requires an item input");
                if (lp > 0 && rate == 0) throw new IllegalArgumentException("Altar consumes LP at zero rate");
                var recipe = items(id, lp == 0 ? 1 : Math.ceilDiv(lp, rate), List.of(source.getInput()), source.getOutput());
                addLifeEssence(recipe, lp);
                return recipe;
            }, callback == null ? null : (draft, sourceId, source) -> callback.create(draft, sourceId,
                source.getMinimumTier().toInt(), source.getSyphon(), source.getConsumeRate(), source.getDrainRate()));
    }

    public static List<MachineRecipe> alchemyTable(ResourceLocation pool, @Nullable AlchemyTableRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        var result = new ObjectArrayList<>(read(pool, "alchemy_table", BloodMagicAPI.INSTANCE.getRecipeRegistrar().getAlchemyRecipes(),
            source -> signature(source.getInput(), source.getOutput(),
                source.getMinimumTier() + "/" + source.getSyphon() + "/" + source.getTicks()),
            (id, source) -> {
                var recipe = items(id, source.getTicks(), source.getInput(), source.getOutput());
                addLifeEssence(recipe, source.getSyphon());
                return recipe;
            }, callback == null ? null : (draft, sourceId, source) -> callback.create(draft, sourceId,
                source.getMinimumTier(),
                source.getSyphon(), source.getTicks(), source.getClass().getName(), false)));
        result.addAll(legacyAlchemyTable(pool, AlchemyTableRecipeRegistry.getRecipeList(), callback));
        return result;
    }

    private static List<MachineRecipe> legacyAlchemyTable(ResourceLocation pool, Iterable<AlchemyTableRecipe> nativeRecipes,
                                                         @Nullable AlchemyTableRecipePool.OnCreate callback) {
        return read(pool, "alchemy_table/legacy", nativeRecipes, source -> signature(legacyIngredients(source.getInput()),
            tableOutput(source), source.getClass().getName() + "/" + source.getTierRequired() + "/" + source.getLpDrained()
                + "/" + source.getTicksRequired()),
            (id, source) -> {
                boolean needsAdapter = source.getClass() != AlchemyTableRecipe.class;
                if (needsAdapter && callback == null) return needsAdapter(id, "dynamic alchemy table recipe");
                var inputs = legacyIngredients(source.getInput());
                var recipe = items(id, source.getTicksRequired(), inputs, tableOutput(source));
                addLifeEssence(recipe, source.getLpDrained());
                return recipe;
            }, callback == null ? null : (draft, sourceId, source) -> callback.create(draft, sourceId,
                source.getTierRequired(), source.getLpDrained(), source.getTicksRequired(), source.getClass().getName(),
                source.getClass() != AlchemyTableRecipe.class));
    }

    public static List<MachineRecipe> tartaricForge(ResourceLocation pool, @Nullable TartaricForgeRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return read(pool, "tartaric_forge", BloodMagicAPI.INSTANCE.getRecipeRegistrar().getTartaricForgeRecipes(),
            source -> signature(source.getInput(), source.getOutput(), source.getMinimumSouls() + "/" + source.getSoulDrain()),
            (id, source) -> {
                var recipe = items(id, FORGE_TICKS, source.getInput(), source.getOutput());
                addWill(recipe, source.getMinimumSouls(), source.getSoulDrain());
                return recipe;
            }, callback == null ? null : (draft, sourceId, source) ->
                callback.create(draft, sourceId, source.getMinimumSouls(), source.getSoulDrain()));
    }

    public static List<MachineRecipe> alchemyArray(ResourceLocation pool, @Nullable AlchemyArrayRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        var result = new ObjectArrayList<>(read(pool, "alchemy_array", BloodMagicAPI.INSTANCE.getRecipeRegistrar().getAlchemyArrayRecipes(),
            source -> signature(List.of(source.getInput(), source.getCatalyst()), source.getOutput(), String.valueOf(source.getCircleTexture())),
            (id, source) -> {
                if (source.getOutput().isEmpty() && callback == null) return needsAdapter(id, "alchemy array without an item output");
                return items(id, ARRAY_TICKS, List.of(source.getInput(), source.getCatalyst()), source.getOutput());
            }, callback == null ? null : (draft, sourceId, source) -> callback.create(draft, sourceId,
                ARRAY_TICKS, texture(source.getCircleTexture()), "", source.getOutput().isEmpty())));
        result.addAll(read(pool, "alchemy_array/legacy", legacyArrays(false), ArrayEntry::signature,
            (id, source) -> {
                if (source.requiresAdapter() && callback == null) return needsAdapter(id, "world alchemy array effect " + source.effectId());
                return items(id, source.ticks(), source.inputs(), source.output());
            }, callback == null ? null : (draft, sourceId, source) -> callback.create(draft, sourceId,
                source.ticks(), texture(source.texture()), source.effectId(), source.requiresAdapter())));
        return result;
    }

    public static List<MachineRecipe> binding(ResourceLocation pool, @Nullable BindingRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return read(pool, "binding", legacyArrays(true), ArrayEntry::signature,
            (id, source) -> items(id, source.ticks(), source.inputs(), source.output()),
            callback == null ? null : (draft, sourceId, source) ->
                callback.create(draft, sourceId, source.ticks(), texture(source.texture()), source.effectId()));
    }

    public static List<MachineRecipe> sacrificeCraft(ResourceLocation pool, @Nullable SacrificeCraftRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return sacrificeCraft(pool, BloodMagicAPI.INSTANCE.getRecipeRegistrar(), callback);
    }

    static List<MachineRecipe> sacrificeCraft(ResourceLocation pool, BloodMagicRecipeRegistrar registrar,
                                              @Nullable SacrificeCraftRecipePool.OnCreate callback) {
        return read(pool, "sacrifice_craft", sacrificeRecipes(registrar),
            source -> signature(source.getInput(), source.getOutput(), Double.toString(source.getHealthRequired())),
            (id, source) -> {
                if (source.getHealthRequired() > 0 && callback == null) return needsAdapter(id, "entity health consumption");
                return items(id, 1, source.getInput(), source.getOutput());
            }, callback == null ? null : (draft, sourceId, source) -> callback.create(draft, sourceId, source.getHealthRequired()));
    }

    @SuppressWarnings("unchecked")
    private static Set<RecipeSacrificeCraft> sacrificeRecipes(BloodMagicRecipeRegistrar registrar) {
        try {
            var recipes = BloodMagicRecipeRegistrar.class.getDeclaredField("sacrificeCraftRecipes");
            recipes.setAccessible(true);
            return (Set<RecipeSacrificeCraft>) recipes.get(registrar);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot enumerate Blood Magic sacrifice crafting recipes", failure);
        }
    }

    public static List<MachineRecipe> livingArmourDowngrade(ResourceLocation pool, @Nullable LivingArmourDowngradeRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod(MOD_ID);
        return read(pool, "living_armour_downgrade", LivingArmourDowngradeRecipeRegistry.getRecipeList(),
            source -> signature(legacyIngredients(source.getInput()), source.getKey(),
                source.getRecipeOutput().getUniqueIdentifier() + "/" + source.getRecipeOutput().getUpgradeLevel()),
            (id, source) -> callback == null ? needsAdapter(id, "worn living armour mutation")
                : items(id, 1, legacyIngredients(source.getInput()), ItemStack.EMPTY),
            callback == null ? null : (draft, sourceId, source) -> {
                var upgrade = source.getRecipeOutput();
                return callback.create(draft, sourceId, upgrade.getUniqueIdentifier(),
                    upgrade.getUpgradeLevel(), upgrade.getCostOfUpgrade(), source.getKey().copy());
            });
    }

    private static ItemStack tableOutput(AlchemyTableRecipe source) {
        return source.getClass() == AlchemyTableRecipe.class ? source.getRecipeOutput(List.of()) : ItemStack.EMPTY;
    }

    private static List<ArrayEntry> legacyArrays(boolean binding) {
        var result = new ObjectArrayList<ArrayEntry>();
        for (var array : AlchemyArrayRecipeRegistry.getRecipes().values()) {
            var input = Ingredient.fromStacks(array.getInput().toArray(ItemStack[]::new));
            for (var entry : array.getCatalystMap().entrySet()) {
                var effect = entry.getValue();
                if ((effect instanceof AlchemyArrayEffectBinding) != binding) continue;
                var stack = entry.getKey() == null ? null : entry.getKey().toStack();
                var inputs = stack == null || stack.isEmpty() ? List.of(input) : List.of(input, Ingredient.fromStacks(stack));
                var circle = array.getAlchemyArrayRendererForCatalyst(stack);
                var texture = circle == null ? null : circle.arrayResource;
                if (binding || effect.getClass() == AlchemyArrayEffectCrafting.class) {
                    var craft = (AlchemyArrayEffectCrafting) effect;
                    result.add(new ArrayEntry(inputs, craft.outputStack, binding ? BINDING_TICKS : craft.tickLimit,
                        texture, craft.getKey(), false));
                } else {
                    result.add(new ArrayEntry(inputs, ItemStack.EMPTY, 0, texture, effect.getKey(), true));
                }
            }
        }
        return result;
    }

    private static List<Ingredient> legacyIngredients(List<Object> inputs) {
        var ingredients = new ObjectArrayList<Ingredient>(inputs.size());
        for (var input : inputs) {
            ingredients.add(switch (input) {
                case ItemStack stack -> Ingredient.fromStacks(stack);
                case String ore -> new OreIngredient(ore);
                case List<?> stacks -> {
                    var options = new ItemStack[stacks.size()];
                    for (int i = 0; i < options.length; i++) options[i] = (ItemStack) stacks.get(i);
                    yield Ingredient.fromStacks(options);
                }
                default -> throw new IllegalArgumentException("Unsupported Blood Magic ingredient " + input);
            });
        }
        return ingredients;
    }

    private static RecipeBuilder items(ResourceLocation id, int ticks, List<Ingredient> ingredients, ItemStack output) {
        var groups = new ObjectArrayList<DynamicInputGroup>(ingredients.size());
        for (var ingredient : ingredients) {
            if (ingredient == Ingredient.EMPTY) continue;
            var stacks = ingredient.getMatchingStacks();
            var candidates = new ObjectLinkedOpenHashSet<AEKey>(stacks.length);
            for (var stack : stacks) {
                var key = AEItemKey.of(stack);
                if (key != null) candidates.add(key);
            }
            if (candidates.isEmpty()) throw new IllegalArgumentException("Blood Magic ingredient has no matching stacks");
            var matcher = new NamedResourceMatcher(RecipeImportSupport.id(id, "input/" + groups.size()),
                (candidate, _) -> candidate instanceof AEItemKey item && ingredient.apply(item.getReadOnlyStack()));
            groups.add(new DynamicInputGroup(matcher, candidates.first(), 1, new ObjectArrayList<>(candidates), Integer.MAX_VALUE));
        }
        var recipe = new RecipeBuilder(id, ticks);
        var outputs = output.isEmpty() ? List.<GenericStack>of() : List.of(RecipeImportSupport.item(output));
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"),
            new ResourceRequirement(List.of(), List.of(), List.of(), outputs, false, ResourceChance.ALWAYS, null, List.of(), groups)));
        return recipe;
    }

    private static void addLifeEssence(RecipeBuilder recipe, int amount) {
        if (amount > 0) recipe.addRequirement(BloodMagicRequirements.lifeEssence(
            RecipeImportSupport.requirementId(recipe, "life_essence"), amount, 0, 0, 0));
    }

    private static void addWill(RecipeBuilder recipe, double minimum, double drain) {
        if (!Double.isFinite(minimum) || minimum < 0 || !Double.isFinite(drain) || drain < 0)
            throw new IllegalArgumentException("Invalid Tartaric Forge will requirement");
        if (minimum > 0 || drain > 0) recipe.addRequirement(BloodMagicRequirements.demonWillInput(
            RecipeImportSupport.requirementId(recipe, "demon_will"), BloodMagicRequirements.WillType.DEFAULT,
            drain, Math.max(0, minimum - drain)));
    }

    private static @Nullable RecipeBuilder needsAdapter(ResourceLocation id, String reason) {
        PrototypeEngineering.LOGGER.warn("Skipped Blood Magic recipe {}: an import callback is required for {}", id, reason);
        return null;
    }

    private static String texture(@Nullable ResourceLocation texture) {
        return texture == null ? "" : texture.toString();
    }

    private static String signature(List<Ingredient> inputs, ItemStack output, String metadata) {
        var signature = new StringBuilder(metadata).append('|').append(stackKey(output));
        for (var input : inputs) {
            var keys = new ObjectArrayList<String>();
            for (var stack : input.getMatchingStacks()) keys.add(stackKey(stack));
            keys.sort(Comparator.naturalOrder());
            signature.append('|').append(input.getClass().getName()).append(keys);
        }
        return signature.toString();
    }

    private static String stackKey(ItemStack stack) {
        return stack.writeToNBT(new NBTTagCompound()).toString();
    }

    private static <T> List<MachineRecipe> read(ResourceLocation pool, String kind, Iterable<T> sources,
                                                Function<T, String> signature, BiFunction<ResourceLocation, T, RecipeBuilder> draft,
                                                @Nullable Creation<T> callback) {
        var ordered = new ObjectArrayList<Source<T>>();
        for (var source : sources) {
            try {
                ordered.add(new Source<>(signature.apply(source), source));
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Invalid Blood Magic {} source in pool {}", kind, pool, failure);
            }
        }
        ordered.sort(Comparator.comparing(Source::signature));
        var counts = new Object2IntOpenHashMap<String>();
        var recipes = new ObjectArrayList<MachineRecipe>(ordered.size());
        for (var entry : ordered) {
            String fingerprint = Hashing.sha256().hashUnencodedChars(entry.signature()).toString();
            int duplicate = counts.addTo(fingerprint, 1);
            String sourceId = kind + "/" + fingerprint + (duplicate == 0 ? "" : "/" + duplicate);
            RecipeBuilder recipe;
            try {
                recipe = draft.apply(RecipeImportSupport.id(pool, sourceId), entry.recipe());
            } catch (RuntimeException failure) {
                PrototypeEngineering.LOGGER.error("Rejected Blood Magic {} in pool {}", sourceId, pool, failure);
                continue;
            }
            if (recipe != null && (callback == null || callback.create(recipe, MOD_ID + ":" + sourceId, entry.recipe())))
                recipes.add(recipe.build());
        }
        return recipes;
    }

    @FunctionalInterface
    private interface Creation<T> {
        boolean create(RecipeBuilder recipe, String sourceId, T nativeRecipe);
    }

    private record Source<T>(String signature, T recipe) {
    }

    private record ArrayEntry(List<Ingredient> inputs, ItemStack output, int ticks, @Nullable ResourceLocation texture,
                              String effectId, boolean requiresAdapter) {
        String signature() {
            return BloodMagicRecipeSources.signature(inputs, output, effectId + "/" + ticks + "/" + texture);
        }
    }
}
