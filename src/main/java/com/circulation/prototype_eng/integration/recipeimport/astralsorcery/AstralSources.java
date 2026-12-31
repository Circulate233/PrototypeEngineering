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
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.LightwellRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.TransmutationRecipePool;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.probability.ChanceMath;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.process.RecipeParallelism;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.integration.astralsorcery.StarlightPort;
import com.circulation.prototype_eng.integration.astralsorcery.StarlightRequirements;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RecipeSourceOrder;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import hellfirepvp.astralsorcery.common.base.LightOreTransmutations;
import hellfirepvp.astralsorcery.common.base.WellLiquefaction;
import hellfirepvp.astralsorcery.common.block.network.BlockCollectorCrystalBase.CollectorCrystalType;
import hellfirepvp.astralsorcery.common.constellation.IConstellation;
import hellfirepvp.astralsorcery.common.crafting.IAltarUpgradeRecipe;
import hellfirepvp.astralsorcery.common.crafting.INighttimeRecipe;
import hellfirepvp.astralsorcery.common.crafting.ItemHandle;
import hellfirepvp.astralsorcery.common.crafting.altar.AbstractAltarRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.AltarRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.AttunementRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.CapeAttunementRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.CollectorCrystalRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.ConstellationPaperRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.ConstellationRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.CrystalToolRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.LensRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.PrismLensRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.ResonatorLiquidRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.ResonatorStructureRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.SextantUpgradeRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.TraitRecipe;
import hellfirepvp.astralsorcery.common.crafting.altar.recipes.WandAttunementRecipe;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipe;
import hellfirepvp.astralsorcery.common.crafting.grindstone.GrindstoneRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapeMap;
import hellfirepvp.astralsorcery.common.crafting.helper.ShapedRecipeSlot;
import hellfirepvp.astralsorcery.common.crafting.infusion.AbstractInfusionRecipe;
import hellfirepvp.astralsorcery.common.crafting.infusion.InfusionRecipeRegistry;
import hellfirepvp.astralsorcery.common.crafting.infusion.recipes.InfusionRecipeChargeTool;
import hellfirepvp.astralsorcery.common.item.block.ItemCollectorCrystal;
import hellfirepvp.astralsorcery.common.item.crystal.CrystalProperties;
import hellfirepvp.astralsorcery.common.item.crystal.ToolCrystalProperties;
import hellfirepvp.astralsorcery.common.item.crystal.base.ItemTunedCrystalBase;
import hellfirepvp.astralsorcery.common.item.tool.ChargedCrystalToolBase;
import hellfirepvp.astralsorcery.common.item.tool.ItemCrystalSword;
import hellfirepvp.astralsorcery.common.item.tool.ItemCrystalToolBase;
import hellfirepvp.astralsorcery.common.item.tool.ItemSkyResonator;
import hellfirepvp.astralsorcery.common.item.tool.sextant.ItemSextant;
import hellfirepvp.astralsorcery.common.item.wearable.ItemCape;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import hellfirepvp.astralsorcery.common.tile.TileStarlightInfuser;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

public final class AstralSources {
    private static final int LIGHTWELL_TICKS = 20;

    private AstralSources() {
    }

    public static List<MachineRecipe> altar(ResourceLocation id, @Nullable AltarRecipePool.OnCreate callback) {
        return altar(id, false, callback == null ? null : (recipe, name, _) -> callback.create(recipe, name));
    }

    public static List<MachineRecipe> altarWithDetails(ResourceLocation id, AltarRecipePool.OnCreateWithDetails callback) {
        return altar(id, true, (recipe, name, source) -> callback.create(recipe, name, source.getNeededLevel().name(),
            source.getPassiveStarlightRequired(), source instanceof INighttimeRecipe, altarFocus(source), upgradeLevel(source),
            source.getOutputForMatching().copy(), altarNeedsAdapter(source)));
    }

