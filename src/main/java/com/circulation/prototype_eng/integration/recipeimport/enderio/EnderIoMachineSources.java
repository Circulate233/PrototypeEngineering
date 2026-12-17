package com.circulation.prototype_eng.integration.recipeimport.enderio;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnchanterOnCreate;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoOnCreate;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoRecipeDetails;
import com.circulation.prototype_eng.api.recipe.importing.enderio.SoulBinderOnCreate;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RecipeSourceOrder;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import com.enderio.core.common.util.NNList;
import crazypants.enderio.base.farming.FarmingTool;
import crazypants.enderio.base.fluid.Fluids;
import crazypants.enderio.base.init.ModObject;
import crazypants.enderio.base.recipe.IRecipe;
import crazypants.enderio.base.recipe.IRecipeInput;
import crazypants.enderio.base.recipe.IMachineRecipe;
import crazypants.enderio.base.recipe.MachineRecipeInput;
import crazypants.enderio.base.recipe.MachineRecipeRegistry;
import crazypants.enderio.base.recipe.RecipeLevel;
import crazypants.enderio.base.recipe.alloysmelter.AlloyRecipeManager;
import crazypants.enderio.base.recipe.alloysmelter.VanillaSmeltingRecipe;
import crazypants.enderio.base.recipe.enchanter.EnchanterRecipe;
import crazypants.enderio.base.recipe.sagmill.SagMillRecipeManager;
import crazypants.enderio.base.recipe.slicensplice.SliceAndSpliceRecipeManager;
import crazypants.enderio.base.recipe.soul.ISoulBinderRecipe;
import crazypants.enderio.base.recipe.vat.VatRecipe;
import crazypants.enderio.base.recipe.vat.VatRecipeManager;
import crazypants.enderio.base.xp.XpUtil;
import crazypants.enderio.machines.capacitor.CapacitorKey;
import crazypants.enderio.util.CapturedMob;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class EnderIoMachineSources {
    private EnderIoMachineSources() {
    }

    public static List<MachineRecipe> alloySmelter(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        var sources = AlloyRecipeManager.getInstance().getRecipes().stream()
            .filter(source -> !source.isSynthetic() && !source.isDedupeInput()).toList();
        return processing(pool, "alloy_smelter", sources, EnderIoImports.rate(CapacitorKey.ALLOY_SMELTER_POWER_USE), callback);
    }

    public static List<MachineRecipe> furnace(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        return processing(pool, "furnace", VanillaSmeltingRecipe.getInstance().getAllRecipes(),
            EnderIoImports.rate(CapacitorKey.ALLOY_SMELTER_POWER_USE), callback);
    }

    public static List<MachineRecipe> sagMill(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        return processing(pool, "sag_mill", SagMillRecipeManager.getInstance().getRecipes(),
            EnderIoImports.rate(CapacitorKey.SAG_MILL_POWER_USE), callback);
    }

    public static List<MachineRecipe> sliceAndSplice(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        var sources = SliceAndSpliceRecipeManager.getInstance().getRecipes().stream().filter(source -> !source.isDedupeInput()).toList();
        return processing(pool, "slice_and_splice", sources, EnderIoImports.rate(CapacitorKey.SLICE_POWER_USE), callback);
    }

    static List<MachineRecipe> processing(ResourceLocation pool, String kind, Iterable<? extends IRecipe> sources,
                                          int rate, @Nullable EnderIoOnCreate callback) {
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, kind, sources, EnderIoMachineSources::signature,
            (id, source) -> {
                var recipe = EnderIoImports.powered(id, source.getEnergyRequired(), rate);
                var items = new ObjectArrayList<DynamicInputGroup>(source.getInputs().length);
                var fluids = new ObjectArrayList<GenericStack>();
                for (var input : source.getInputs()) {
                    if (input.isFluid()) fluids.add(RecipeImportSupport.fluid(input.getFluidInput()));
                    else items.add(ingredient(recipe, "item/" + items.size(), input, input.getStackSize()));
                }
                EnderIoImports.resources(recipe, fluids, items, List.of());
                var guaranteed = new ObjectArrayList<GenericStack>();
                for (var output : source.getOutputs()) {
                    var stack = output.isFluid() ? RecipeImportSupport.fluid(output.getFluidOutput()) : RecipeImportSupport.item(output.getOutput());
                    double chance = output.getChance() * 100.0;
                    if (chance >= 100) {
                        guaranteed.add(stack);
                    } else if (chance > 0) {
                        if (output.isFluid()) chanceOutput(recipe, stack, chance);
                        else for (long i = 0; i < stack.amount(); i++) chanceOutput(recipe, new GenericStack(stack.what(), 1), chance);
                    }
                }
                EnderIoImports.resources(recipe, List.of(), List.of(), guaranteed);
                if (kind.equals("slice_and_splice")) {
                    var axe = EnderIoImports.itemGroup(recipe, "axe", List.of(new ItemStack(Items.IRON_AXE)), FarmingTool.AXE::itemMatches, 1);
                    var shears = EnderIoImports.itemGroup(recipe, "shears", List.of(new ItemStack(Items.SHEARS)), FarmingTool.SHEARS::itemMatches, 1);
                    EnderIoImports.presence(recipe, List.of(), List.of(axe, shears));
                }
                return recipe;
            }, callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe, EnderIoImports.details(sourceId,
                source.getRecipeLevel(), source.getEnergyRequired(), source.getBonusType().name().toLowerCase(Locale.ROOT))));
    }

    private static void chanceOutput(RecipeBuilder recipe, GenericStack stack, double chance) {
        EnderIoImports.requirement(recipe, "chance", new ResourceRequirement(List.of(), List.of(), List.of(), List.of(stack),
            false, new ResourceChance(chance, null), null));
    }

    private static String signature(IRecipe source) {
        var key = new StringBuilder(source.getRecipeLevel().name()).append('|').append(source.getBonusType()).append('|').append(source.getEnergyRequired());
        for (var input : source.getInputs()) {
            key.append('|').append(input.getSlotNumber()).append(':').append(input.getStackSize()).append(':').append(input.getMulitplier()).append(':');
            if (input.isFluid()) {
                key.append(new RecipeSourceOrder().key(input.getFluidInput()).fingerprint());
            } else {
                var candidates = input.getEquivelentInputs();
                var signatures = new ObjectArrayList<String>(candidates.length);
                for (var stack : candidates) signatures.add(RegisteredRecipeImports.stackKey(stack));
                signatures.sort(null);
                key.append(signatures);
            }
        }
        for (var output : source.getOutputs()) {
            key.append('|').append(output.getChance()).append(':').append(output.getExperiance()).append(':');
            var fluid = output.getFluidOutput();
            if (fluid != null) key.append(new RecipeSourceOrder().key(fluid).fingerprint());
            else key.append(RegisteredRecipeImports.stackKey(output.getOutput()));
        }
        return key.toString();
    }

    private static DynamicInputGroup ingredient(RecipeBuilder recipe, String path, IRecipeInput source, int quantity) {
        return EnderIoImports.itemGroup(recipe, path, Arrays.asList(source.getEquivelentInputs()), source::isInput, quantity);
    }

    public static List<MachineRecipe> vat(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        int rate = EnderIoImports.rate(CapacitorKey.VAT_POWER_USE);
        var variants = new ObjectArrayList<VatVariant>();
        var sources = VatRecipeManager.getInstance().getRecipes();
        for (var source : sources) {
            if (!(source instanceof VatRecipe vat) || !vat.isValid()) continue;
            var primary = new ObjectArrayList<IRecipeInput>();
            var secondary = new ObjectArrayList<IRecipeInput>();
            for (var input : vat.getInputs()) {
                if (!input.isFluid() && input.getSlotNumber() == 0) primary.add(input);
                if (!input.isFluid() && input.getSlotNumber() == 1) secondary.add(input);
            }
            var fluid = vat.getInputFluidStacks().getFirst();
            for (var first : primary) {
                if (secondary.isEmpty()) {
                    addVatVariant(variants, vat, fluid, first, null);
                } else {
                    for (var second : secondary) addVatVariant(variants, vat, fluid, first, second);
                }
            }
        }
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "vat", variants, VatVariant::signature,
            (id, variant) -> {
                var match = variant.match();
                var recipe = EnderIoImports.powered(id, variant.source().getEnergyRequired(), rate);
                var first = ingredient(recipe, "item/0", match.r0, variant.source().getNumConsumed(match.r0.getInput()));
                var items = variant.single() ? List.of(first)
                    : List.of(first, ingredient(recipe, "item/1", match.r1, variant.source().getNumConsumed(match.r1.getInput())));
                EnderIoImports.resources(recipe, List.of(RecipeImportSupport.fluid(match.in)), items,
                    List.of(RecipeImportSupport.fluid(match.out)));
                return recipe;
            }, callback == null ? null : (recipe, sourceId, variant) -> callback.create(recipe, EnderIoImports.details(sourceId,
                variant.source().getRecipeLevel(), variant.source().getEnergyRequired(), variant.match().out.getFluid().getName())));
    }

    private static void addVatVariant(List<VatVariant> variants, VatRecipe vat, FluidStack fluid, IRecipeInput first, @Nullable IRecipeInput second) {
        var match = vat.matchRecipe(fluid, first.getInput(), second == null ? ItemStack.EMPTY : second.getInput());
        if (match != null && match.r0 == first && match.r1 == (second == null ? first : second) && match.in.amount > 0 && match.out.amount > 0)
            variants.add(new VatVariant(vat, match, second == null));
    }

    private record VatVariant(VatRecipe source, VatRecipe.RecipeMatch match, boolean single) {
        String signature() {
            return EnderIoMachineSources.signature(source) + '|' + match.in.amount + '|' + match.out.amount
                + '|' + RegisteredRecipeImports.stackKey(match.r0.getInput()) + '|' + RegisteredRecipeImports.stackKey(match.r1.getInput());
        }
    }

    public static List<MachineRecipe> enchanter(ResourceLocation pool, @Nullable EnchanterOnCreate callback) {
        EnderIoImports.require();
        return enchanter(pool, EnderIoImports.registered(MachineRecipeRegistry.ENCHANTER), Fluids.XP_JUICE.getFluid(), callback);
    }

    static List<MachineRecipe> enchanter(ResourceLocation pool, Iterable<? extends IMachineRecipe> sources, Fluid xpFluid,
                                         @Nullable EnchanterOnCreate callback) {
        var variants = new ObjectArrayList<EnchantmentVariant>();
        for (var entry : sources) {
            if (!(entry instanceof EnchanterRecipe source)) continue;
            var materials = source.getInput().getItemStacks();
            var gems = source.getLapis().getItemStacks();
            for (int level = 1; level <= source.getEnchantment().getMaxLevel(); level++) {
                int materialAmount = Math.multiplyExact(source.getItemsPerLevel(), level);
                var material = materials.stream().filter(stack -> materialAmount <= stack.getMaxStackSize()).findFirst();
                int lapis = source.getLapizForLevel(level);
                if (material.isEmpty() || gems.stream().noneMatch(stack -> lapis <= stack.getMaxStackSize())) break;
                var stack = material.get().copy();
                stack.setCount(materialAmount);
                var inputs = new NNList<>(new MachineRecipeInput(1, stack));
                var output = source.getCompletedResult(0, 1, inputs)[0].item;
                variants.add(new EnchantmentVariant(source, level, materialAmount, lapis, output, source.getXPCost(inputs)));
            }
        }
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "enchanter", variants, EnchantmentVariant::signature,
            (id, variant) -> {
                var source = variant.source();
                var recipe = new RecipeBuilder(id, 1);
                var book = EnderIoImports.itemGroup(recipe, "book", source.getBook().getItemStacks(), source.getBook()::contains, 1);
                var material = EnderIoImports.itemGroup(recipe, "enchantment_material", source.getInput().getItemStacks(),
                    stack -> source.getInput().contains(stack) && variant.materialAmount() <= stack.getMaxStackSize(), variant.materialAmount());
                var lapis = EnderIoImports.itemGroup(recipe, "lapis", source.getLapis().getItemStacks(),
                    stack -> source.getLapis().contains(stack) && variant.lapis() <= stack.getMaxStackSize(), variant.lapis());
                long points = XpUtil.getExperienceForLevelL(variant.xpLevelCost());
                EnderIoImports.resources(recipe, xp(xpFluid, points), List.of(book, material, lapis), List.of(RecipeImportSupport.item(variant.output())));
                return recipe;
            }, callback == null ? null : (recipe, sourceId, variant) -> callback.create(recipe,
                new EnderIoRecipeDetails(sourceId, variant.source().getRecipeLevel().name().toLowerCase(Locale.ROOT), 0, 0,
                    Objects.requireNonNull(variant.source().getEnchantment().getRegistryName()).toString(), variant.level()),
                variant.xpLevelCost()));
    }

    private record EnchantmentVariant(EnchanterRecipe source, int level, int materialAmount, int lapis, ItemStack output, int xpLevelCost) {
        String signature() {
            return source.getEnchantment().getRegistryName() + "|" + source.getUid() + "|" + level;
        }
    }

    public static List<MachineRecipe> soulBinder(ResourceLocation pool, @Nullable SoulBinderOnCreate callback) {
        EnderIoImports.require();
        var variants = new ObjectArrayList<SoulVariant>();
        for (var entry : EnderIoImports.registered(MachineRecipeRegistry.SOULBINDER)) {
            if (!(entry instanceof ISoulBinderRecipe source)) continue;
            for (var entity : source.getSupportedSouls()) {
                var mob = CapturedMob.create(entity);
                if (mob != null) variants.add(new SoulVariant(source, mob));
            }
        }
        int rate = EnderIoImports.rate(CapacitorKey.SOUL_BINDER_POWER_USE);
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "soul_binder", variants,
            variant -> variant.source().getUid() + '|' + variant.mob().getEntityName(),
            (id, variant) -> soulRecipe(id, variant, rate),
            callback == null ? null : (recipe, sourceId, variant) -> callback.create(recipe,
                EnderIoImports.details(sourceId, variant.source().getRecipeLevel(), variant.source().getEnergyRequired(), variant.mob().getEntityName().toString()),
                variant.source().getExperienceRequired()));
    }

    private static RecipeBuilder soulRecipe(ResourceLocation id, SoulVariant variant, int rate) {
        var source = variant.source();
        var mob = variant.mob();
        var recipe = EnderIoImports.powered(id, source.getEnergyRequired(), rate);
        var vial = ModObject.itemSoulVial.getItemNN();
        var sample = mob.toStack(vial, 0, 1);
        var item = source.getInputStack();
        var soul = EnderIoImports.itemGroup(recipe, "vial", List.of(sample), stack -> {
            if (stack.getItem() != vial) return false;
            var captured = CapturedMob.create(stack);
            return captured != null && captured.getEntityName().equals(mob.getEntityName())
                && source.isValidInput(RecipeLevel.IGNORE, new MachineRecipeInput(0, stack));
        }, 1);
        var base = EnderIoImports.itemGroup(recipe, "item", List.of(item),
            stack -> source.isValidInput(RecipeLevel.IGNORE, new MachineRecipeInput(1, stack)), 1);
        var preview = RecipeImportSupport.item(source.getOutputStack(item, mob));
        EnderIoImports.resources(recipe, xp(Fluids.XP_JUICE.getFluid(), source.getExperienceRequired()), List.of(soul, base),
            List.of(RecipeImportSupport.item(new ItemStack(vial)), preview));
        recipe.onResults((_, inputs, outputs) -> {
            var previewPosition = outputs.listIterator();
            while (previewPosition.hasNext()) {
                var stack = previewPosition.next();
                if (!stack.what().equals(preview.what())) continue;
                long left = stack.amount();
                var actual = new ObjectArrayList<GenericStack>();
                for (var input : inputs) {
                    if (!(input.what() instanceof AEItemKey key) || key.getItem() != vial) continue;
                    var captured = CapturedMob.create(key.toStack(1));
                    if (captured == null || !captured.getEntityName().equals(mob.getEntityName())) continue;
                    var output = RecipeImportSupport.item(source.getOutputStack(item, captured));
                    long units = Math.min(left / preview.amount(), input.amount());
                    if (units > 0) actual.add(new GenericStack(output.what(), Math.multiplyExact(output.amount(), units)));
                    left -= units * preview.amount();
                    if (left == 0) break;
                }
                if (left == 0) previewPosition.remove();
                else previewPosition.set(new GenericStack(preview.what(), left));
                for (var produced : actual) previewPosition.add(produced);
                break;
            }
        });
        return recipe;
    }

    private record SoulVariant(ISoulBinderRecipe source, CapturedMob mob) {
    }

    private static List<GenericStack> xp(Fluid fluid, long points) {
        if (points == 0) return List.of();
        return List.of(new GenericStack(Objects.requireNonNull(AEFluidKey.of(fluid)), XpUtil.experienceToLiquid(points)));
    }
}
