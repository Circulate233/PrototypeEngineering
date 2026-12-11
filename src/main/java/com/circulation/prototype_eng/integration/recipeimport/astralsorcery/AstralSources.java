package com.circulation.prototype_eng.integration.recipeimport.astralsorcery;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKey2LongMap;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.AltarRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.GrindstoneRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.InfusionRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.TransmutationRecipePool;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.astralsorcery.StarlightPort;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import hellfirepvp.astralsorcery.common.base.LightOreTransmutations;
import hellfirepvp.astralsorcery.common.constellation.distribution.ConstellationSkyHandler;
import hellfirepvp.astralsorcery.common.crafting.IAltarUpgradeRecipe;
import hellfirepvp.astralsorcery.common.crafting.INighttimeRecipe;
import hellfirepvp.astralsorcery.common.crafting.ItemHandle;
import hellfirepvp.astralsorcery.common.crafting.altar.AbstractAltarRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.AltarRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.AttunementRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.ConstellationRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.TraitRecipe;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipe;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapeMap;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipeSlot;
import hellfirepvp.astralsorcery.common.crafting.infusion.AbstractInfusionRecipe;
import hellfirepvp.astralsorcery.common.crafting.infusion.InfusionRecipeRegistry;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import hellfirepvp.astralsorcery.common.tile.TileStarlightInfuser;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;

public final class AstralSources {
    private AstralSources() {
    }

    public static List<MachineRecipe> altar(ResourceLocation id, @Nullable AltarRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = new ObjectArrayList<AbstractAltarRecipe>();
        for (var level : TileAltar.AltarLevel.values()) sources.addAll(AltarRecipeRegistry.getRecipesForLevel(level));
        return read(id, "altar", sources, AstralSources::altarRecipe, source -> {
            var name = source.getNativeRecipe().getRegistryName();
            return name == null ? source.getNeededLevel().name() + "/" + source.getUniqueRecipeId() : name.toString();
        }, callback == null ? null : callback::create);
    }

    public static List<MachineRecipe> infusion(ResourceLocation id, @Nullable InfusionRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = new ObjectArrayList<>(InfusionRecipeRegistry.recipes);
        sources.addAll(InfusionRecipeRegistry.mtRecipes);
        return read(id, "infusion", sources, AstralSources::infusionRecipe, source -> Integer.toString(source.getUniqueRecipeId()),
            callback == null ? null : callback::create);
    }

    public static List<MachineRecipe> transmutation(ResourceLocation id, @Nullable TransmutationRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = new ObjectArrayList<>(LightOreTransmutations.getRegisteredTransmutations());
        sources.addAll(LightOreTransmutations.mtTransmutations);
        return read(id, "transmutation", sources, AstralSources::transmutationRecipe, _ -> null,
            callback == null ? null : callback::create);
    }

    public static List<MachineRecipe> grindstone(ResourceLocation id, @Nullable GrindstoneRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        return read(id, "grindstone", GrindstoneRecipeRegistry.getValidRecipes(), AstralSources::grindstoneRecipe, _ -> null,
            callback == null ? null : callback::create);
    }

    private static <S> List<MachineRecipe> read(ResourceLocation pool, String machine, Collection<S> sources,
                                                BiFunction<ResourceLocation, S, RecipeBuilder> convert, Function<S, @Nullable String> sourceId,
                                                @Nullable BiPredicate<RecipeBuilder, String> callback) {
        var result = new ObjectArrayList<MachineRecipe>();
        int i = 0;
        for (S source : sources) {
            int index = i++;
            String name = sourceId.apply(source);
            if (name == null) name = machine + "/" + index;
            RecipeBuilder recipe;
            try {
                recipe = convert.apply(RecipeImportSupport.id(pool, machine + "/" + index), source);
            } catch (IllegalArgumentException | ArithmeticException failure) {
                PrototypeEngineering.LOGGER.warn("Skipped Astral Sorcery recipe {} in pool {}: {}", name, pool, failure.getMessage());
                continue;
            }
            if (callback == null || callback.test(recipe, name)) result.add(recipe.build());
        }
        return result;
    }