    private static List<MachineRecipe> altar(ResourceLocation id, boolean allowAdapter,
                                             @Nullable RegisteredRecipeImports.Creation<AbstractAltarRecipe> callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = new ObjectArrayList<AbstractAltarRecipe>();
        for (var level : TileAltar.AltarLevel.values()) sources.addAll(AltarRecipeRegistry.getRecipesForLevel(level));
        return read(id, "altar", sources, (recipe, source) -> altarRecipe(recipe, source, allowAdapter), source -> {
            var name = source.getNativeRecipe().getRegistryName();
            return name == null ? identity(source) : name.toString();
        }, callback);
    }

    public static List<MachineRecipe> infusion(ResourceLocation id, @Nullable InfusionRecipePool.OnCreate callback) {
        return infusion(id, false, callback == null ? null : (recipe, name, _) -> callback.create(recipe, name));
    }

    public static List<MachineRecipe> infusionWithDetails(ResourceLocation id, InfusionRecipePool.OnCreateWithDetails callback) {
        return infusion(id, true, (recipe, name, source) -> callback.create(recipe, name,
            TileStarlightInfuser.offsetsLiquidStarlight.length, source.getLiquidStarlightConsumptionChance(),
            source.doesConsumeMultiple(), source.canBeSupportedByChalice(), source.getOutputForMatching().copy(), infusionNeedsAdapter(source)));
    }

    private static List<MachineRecipe> infusion(ResourceLocation id, boolean allowAdapter,
                                                @Nullable RegisteredRecipeImports.Creation<AbstractInfusionRecipe> callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = new ObjectArrayList<>(InfusionRecipeRegistry.recipes);
        sources.addAll(InfusionRecipeRegistry.mtRecipes);
        return read(id, "infusion", sources, (recipe, source) -> infusionRecipe(recipe, source, allowAdapter),
            AstralSources::identity, callback);
    }

    public static List<MachineRecipe> transmutation(ResourceLocation id, @Nullable TransmutationRecipePool.OnCreate callback) {
        return transmutation(id, callback == null ? null : (recipe, name, _) -> callback.create(recipe, name));
    }

    public static List<MachineRecipe> transmutationWithDetails(ResourceLocation id, TransmutationRecipePool.OnCreateWithDetails callback) {
        return transmutation(id, (recipe, name, source) -> callback.create(recipe, name, source.getCost(), transmutationCost(source),
            focusName(source.getRequiredType()), source.getInputDisplayStack().copy(), source.getOutput()));
    }

    private static List<MachineRecipe> transmutation(ResourceLocation id,
                                                     @Nullable RegisteredRecipeImports.Creation<LightOreTransmutations.Transmutation> callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = new ObjectArrayList<>(LightOreTransmutations.getRegisteredTransmutations());
        sources.addAll(LightOreTransmutations.mtTransmutations);
        return read(id, "transmutation", sources, AstralSources::transmutationRecipe, AstralSources::identity, callback);
    }

    public static List<MachineRecipe> grindstone(ResourceLocation id, @Nullable GrindstoneRecipePool.OnCreate callback) {
        return grindstone(id, callback == null ? null : (recipe, name, _) -> callback.create(recipe, name));
    }

    public static List<MachineRecipe> grindstoneWithDetails(ResourceLocation id, GrindstoneRecipePool.OnCreateWithDetails callback) {
        return grindstone(id, (recipe, name, source) -> callback.create(recipe, name, source.getChanceToDoubleOutput(),
            source.getOutputForMatching().copy()));
    }

    private static List<MachineRecipe> grindstone(ResourceLocation id,
                                                  @Nullable RegisteredRecipeImports.Creation<GrindstoneRecipe> callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        return read(id, "grindstone", GrindstoneRecipeRegistry.getValidRecipes(), AstralSources::grindstoneRecipe, AstralSources::identity, callback);
    }

