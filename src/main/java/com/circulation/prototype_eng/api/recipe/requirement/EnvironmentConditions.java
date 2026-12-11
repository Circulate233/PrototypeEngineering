package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.localization.RecipeText;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Environment conditions for recipe admission and START.
 */
public final class EnvironmentConditions {
    private static final int DAY_TICKS = 24_000;
    private static final ProcessResult UNAVAILABLE = RecipeText.EnvironmentUnavailable.blocked();

    private EnvironmentConditions() {
    }

    public static RecipeRequirement<RecipeCondition> biome(ResourceLocation id, ResourceLocation... biomes) {
        requireChoices(biomes.length, "biome");
        var accepted = Set.copyOf(Arrays.asList(biomes));
        return condition(id, RecipeText.EnvironmentBiome.blocked(Arrays.toString(biomes)), (world, host) -> {
            var biome = world.getBiome(host.identity().controllerPos()).getRegistryName();
            return biome != null && accepted.contains(biome);
        });
    }

    public static RecipeRequirement<RecipeCondition> height(ResourceLocation id, int minY, int maxY) {
        if (minY > maxY) throw new IllegalArgumentException("Minimum controller height exceeds maximum");
        return condition(id, RecipeText.EnvironmentHeight.blocked(Integer.toString(minY), Integer.toString(maxY)),
            (_, host) -> {
                int y = host.identity().controllerPos().getY();
                return y >= minY && y <= maxY;
            });
    }

    /**
     * Inclusive range of day-cycle ticks. A start greater than the end wraps through tick zero.
     */
    public static RecipeRequirement<RecipeCondition> time(ResourceLocation id, int startTick, int endTick) {
        if (startTick < 0 || startTick >= DAY_TICKS || endTick < 0 || endTick >= DAY_TICKS) {
            throw new IllegalArgumentException("Day-cycle ticks must be in [0, 23999]");
        }
        return condition(id, RecipeText.EnvironmentTime.blocked(Integer.toString(startTick), Integer.toString(endTick)), (world, _) -> {
            int tick = Math.floorMod(world.getWorldTime(), DAY_TICKS);
            return startTick <= endTick ? tick >= startTick && tick <= endTick : tick >= startTick || tick <= endTick;
        });
    }

    public static RecipeRequirement<RecipeCondition> day(ResourceLocation id) {
        return condition(id, RecipeText.EnvironmentDay.blocked(), (world, _) -> world.isDaytime());
    }

    public static RecipeRequirement<RecipeCondition> night(ResourceLocation id) {
        return condition(id, RecipeText.EnvironmentNight.blocked(), (world, _) -> !world.isDaytime());
    }

    public static RecipeRequirement<RecipeCondition> dimension(ResourceLocation id, int... dimensions) {
        requireChoices(dimensions.length, "dimension");
        var accepted = new IntOpenHashSet(dimensions);
        return condition(id, RecipeText.EnvironmentDimension.blocked(Arrays.toString(dimensions)),
            (world, _) -> accepted.contains(world.provider.getDimension()));
    }

    public static RecipeRequirement<RecipeCondition> moonPhase(ResourceLocation id, int... phases) {
        requireChoices(phases.length, "moon phase");
        for (int phase : phases) {
            if (phase < 0 || phase > 7) throw new IllegalArgumentException("Moon phase must be in [0, 7]");
        }
        var accepted = new IntOpenHashSet(phases);
        return condition(id, RecipeText.EnvironmentMoonPhase.blocked(Arrays.toString(phases)),
            (world, _) -> accepted.contains(world.getMoonPhase()));
    }

    public static RecipeRequirement<RecipeCondition> weather(ResourceLocation id, Weather weather) {
        return switch (weather) {
            case CLEAR ->
                condition(id, RecipeText.EnvironmentClear.blocked(), (world, _) -> !world.isRaining() && !world.isThundering());
            case RAIN ->
                condition(id, RecipeText.EnvironmentRain.blocked(), (world, _) -> world.isRaining() && !world.isThundering());
            case THUNDER -> condition(id, RecipeText.EnvironmentThunder.blocked(), (world, _) -> world.isThundering());
        };
    }

    private static void requireChoices(int count, String name) {
        if (count == 0) throw new IllegalArgumentException("At least one " + name + " is required");
    }

    private static RecipeRequirement<RecipeCondition> condition(ResourceLocation id, ProcessResult.Blocked reason,
                                                                BiPredicate<World, MachineLifecycleHost> matches) {
        return RecipeRequirements.CONDITION.requirement(id, (process, _) -> {
            var lifecycle = process.owner().lifecycle();
            if (lifecycle == null) return UNAVAILABLE;
            var host = lifecycle.host();
            host.requireServerThread();
            return matches.test(host.world(), host) ? ProcessResult.SUCCESS : reason;
        });
    }

    public enum Weather {CLEAR, RAIN, THUNDER}
}
