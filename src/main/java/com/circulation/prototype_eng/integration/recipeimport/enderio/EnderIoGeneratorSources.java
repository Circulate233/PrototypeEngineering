package com.circulation.prototype_eng.integration.recipeimport.enderio;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoOnCreate;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoRecipeDetails;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import crazypants.enderio.base.capacitor.DefaultCapacitorData;
import crazypants.enderio.base.fluid.Fluids;
import crazypants.enderio.machines.capacitor.CapacitorKey;
import crazypants.enderio.machines.config.config.EnderGenConfig;
import crazypants.enderio.machines.config.config.LavaGenConfig;
import crazypants.enderio.machines.config.config.ZombieGenConfig;
import crazypants.enderio.machines.machine.generator.combustion.CombustionMath;
import crazypants.enderio.machines.machine.generator.stirling.FuelCache;
import crazypants.enderio.machines.machine.generator.stirling.TileStirlingGenerator;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class EnderIoGeneratorSources {
    private EnderIoGeneratorSources() {
    }

    public static List<MachineRecipe> stirlingGenerator(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        var power = CapacitorKey.STIRLING_POWER_GEN;
        int rate = EnderIoImports.rate(power);
        var fuels = new ObjectArrayList<SolidFuel>();
        var seen = new ObjectOpenHashSet<String>();
        for (var sample : FuelCache.getFuels()) {
            int ticks = TileStirlingGenerator.getBurnTime(sample, power, DefaultCapacitorData.BASIC_CAPACITOR);
            if (ticks <= 0) continue;
            var fuel = sample.copy();
            fuel.setCount(1);
            String key = RegisteredRecipeImports.stackKey(fuel);
            if (seen.add(key)) fuels.add(new SolidFuel(key, fuel, ticks));
        }
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "stirling_generator", fuels, SolidFuel::key,
            (id, source) -> {
                var container = source.item().getItem().getContainerItem(source.item());
                var output = container.isEmpty() ? List.<GenericStack>of() : List.of(RecipeImportSupport.item(container));
                return generator(id, source.ticks(), rate, List.of(RecipeImportSupport.item(source.item())), output);
            }, callback == null ? null : (recipe, sourceId, _) -> callback.create(recipe, details(sourceId, rate, "")));
    }

    public static List<MachineRecipe> combustionGenerator(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        var fluids = FluidRegistry.getRegisteredFluids().values();
        var fuels = fluids.stream().filter(fluid -> CombustionMath.toFuel(fluid) != null).toList();
        var variants = new ObjectArrayList<CombustionFuel>();
        float capQuality = CapacitorKey.COMBUSTION_POWER_GEN.getFloat(DefaultCapacitorData.BASIC_CAPACITOR);
        float machineQuality = EnderIoImports.rate(CapacitorKey.COMBUSTION_POWER_EFFICIENCY);
        for (var coolant : fluids) {
            var coolantData = CombustionMath.toCoolant(coolant);
            if (coolantData == null) continue;
            for (var fuel : fuels) {
                var math = new CombustionMath(coolantData, CombustionMath.toFuel(fuel), capQuality, machineQuality);
                if (math.getEnergyPerTick() > 0) variants.add(new CombustionFuel(fuel, coolant, math));
            }
        }
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "combustion_generator", variants,
            source -> source.fuel().getName() + "|" + source.coolant().getName(),
            (id, source) -> {
                var math = source.math();
                int fuelTicks = math.getTicksPerFuel();
                int coolantTicks = math.getTicksPerCoolant();
                int divisor = gcd(fuelTicks, coolantTicks);
                int fuelAmount = coolantTicks / divisor;
                int coolantAmount = fuelTicks / divisor;
                int ticks = Math.multiplyExact(fuelTicks, fuelAmount);
                return generator(id, ticks, math.getEnergyPerTick(),
                    List.of(liquid(source.fuel(), fuelAmount), liquid(source.coolant(), coolantAmount)), List.of());
            }, callback == null ? null : (recipe, sourceId, source) -> callback.create(recipe,
                details(sourceId, source.math().getEnergyPerTick(), source.fuel().getName() + "/" + source.coolant().getName())));
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int remainder = a % b;
            a = b;
            b = remainder;
        }
        return a;
    }

    public static List<MachineRecipe> zombieGenerator(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        return liquidGenerator(pool, "zombie_generator", Fluids.NUTRIENT_DISTILLATION.getFluid(), ZombieGenConfig.ticksPerBucketOfFuel.get(),
            EnderIoImports.rate(CapacitorKey.ZOMBIE_POWER_GEN), callback);
    }

    public static List<MachineRecipe> frankenZombieGenerator(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        return liquidGenerator(pool, "franken_zombie_generator", Fluids.NUTRIENT_DISTILLATION.getFluid(), ZombieGenConfig.ticksPerBucketOfFuel.get(),
            EnderIoImports.rate(CapacitorKey.FRANK_N_ZOMBIE_POWER_GEN), callback);
    }

    public static List<MachineRecipe> enderGenerator(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        return liquidGenerator(pool, "ender_generator", Fluids.ENDER_DISTILLATION.getFluid(), EnderGenConfig.ticksPerBucketOfFuel.get(),
            EnderIoImports.rate(CapacitorKey.ENDER_POWER_GEN), callback);
    }

    public static List<MachineRecipe> lavaGenerator(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        int bucketTicks = LavaGenConfig.useVanillaBurnTime.get() ? 20000 : TileEntityFurnace.getItemBurnTime(new ItemStack(Items.LAVA_BUCKET));
        int usage = EnderIoImports.rate(CapacitorKey.LAVAGEN_POWER_FLUID_USE);
        int ticksPerMillibucket = bucketTicks / Fluid.BUCKET_VOLUME / usage;
        return liquidGenerator(pool, "lava_generator", FluidRegistry.LAVA, Math.multiplyExact(ticksPerMillibucket, Fluid.BUCKET_VOLUME),
            EnderIoImports.rate(CapacitorKey.LAVAGEN_POWER_GEN), callback);
    }

    private static List<MachineRecipe> liquidGenerator(ResourceLocation pool, String name, Fluid fluid, int ticksPerBucket, int rate,
                                                       @Nullable EnderIoOnCreate callback) {
        if (ticksPerBucket <= 0 || rate <= 0) return List.of();
        int divisor = gcd(ticksPerBucket, Fluid.BUCKET_VOLUME);
        var recipe = generator(RecipeImportSupport.id(pool, name), ticksPerBucket / divisor, rate,
            List.of(liquid(fluid, Fluid.BUCKET_VOLUME / divisor)), List.of());
        var recipes = new ObjectArrayList<MachineRecipe>(1);
        EnderIoImports.add(recipes, recipe, details(EnderIoImports.MOD_ID + ":" + name, rate, fluid.getName()), callback);
        return recipes;
    }

    private static GenericStack liquid(Fluid fluid, int amount) {
        return RecipeImportSupport.fluid(new FluidStack(fluid, amount));
    }

    private static RecipeBuilder generator(ResourceLocation id, int ticks, int outputRate, List<GenericStack> input, List<GenericStack> output) {
        var recipe = new RecipeBuilder(id, ticks);
        RecipeImportSupport.resources(recipe, input, output, List.of());
        recipe.addRequirement(RecipeRequirements.ENERGY.requirement(RecipeImportSupport.requirementId(recipe, "energy"),
            new EnergyRequirement(0, 0, outputRate, 0, false)));
        return recipe;
    }

    private static EnderIoRecipeDetails details(String sourceId, int outputRate, String variant) {
        return new EnderIoRecipeDetails(sourceId, "normal", 0, outputRate, variant, 0);
    }

    private record SolidFuel(String key, ItemStack item, int ticks) {
    }

    private record CombustionFuel(Fluid fuel, Fluid coolant, CombustionMath math) {
    }
}