    public static List<MachineRecipe> lightwell(ResourceLocation id, @Nullable LightwellRecipePool.OnCreate callback) {
        RecipeImportSupport.requireMod("astralsorcery");
        var sources = RecipeOwnerCalls.call(AstralSources::lightwellSources);
        return RegisteredRecipeImports.read("astralsorcery", id, "lightwell", sources, source ->
                RegisteredRecipeImports.stackKey(source.catalyst) + "|" + source.producing.getName(),
            AstralSources::lightwellRecipe, callback == null ? null : (recipe, name, source) ->
                callback.create(recipe, name, source.catalyst.copy(), new FluidStack(source.producing, 1),
                    source.productionMultiplier, source.shatterMultiplier, source.catalystColor == null ? 0 : source.catalystColor.getRGB()));
    }

    static List<WellLiquefaction.LiquefactionEntry> lightwellSources() {
        var sources = WellLiquefaction.getRegisteredLiquefactions();
        sources.addAll(WellLiquefaction.mtLiquefactions.values());
        sources.removeIf(source -> WellLiquefaction.getLiquefactionEntry(source.catalyst) != source);
        return sources;
    }

    private static <S> List<MachineRecipe> read(ResourceLocation pool, String machine, Collection<S> sources,
                                                BiFunction<ResourceLocation, S, RecipeBuilder> convert, Function<S, @Nullable String> sourceId,
                                                @Nullable RegisteredRecipeImports.Creation<S> callback) {
        var result = new ObjectArrayList<MachineRecipe>();
        for (S source : sources) {
            final String name;
            RecipeBuilder recipe;
            try {
                name = Objects.requireNonNull(sourceId.apply(source), "Astral recipe source has no stable identity");
                recipe = convert.apply(RecipeImportSupport.id(pool, machine + "/" + new RecipeSourceOrder().key(name).fingerprint()), source);
            } catch (IllegalArgumentException | ArithmeticException failure) {
                PrototypeEngineering.LOGGER.warn("Skipped Astral Sorcery recipe {} in pool {}: {}", source.getClass().getName(), pool, failure.getMessage());
                continue;
            }
            if (callback == null || callback.create(recipe, name, source)) result.add(recipe.build());
        }
        return RecipeImportSupport.distinct(result);
    }

    private static RecipeSourceOrder.Key handleIdentity(RecipeSourceOrder order, @Nullable ItemHandle handle) {
        return handle == null || handle == ItemHandle.EMPTY ? order.key()
            : order.key(order.stacks(handle.getApplicableItems()), handle.getFluidTypeAndAmount());
    }

    private static String identity(Object source) {
        var order = new RecipeSourceOrder();
        var inputs = new ObjectArrayList<Object>();
        if (source instanceof AbstractAltarRecipe altar) {
            for (var slot : ShapedRecipeSlot.values()) inputs.add(handleIdentity(order, altar.getNativeRecipe().getExpectedStackHandle(slot)));
            if (altar instanceof AttunementRecipe recipe)
                for (var slot : AttunementRecipe.AttunementAltarSlot.values()) inputs.add(handleIdentity(order, recipe.getAttItemHandle(slot)));
            if (altar instanceof ConstellationRecipe recipe)
                for (var slot : ConstellationRecipe.ConstellationAtlarSlot.values()) inputs.add(handleIdentity(order, recipe.getCstItemHandle(slot)));
            if (altar instanceof TraitRecipe recipe) {
                for (var slot : TraitRecipe.TraitRecipeSlot.values()) inputs.add(handleIdentity(order, recipe.getInnerTraitItemHandle(slot)));
                recipe.getTraitItemHandles().forEach(handle -> inputs.add(handleIdentity(order, handle)));
            }
            return order.key(source.getClass().getName(), inputs, altar.getNeededLevel(), altar.craftingTickTime(),
                altar.getPassiveStarlightRequired(), altar.getOutputForMatching(), altarFocus(altar), upgradeLevel(altar), altar instanceof INighttimeRecipe).fingerprint();
        }
        if (source instanceof AbstractInfusionRecipe infusion)
            return order.key(source.getClass().getName(), handleIdentity(order, infusion.getInput()), infusion.getOutputForMatching(),
                infusion.craftingTickTime(), infusion.getLiquidStarlightConsumptionChance(), infusion.doesConsumeMultiple()).fingerprint();
        if (source instanceof GrindstoneRecipe grindstone)
            return order.key(source.getClass().getName(), handleIdentity(order, grindstone.getInputForRender()),
                grindstone.getOutputForMatching(), grindstone.getChanceToDoubleOutput()).fingerprint();
        if (source instanceof LightOreTransmutations.Transmutation transmutation)
            return order.key(source.getClass().getName(), transmutation.getInputDisplayStack(), transmutation.getOutputDisplayStack(),
                transmutation.getCost(), focusName(transmutation.getRequiredType())).fingerprint();
        throw new IllegalArgumentException("Unsupported Astral recipe identity: " + source.getClass());
    }

