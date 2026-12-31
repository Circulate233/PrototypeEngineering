package com.circulation.prototype_eng.integration.recipeimport.enderio;

import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.event.RecipeFinishEvent;
import com.circulation.prototype_eng.api.recipe.importing.enderio.EnderIoOnCreate;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeParallelismSelection;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.integration.recipeimport.RecipeImportSupport;
import com.circulation.prototype_eng.integration.recipeimport.RegisteredRecipeImports;
import com.enderio.core.common.util.NNList;
import crazypants.enderio.base.integration.jei.ItemHelper;
import crazypants.enderio.base.recipe.MachineRecipeInput;
import crazypants.enderio.base.recipe.MachineRecipeRegistry;
import crazypants.enderio.base.recipe.RecipeLevel;
import crazypants.enderio.base.recipe.painter.AbstractPainterTemplate;
import crazypants.enderio.machines.capacitor.CapacitorKey;
import crazypants.enderio.machines.machine.obelisk.weather.EntityWeatherRocket;
import crazypants.enderio.machines.machine.obelisk.weather.TileWeatherObelisk.WeatherTask;
import crazypants.enderio.machines.machine.wired.ContainerWiredCharger;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class EnderIoUtilitySources {
    private EnderIoUtilitySources() {
    }

    public static List<MachineRecipe> weatherObelisk(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        int fluidPerTick = EnderIoImports.rate(CapacitorKey.WEATHER_POWER_FLUID_USE);
        int fePerTick = EnderIoImports.rate(CapacitorKey.WEATHER_POWER_USE);
        var weatherUnavailable = ProcessResult.blocked(new TextComponentTranslation("recipe.prototype_eng.enderio.weather"));
        var recipes = new ObjectArrayList<MachineRecipe>(3);
        for (var task : WeatherTask.values()) {
            var fluid = task.getRequiredFluidAmountType();
            if (WeatherTask.fromFluid(fluid) != task) continue;
            int amount = task.getRequiredFluidAmount();
            int ticks = Math.max(1, Math.ceilDiv(amount, fluidPerTick));
            int energy = Math.multiplyExact(fePerTick, ticks);
            String variant = task.name().toLowerCase(Locale.ROOT);
            String sourceId = "weather_obelisk/" + variant;
            var recipe = new RecipeBuilder(RecipeImportSupport.id(pool, sourceId), ticks);
            recipe.parallelismSelection(RecipeParallelismSelection.fixed(1));
            RecipeImportSupport.energy(recipe, fePerTick);
            var rocket = EnderIoImports.itemGroup(recipe, "firework", List.of(new ItemStack(Items.FIREWORKS)),
                item -> item.getItem() == Items.FIREWORKS, 1);
            EnderIoImports.resources(recipe, List.of(RecipeImportSupport.fluid(new FluidStack(fluid, amount))), List.of(rocket), List.of());
            recipe.addRequirement(RecipeRequirements.CONDITION.requirement(RecipeImportSupport.requirementId(recipe, "weather"),
                (process, _) -> {
                    var environment = process.environment();
                    if (environment != null) {
                        var current = environment.raining()
                            ? (environment.thundering() ? WeatherTask.STORM : WeatherTask.RAIN)
                            : WeatherTask.CLEAR;
                        if (current != task) return ProcessResult.SUCCESS;
                    }
                    return weatherUnavailable;
                }));
            recipe.onEvent(RecipeFinishEvent.class, event -> {
                var lifecycle = Objects.requireNonNull(event.machine().lifecycle(), "Weather recipe needs a machine world");
                var pos = lifecycle.identity().controllerPos();
                event.addTransaction(new RequirementTransaction() {
                    @Override
                    public ProcessResult result() {
                        return ProcessResult.SUCCESS;
                    }

                    @Override
                    public void commit() {
                    }

                    @Override
                    public void complete() {
                        RecipeOwnerCalls.run(() -> {
                            var world = lifecycle.host().world();
                            var entity = new EntityWeatherRocket(world, task);
                            entity.setPosition(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                            if (!world.spawnEntity(entity)) PrototypeEngineering.LOGGER.error("Ender IO weather rocket could not spawn at {}", pos);
                        });
                    }

                    @Override
                    public void rollback() {
                    }
                });
                return ProcessResult.SUCCESS;
            });
            EnderIoImports.add(recipes, recipe, EnderIoImports.details(EnderIoImports.MOD_ID + ":" + sourceId,
                RecipeLevel.NORMAL, energy, variant), callback);
        }
        return recipes;
    }

    public static List<MachineRecipe> wiredCharger(ResourceLocation pool, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        int rate = EnderIoImports.rate(CapacitorKey.WIRED_POWER_CHARGE);
        var seen = new ObjectOpenHashSet<String>();
        var samples = ContainerWiredCharger.getValidPair(ItemHelper.getValidItems()).stream()
            .filter(pair -> pair.getRight() > 0 && seen.add(RegisteredRecipeImports.stackKey(pair.getLeft()))).toList();
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "wired_charger", samples,
            pair -> RegisteredRecipeImports.stackKey(pair.getLeft()),
            (id, pair) -> {
                var recipe = EnderIoImports.powered(id, pair.getRight(), rate);
                RecipeImportSupport.resources(recipe, List.of(RecipeImportSupport.item(pair.getLeft())),
                    List.of(RecipeImportSupport.item(pair.getMiddle())), List.of());
                return recipe;
            }, callback == null ? null : (recipe, sourceId, pair) -> callback.create(recipe,
                EnderIoImports.details(sourceId, RecipeLevel.NORMAL, pair.getRight(), "")));
    }

    public static List<MachineRecipe> painter(ResourceLocation pool, ItemStack paint, @Nullable EnderIoOnCreate callback) {
        EnderIoImports.require();
        if (paint.isEmpty()) throw new IllegalArgumentException("Painting Machine requires a paint source");
        var sources = MachineRecipeRegistry.instance.getRecipesForMachine(MachineRecipeRegistry.PAINTER).values();
        var entries = new ObjectArrayList<PaintEntry>();
        var seen = new ObjectOpenHashSet<String>();
        for (var candidate : ItemHelper.getValidItems()) {
            var target = candidate.copy();
            target.setCount(1);
            String key = RegisteredRecipeImports.stackKey(target);
            if (!seen.add(key)) continue;
            for (var source : sources) {
                if (source instanceof AbstractPainterTemplate<?> painter && painter.isRecipe(paint, target)) {
                    var input = new NNList<>(new MachineRecipeInput(0, target), new MachineRecipeInput(1, paint));
                    var outputs = new ObjectArrayList<GenericStack>();
                    for (var output : painter.getCompletedResult(0, 1, input)) {
                        if (!output.item.isEmpty()) outputs.add(RecipeImportSupport.item(output.item));
                    }
                    if (!outputs.isEmpty()) entries.add(new PaintEntry(key, target, outputs, painter.getEnergyRequired(input)));
                    break;
                }
            }
        }
        var paintKey = RecipeImportSupport.item(paint);
        var catalyst = List.of(new GenericStack(paintKey.what(), 1));
        var variant = RegisteredRecipeImports.stackKey(paint);
        int rate = EnderIoImports.rate(CapacitorKey.PAINTER_POWER_USE);
        return RegisteredRecipeImports.read(EnderIoImports.MOD_ID, pool, "painter", entries,
            entry -> entry.key() + "|" + variant,
            (id, entry) -> {
                var recipe = EnderIoImports.powered(id, entry.energy(), rate);
                RecipeImportSupport.resources(recipe, List.of(RecipeImportSupport.item(entry.target())), entry.outputs(), List.of());
                EnderIoImports.presence(recipe, catalyst, List.of());
                return recipe;
            }, callback == null ? null : (recipe, sourceId, entry) -> callback.create(recipe,
                EnderIoImports.details(sourceId, RecipeLevel.NORMAL, entry.energy(), variant)));
    }

    private record PaintEntry(String key, ItemStack target, List<GenericStack> outputs, int energy) {
    }
}