    static RecipeBuilder altarRecipe(ResourceLocation id, AbstractAltarRecipe source) {
        if (source instanceof IAltarUpgradeRecipe)
            throw new IllegalArgumentException("A native altar block upgrade has no machine output");
        requireStaticOutput(source, AbstractAltarRecipe.class, ShapeMap.class, TileAltar.class);
        var recipe = new RecipeBuilder(id, RecipeImportSupport.duration(source.craftingTickTime()));
        var materials = new Materials(recipe);
        for (var slot : ShapedRecipeSlot.values()) materials.add(source.getNativeRecipe().getExpectedStackHandle(slot));
        if (source instanceof AttunementRecipe attunement) {
            for (var slot : AttunementRecipe.AttunementAltarSlot.values())
                materials.add(attunement.getAttItemHandle(slot));
        }
        if (source instanceof ConstellationRecipe constellation) {
            for (var slot : ConstellationRecipe.ConstellationAtlarSlot.values())
                materials.add(constellation.getCstItemHandle(slot));
        }
        if (source instanceof TraitRecipe trait) {
            for (var slot : TraitRecipe.TraitRecipeSlot.values()) materials.add(trait.getInnerTraitItemHandle(slot));
            trait.getTraitItemHandles().forEach(materials::add);
            var focus = trait.getRequiredConstellation();
            if (focus != null)
                recipe.addRequirement(AstralRequirements.starlightFocus(RecipeImportSupport.requirementId(recipe, "focus"), focus.getUnlocalizedName()));
        }
        if (source instanceof INighttimeRecipe) {
            recipe.addRequirement(RecipeRequirements.CONDITION.requirement(RecipeImportSupport.requirementId(recipe, "night"),
                (process, _) -> {
                    var lifecycle = process.owner().lifecycle();
                    return lifecycle != null && ConstellationSkyHandler.getInstance().isNight(lifecycle.host().world())
                        ? ProcessResult.SUCCESS : ProcessResult.blocked(new TextComponentTranslation("recipe.prototype_eng.starlight.night"));
                }));
        }
        materials.finish(source.getOutputForMatching());
        starlight(recipe, source.getPassiveStarlightRequired());
        return recipe;
    }