    static RecipeBuilder altarRecipe(ResourceLocation id, AbstractAltarRecipe source, boolean allowAdapter) {
        boolean needsAdapter = altarNeedsAdapter(source);
        if (needsAdapter && !allowAdapter)
            throw new IllegalArgumentException("The recipe needs a detailed import callback to define its machine output");
        var recipe = new RecipeBuilder(id, RecipeImportSupport.duration(source.craftingTickTime()));
        var materials = new Materials(recipe);
        for (var slot : ShapedRecipeSlot.values()) {
            var handle = source.getNativeRecipe().getExpectedStackHandle(slot);
            if (handle != null && source.getClass() == SextantUpgradeRecipe.class && slot == ShapedRecipeSlot.LOWER_CENTER) {
                materials.add(handle, stack -> !ItemSextant.isAdvanced(stack) && handle.matchCrafting(stack));
            } else {
                materials.add(handle);
            }
        }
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
        }
        var focus = altarFocus(source);
        if (focus != null)
            recipe.addRequirement(AstralRequirements.starlightFocus(RecipeImportSupport.requirementId(recipe, "focus"), focus));
        if (source instanceof INighttimeRecipe) {
            recipe.addRequirement(RecipeRequirements.CONDITION.requirement(RecipeImportSupport.requirementId(recipe, "night"), StarlightRequirements.night()));
        }
        ItemStack output;
        if (source instanceof IAltarUpgradeRecipe upgrade) {
            materials.add(new ItemHandle(altarStack(source.getNeededLevel())));
            output = altarStack(upgrade.getLevelUpgradingTo());
        } else if (needsAdapter) {
            output = ItemStack.EMPTY;
        } else {
            output = intrinsicAltarOutput(source) ? source.getOutput(new ShapeMap(), null) : source.getOutputForMatching();
        }
        materials.finish(output);
        var slot = dynamicAltarSlot(source);
        if (slot != null) {
            var center = Objects.requireNonNull(source.getNativeRecipe().getExpectedStackHandle(slot), "Missing dynamic altar input");
            var preview = RecipeImportSupport.item(output);
            Predicate<ItemStack> matches = source.getClass() == SextantUpgradeRecipe.class
                ? stack -> center.matchCrafting(stack) && !ItemSextant.isAdvanced(stack) : center::matchCrafting;
            var transform = altarTransform(source, output);
            recipe.onResults((process, inputs, outputs) -> replaceItemResults(process, inputs, outputs, preview, matches, transform));
        } else if (source.getClass() == CrystalToolRecipe.class) {
            var preview = RecipeImportSupport.item(output);
            recipe.onResults((process, inputs, outputs) -> replaceCrystalToolResults(process, inputs, outputs, preview, source));
        }
        starlight(recipe, source.getPassiveStarlightRequired());
        return recipe;
    }

    // The converter receives a private copy of the consumed stack, including its original NBT.
    private static BiFunction<AEItemKey, ItemStack, ItemStack> altarTransform(AbstractAltarRecipe source, ItemStack output) {
        var type = source.getClass();
        if (type == LensRecipe.class || type == PrismLensRecipe.class)
            return (_, stack) -> lensOutput(output.copy(), stack, type == LensRecipe.class);
        if (type == CollectorCrystalRecipe.class) {
            var collectorType = output.getItem() == Item.getItemFromBlock(BlocksAS.celestialCollectorCrystal)
                ? CollectorCrystalType.CELESTIAL_CRYSTAL : CollectorCrystalType.ROCK_CRYSTAL;
            return (_, stack) -> collectorOutput(output.copy(), stack, collectorType);
        }
        if (type == SextantUpgradeRecipe.class) return (_, stack) -> {
            ItemSextant.setAdvanced(stack);
            return stack;
        };
        if (type == CapeAttunementRecipe.class) {
            var constellation = Objects.requireNonNull(ItemCape.getAttunedConstellation(output), "Missing cape output constellation");
            return (_, stack) -> {
                if (!(stack.getItem() instanceof ItemCape)) return output.copy();
                ItemCape.setAttunedConstellation(stack, constellation);
                return stack;
            };
        }
        if (type == ResonatorLiquidRecipe.class) return (_, stack) -> {
            if (!(stack.getItem() instanceof ItemSkyResonator)) return output.copy();
            ItemSkyResonator.setEnhanced(stack);
            ItemSkyResonator.setUpgradeUnlocked(stack, ItemSkyResonator.ResonatorUpgrade.FLUID_FIELDS);
            return stack;
        };
        throw new IllegalArgumentException("Missing dynamic altar output for " + type.getName());
    }

    static RecipeBuilder infusionRecipe(ResourceLocation id, AbstractInfusionRecipe source, boolean allowAdapter) {
        boolean needsAdapter = infusionNeedsAdapter(source);
        if (needsAdapter && !allowAdapter)
            throw new IllegalArgumentException("The recipe needs a detailed import callback to define its machine output");
        var recipe = new RecipeBuilder(id, RecipeImportSupport.duration(source.craftingTickTime()));
        var materials = new Materials(recipe);
        materials.add(source.getInput());
        var preview = needsAdapter ? ItemStack.EMPTY : source.getOutputForMatching();
        materials.finish(preview);
        if (source.getClass() == InfusionRecipeChargeTool.class) {
            var product = RecipeImportSupport.item(preview);
            Predicate<ItemStack> matches = source.getInput()::matchCrafting;
            BiFunction<AEItemKey, ItemStack, ItemStack> charge = (_, stack) -> chargeTool(preview, stack);
            recipe.onResults((process, inputs, outputs) -> replaceItemResults(process, inputs, outputs, product, matches, charge));
        }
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

    static ItemStack chargeTool(ItemStack preview, ItemStack stack) {
        var output = preview.copy();
        var item = stack.getItem();
        ToolCrystalProperties properties;
        if (item instanceof ChargedCrystalToolBase) properties = ChargedCrystalToolBase.getToolProperties(stack);
        else if (item instanceof ItemCrystalToolBase) properties = ItemCrystalToolBase.getToolProperties(stack);
        else if (item instanceof ItemCrystalSword) properties = ItemCrystalSword.getToolProperties(stack);
        else return output;
        output.setTagCompound(stack.getTagCompound());
        ChargedCrystalToolBase.applyToolProperties(output, new ToolCrystalProperties(properties.getSize(), properties.getPurity(),
            Math.max(100, properties.getCollectiveCapability()), properties.getFracturation(), properties.getSizeOverride()));
        if (item instanceof ChargedCrystalToolBase) ChargedCrystalToolBase.removeChargeRevertCounter(output);
        return output;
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
        starlight(recipe, transmutationCost(source));
        var focus = source.getRequiredType();
        if (focus != null)
            recipe.addRequirement(AstralRequirements.starlightFocus(RecipeImportSupport.requirementId(recipe, "focus"), focus.getUnlocalizedName()));
        return recipe;
    }

    static RecipeBuilder lightwellRecipe(ResourceLocation id, WellLiquefaction.LiquefactionEntry source) {
        float production = source.productionMultiplier;
        float shatter = source.shatterMultiplier;
        if (!Float.isFinite(production) || production <= 0 || !Float.isFinite(shatter) || shatter < 0 || shatter * 1000 >= Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid lightwell production or shatter multiplier");
        var recipe = new RecipeBuilder(id, LIGHTWELL_TICKS);
        var catalyst = RecipeImportSupport.item(source.catalyst);
        var catalystItem = source.catalyst.getItem();
        int catalystMetadata = source.catalyst.getMetadata();
        var matcher = new NamedResourceMatcher(RecipeImportSupport.id(id, "catalyst"),
            (candidate, _) -> candidate instanceof AEItemKey item && catalystItem.equals(item.getItem())
                && catalystMetadata == item.getReadOnlyStack().getMetadata());
        var group = new DynamicInputGroup(matcher, catalyst.what(), 1, List.of(catalyst.what()), Integer.MAX_VALUE);
        var liquid = RecipeImportSupport.fluid(new FluidStack(source.producing, 1)).what();
        starlight(recipe, LIGHTWELL_TICKS * StarlightPort.POINTS_PER_BEAM_UNIT);
        double shatterRate = 1.0 / (1 + (int) (shatter * 1000));
        double expectedTicks = -Math.expm1(LIGHTWELL_TICKS * Math.log1p(-shatterRate)) / shatterRate;
        long indicativeAmount = Math.max(1, RecipeImportSupport.energy(Math.floor(expectedTicks * production)));
        recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"),
            new ResourceRequirement(List.of(), List.of(), List.of(), List.of(new GenericStack(liquid, indicativeAmount)),
                false, ResourceChance.ALWAYS, null, List.of(), List.of(group))));
        recipe.onResults((process, inputs, outputs) -> {
            int unmatched = RecipeParallelism.effective(process);
            boolean replaceFluid = removePreview(outputs, liquid, Math.multiplyExact(indicativeAmount, unmatched));
            var random = process.random("astral_lightwell_catalyst");
            var tuning = process.probabilityTuning();
            long activeTicks = 0;
            for (var input : inputs) {
                if (!matcher.matches(input.what(), null)) continue;
                int used = (int) Math.min(unmatched, input.amount());
                int remaining = used;
                for (int tick = 0; tick < LIGHTWELL_TICKS && remaining > 0; tick++) {
                    activeTicks += remaining;
                    remaining -= (int) ChanceMath.sampleTimes(random, remaining, shatterRate * 100, tuning);
                }
                if (remaining > 0) outputs.add(new GenericStack(input.what(), remaining));
                unmatched -= used;
                if (unmatched == 0) break;
            }
            if (replaceFluid) {
                double amount = activeTicks * (double) production;
                long integral = RecipeImportSupport.energy(Math.floor(amount));
                if (random.nextDouble() < amount - integral) integral = Math.incrementExact(integral);
                if (integral > 0) outputs.add(new GenericStack(liquid, integral));
            }
        });
        return recipe;
    }

    static ItemStack lensOutput(ItemStack output, ItemStack crystal, boolean scalesWithSize) {
        var properties = CrystalProperties.getCrystalProperties(crystal);
        CrystalProperties.applyCrystalProperties(output, properties);
        if (scalesWithSize) output.setCount(Math.max(1, properties.getSize() / 80));
        return output;
    }

    static ItemStack collectorOutput(ItemStack output, ItemStack crystal, CollectorCrystalType type) {
        if (crystal.isEmpty() || !(crystal.getItem() instanceof ItemTunedCrystalBase)) return ItemStack.EMPTY;
        var constellation = ItemTunedCrystalBase.getMainConstellation(crystal);
        var trait = ItemTunedCrystalBase.getTrait(crystal);
        var properties = CrystalProperties.getCrystalProperties(crystal);
        if (constellation == null || properties == null) return ItemStack.EMPTY;
        ItemCollectorCrystal.setConstellation(output, constellation);
        ItemCollectorCrystal.setTraitConstellation(output, trait);
        CrystalProperties.applyCrystalProperties(output, properties);
        ItemCollectorCrystal.setType(output, type);
        return output;
    }

    static RecipeBuilder grindstoneRecipe(ResourceLocation id, GrindstoneRecipe source) {
        var recipe = new RecipeBuilder(id, 20);
        var materials = new Materials(recipe);
        materials.add(source.getInputForRender());
        GenericStack preview = RecipeImportSupport.item(source.getOutputForMatching());
        materials.finish(source.getOutputForMatching());
        recipe.onResults((process, inputs, outputs) -> replaceItemResults(process, inputs, outputs, preview, source::matches, (key, stack) -> {
            var outcome = source.grind(stack);
            return switch (outcome.getType()) {
                case FAIL_SILENT -> key.toStack(1);
                case SUCCESS -> stack;
                case ITEMCHANGE -> outcome.getStack();
                case FAIL_BREAK_ITEM -> ItemStack.EMPTY;
            };
        }));
        return recipe;
    }

    private static void replaceItemResults(RecipeProcess process, List<GenericStack> inputs, List<GenericStack> outputs,
                                           GenericStack preview, Predicate<ItemStack> matches,
                                           BiFunction<AEItemKey, ItemStack, ItemStack> convert) {
        int parallel = RecipeParallelism.effective(process);
        var matching = new ObjectArrayList<GenericStack>();
        long remaining = parallel;
        for (var input : inputs) {
            if (!(input.what() instanceof AEItemKey item) || !matches.test(item.toStack(1))) continue;
            long used = Math.min(remaining, input.amount());
            matching.add(new GenericStack(item, used));
            remaining -= used;
            if (remaining == 0) break;
        }
        if (remaining != 0 || !removePreview(outputs, preview.what(), Math.multiplyExact(preview.amount(), parallel))) return;
        var results = new AEKey2LongMap.OpenHashMap();
        for (var input : matching) {
            var item = (AEItemKey) input.what();
            for (long attempt = 0; attempt < input.amount(); attempt++) {
                var output = convert.apply(item, item.toStack(1));
                if (output.isEmpty()) continue;
                var product = RecipeImportSupport.item(output);
                results.addTo(product.what(), product.amount());
            }
        }
        results.forEachEntry((key, amount) -> outputs.add(new GenericStack(key, amount)));
    }

    private static void replaceCrystalToolResults(RecipeProcess process, List<GenericStack> inputs, List<GenericStack> outputs,
                                                  GenericStack preview, AbstractAltarRecipe source) {
        int parallel = RecipeParallelism.effective(process);
        if (!removePreview(outputs, preview.what(), Math.multiplyExact(preview.amount(), parallel))) return;
        var slots = ShapedRecipeSlot.values();
        var handles = new ItemHandle[slots.length];
        for (var slot : slots) handles[slot.ordinal()] = source.getNativeRecipe().getExpectedStackHandle(slot);
        var stacks = new ItemStack[inputs.size()];
        var amounts = new long[inputs.size()];
        for (int index = 0; index < inputs.size(); index++) {
            var input = inputs.get(index);
            if (input.what() instanceof AEItemKey item) {
                stacks[index] = item.toStack(1);
                amounts[index] = input.amount();
            }
        }
        var shape = new ShapeMap();
        var results = new AEKey2LongMap.OpenHashMap();
        for (int attempt = 0; attempt < parallel; attempt++) {
            for (var slot : slots) {
                var handle = handles[slot.ordinal()];
                if (handle == null || handle == ItemHandle.EMPTY || handle.getFluidTypeAndAmount() != null) continue;
                int index = 0;
                while (index < stacks.length && (amounts[index] == 0 || !handle.matchCrafting(stacks[index]))) index++;
                if (index == stacks.length)
                    throw new IllegalStateException("Cannot match consumed crystal tool materials for " + process.recipe().id());
                amounts[index]--;
                shape.put(slot, new ItemHandle(stacks[index]));
            }
            var product = RecipeImportSupport.item(source.getOutput(shape, null));
            results.addTo(product.what(), product.amount());
        }
        results.forEachEntry((key, amount) -> outputs.add(new GenericStack(key, amount)));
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

    private static boolean usesNativeOutput(Object source, Class<?> base, Class<?>... parameters) {
        try {
            return source.getClass().getMethod("getOutput", parameters).getDeclaringClass() == base;
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("Missing Astral Sorcery output method", failure);
        }
    }

    private static boolean intrinsicAltarOutput(AbstractAltarRecipe source) {
        Class<?> type = source.getClass();
        return type == ConstellationPaperRecipe.class || type == ResonatorStructureRecipe.class || type == WandAttunementRecipe.class;
    }

    private static boolean altarNeedsAdapter(AbstractAltarRecipe source) {
        return !(source instanceof IAltarUpgradeRecipe) && !intrinsicAltarOutput(source)
            && dynamicAltarSlot(source) == null && source.getClass() != CrystalToolRecipe.class
            && !usesNativeOutput(source, AbstractAltarRecipe.class, ShapeMap.class, TileAltar.class);
    }

    private static @Nullable ShapedRecipeSlot dynamicAltarSlot(AbstractAltarRecipe source) {
        Class<?> type = source.getClass();
        if (type == SextantUpgradeRecipe.class) return ShapedRecipeSlot.LOWER_CENTER;
        return type == CapeAttunementRecipe.class || type == CollectorCrystalRecipe.class || type == LensRecipe.class
            || type == PrismLensRecipe.class || type == ResonatorLiquidRecipe.class
            ? ShapedRecipeSlot.CENTER : null;
    }

    private static boolean infusionNeedsAdapter(AbstractInfusionRecipe source) {
        return source.getClass() != InfusionRecipeChargeTool.class
            && !usesNativeOutput(source, AbstractInfusionRecipe.class, TileStarlightInfuser.class);
    }

    private static @Nullable String focusName(@Nullable IConstellation constellation) {
        return constellation == null ? null : constellation.getUnlocalizedName();
    }

    private static @Nullable String altarFocus(AbstractAltarRecipe source) {
        return source instanceof TraitRecipe trait ? focusName(trait.getRequiredConstellation()) : null;
    }

    private static @Nullable String upgradeLevel(AbstractAltarRecipe source) {
        return source instanceof IAltarUpgradeRecipe upgrade ? upgrade.getLevelUpgradingTo().name() : null;
    }

    private static ItemStack altarStack(TileAltar.AltarLevel level) {
        return new ItemStack(BlocksAS.blockAltar, 1, level.getCorrespondingAltarType().ordinal());
    }

    private static int transmutationCost(LightOreTransmutations.Transmutation source) {
        return Math.toIntExact(RecipeImportSupport.energy(source.getCost() * StarlightPort.POINTS_PER_BEAM_UNIT));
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
            add(handle, handle::matchCrafting);
        }

        private void add(ItemHandle handle, Predicate<ItemStack> matches) {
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
                (candidate, _) -> candidate instanceof AEItemKey item && matches.test(item.toStack(1)));
            groups.add(new DynamicInputGroup(matcher, candidates.getFirst(), 1, candidates, Integer.MAX_VALUE));
        }

        private void finish(ItemStack output) {
            if (fixed.isEmpty() && groups.isEmpty())
                throw new IllegalArgumentException("The source recipe has no input materials");
            var outputs = output.isEmpty() ? List.<GenericStack>of() : List.of(RecipeImportSupport.item(output));
            var payload = new ResourceRequirement(fixed, List.of(), List.of(), outputs,
                false, ResourceChance.ALWAYS, null, List.of(), groups);
            recipe.addRequirement(RecipeRequirements.RESOURCES.requirement(RecipeImportSupport.requirementId(recipe, "resources"), payload));
        }
    }
}