    static RecipeBuilder infusionRecipe(ResourceLocation id, AbstractInfusionRecipe source) {
        requireStaticOutput(source, AbstractInfusionRecipe.class, TileStarlightInfuser.class);
        var recipe = new RecipeBuilder(id, RecipeImportSupport.duration(source.craftingTickTime()));
        var materials = new Materials(recipe);
        materials.add(source.getInput());
        materials.finish(source.getOutputForMatching());
        int pools = TileStarlightInfuser.offsetsLiquidStarlight.length;
        int bucket = 1_000;
        var present = RecipeImportSupport.fluid(new FluidStack(BlocksAS.fluidLiquidStarlight, pools * bucket));
        recipe.addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(RecipeImportSupport.requirementId(recipe, "infusion_bath"),
            new ResourcePresenceRequirement(List.of(present))));
        double chance = source.getLiquidStarlightConsumptionChance();
        if (!Double.isFinite(chance) || chance < 0 || chance > 1)
            throw new IllegalArgumentException("Invalid infusion bath consumption chance");
        if (chance == 0) return recipe;
        int rolls = source.doesConsumeMultiple() ? pools : 1;
        double percent = 100 * (rolls == 1 ? 1 - Math.pow(1 - chance, pools) : chance);
        List<GenericStack> charge = List.of(new GenericStack(present.what(), bucket));
        for (int roll = 0; roll < rolls; roll++) {
            var liquid = new ResourceRequirement(charge, List.of(), List.of(), List.of(), false,
                new ResourceChance(percent, null), null, List.of(), List.of());
            recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "liquid_starlight"), liquid));
        }
        return recipe;
    }

    static RecipeBuilder transmutationRecipe(ResourceLocation id, LightOreTransmutations.Transmutation source) {
        var block = source.getInputAsBlock();
        var item = Item.getItemFromBlock(block);
        var samples = new ObjectArrayList<ItemStack>();
        var metadata = new IntOpenHashSet(4);
        boolean hasSubtypes = item.getHasSubtypes();
        for (var state : block.getBlockState().getValidStates()) {
            if (!source.matchesInput(state)) continue;
            var stack = new ItemStack(item, 1, hasSubtypes ? block.getMetaFromState(state) : 0);
            if (stack.isEmpty()) continue;
            int damage = stack.getMetadata();
            if (metadata.add(damage) && source.matchesInput(block.getStateFromMeta(damage))) samples.add(stack);
            if (!hasSubtypes) break;
        }
        if (samples.isEmpty()) throw new IllegalArgumentException("The source block state has no matching item form");
        var recipe = new RecipeBuilder(id, 20);
        var materials = new Materials(recipe);
        materials.add(new ItemHandle(samples.toArray(ItemStack[]::new)));
        materials.finish(source.getOutputDisplayStack());
        starlight(recipe, Math.toIntExact(RecipeImportSupport.energy(source.getCost() * StarlightPort.POINTS_PER_BEAM_UNIT)));
        var focus = source.getRequiredType();
        if (focus != null)
            recipe.addRequirement(AstralRequirements.starlightFocus(RecipeImportSupport.requirementId(recipe, "focus"), focus.getUnlocalizedName()));
        return recipe;
    }

    static RecipeBuilder grindstoneRecipe(ResourceLocation id, GrindstoneRecipe source) {
        var recipe = new RecipeBuilder(id, 20);
        var materials = new Materials(recipe);
        materials.add(source.getInputForRender());
        GenericStack preview = RecipeImportSupport.item(source.getOutputForMatching());
        materials.finish(source.getOutputForMatching());
        recipe.onResults((process, inputs, outputs) -> {
            long parallel = RecipeParallelism.effective(process);
            var matching = new ObjectArrayList<GenericStack>();
            long remaining = parallel;
            for (var input : inputs) {
                if (!(input.what() instanceof AEItemKey item) || !source.matches(item.toStack(1))) continue;
                var used = Math.min(remaining, input.amount());
                matching.add(new GenericStack(item, used));
                remaining -= used;
                if (remaining == 0) break;
            }
            if (remaining != 0 || !removePreview(outputs, preview.what(), Math.multiplyExact(preview.amount(), parallel)))
                return;
            var result = new AEKey2LongMap.OpenHashMap();
            for (var input : matching) {
                var item = (AEItemKey) input.what();
                for (long attempt = 0; attempt < input.amount(); attempt++) {
                    var stack = item.toStack(1);
                    var outcome = source.grind(stack);
                    switch (outcome.getType()) {
                        case FAIL_SILENT -> result.addTo(item, 1);
                        case SUCCESS -> {
                            var product = RecipeImportSupport.item(stack);
                            result.addTo(product.what(), product.amount());
                        }
                        case ITEMCHANGE -> {
                            var product = RecipeImportSupport.item(outcome.getStack());
                            result.addTo(product.what(), product.amount());
                        }
                        case FAIL_BREAK_ITEM -> {
                        }
                    }
                }
            }
            result.forEachEntry((key, amount) -> outputs.add(new GenericStack(key, amount)));
        });
        return recipe;
    }

    private static boolean removePreview(List<GenericStack> outputs, AEKey key, long amount) {
        long available = 0;
        for (var stack : outputs) {
            if (key.equals(stack.what())) available = Math.addExact(available, stack.amount());
        }
        if (available < amount) return false;
        var entries = outputs.listIterator();
        while (amount > 0 && entries.hasNext()) {
            var stack = entries.next();
            if (!key.equals(stack.what())) continue;
            long remove = Math.min(amount, stack.amount());
            amount -= remove;
            if (stack.amount() == remove) entries.remove();
            else entries.set(new GenericStack(key, stack.amount() - remove));
        }
        return true;
    }

    private static void requireStaticOutput(Object source, Class<?> base, Class<?>... parameters) {
        try {
            if (source.getClass().getMethod("getOutput", parameters).getDeclaringClass() != base)
                throw new IllegalArgumentException("The source crafts a dynamic result with its native block entity");
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("Missing Astral Sorcery output method", failure);
        }
    }

    private static void starlight(RecipeBuilder recipe, int amount) {
        if (amount > 0)
            recipe.addRequirement(AstralRequirements.starlight(RecipeImportSupport.requirementId(recipe, "starlight"), amount, 0, 0, 0));
    }

    private static final class Materials {
        private final RecipeBuilder recipe;
        private final ObjectArrayList<GenericStack> fixed = new ObjectArrayList<>();
        private final ObjectArrayList<DynamicInputGroup> groups = new ObjectArrayList<>();

        private Materials(RecipeBuilder recipe) {
            this.recipe = recipe;
        }

        private void add(@Nullable ItemHandle handle) {
            if (handle == null || handle == ItemHandle.EMPTY) return;
            var liquid = handle.getFluidTypeAndAmount();
            if (liquid != null) {
                fixed.add(RecipeImportSupport.fluid(liquid));
                return;
            }
            var candidates = new ObjectArrayList<AEKey>();
            for (var stack : handle.getApplicableItems()) {
                var key = AEItemKey.of(stack);
                if (key != null && !candidates.contains(key)) candidates.add(key);
            }
            if (candidates.isEmpty()) throw new IllegalArgumentException("An item ingredient has no display candidate");
            var matcher = new NamedResourceMatcher(RecipeImportSupport.id(recipe.id(), "ingredient/" + groups.size()),
                (candidate, _) -> candidate instanceof AEItemKey item && handle.matchCrafting(item.toStack(1)));
            groups.add(new DynamicInputGroup(matcher, candidates.getFirst(), 1, candidates, Integer.MAX_VALUE));
        }

        private void finish(ItemStack output) {
            if (fixed.isEmpty() && groups.isEmpty())
                throw new IllegalArgumentException("The source recipe has no input materials");
            var payload = new ResourceRequirement(fixed, List.of(), List.of(), List.of(RecipeImportSupport.item(output)),
                false, ResourceChance.ALWAYS, null, List.of(), groups);
            recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"), payload));
        }
    }
}
