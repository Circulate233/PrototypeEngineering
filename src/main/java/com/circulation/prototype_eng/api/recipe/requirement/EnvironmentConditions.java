package com.circulation.prototype_eng.api.recipe.requirement;

import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.localization.RecipeText;
import it.unimi.dsi.fastutil.ints.IntImmutableList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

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
        return condition(id, Kind.BIOME, reason(RecipeText.EnvironmentBiome, Arrays.toString(biomes)), snapshot -> {
            var biome = snapshot.biome();
            return biome != null && accepted.contains(biome);
        });
    }

    public static RecipeRequirement<RecipeCondition> height(ResourceLocation id, int minY, int maxY) {
        if (minY > maxY) throw new IllegalArgumentException("Minimum controller height exceeds maximum");
        return location(id, Kind.HEIGHT, reason(RecipeText.EnvironmentHeight, Integer.toString(minY), Integer.toString(maxY)),
            y -> y >= minY && y <= maxY);
    }

    /**
     * Inclusive range of day-cycle ticks. A start greater than the end wraps through tick zero.
     */
    public static RecipeRequirement<RecipeCondition> time(ResourceLocation id, int startTick, int endTick) {
        if (startTick < 0 || startTick >= DAY_TICKS || endTick < 0 || endTick >= DAY_TICKS) {
            throw new IllegalArgumentException("Day-cycle ticks must be in [0, 23999]");
        }
        return condition(id, Kind.TIME, reason(RecipeText.EnvironmentTime, Integer.toString(startTick), Integer.toString(endTick)), snapshot -> {
            int tick = snapshot.dayTick();
            return startTick <= endTick ? tick >= startTick && tick <= endTick : tick >= startTick || tick <= endTick;
        });
    }

    public static RecipeRequirement<RecipeCondition> day(ResourceLocation id) {
        return condition(id, Kind.TIME, reason(RecipeText.EnvironmentDay), EnvironmentSnapshot::daytime);
    }

    public static RecipeRequirement<RecipeCondition> night(ResourceLocation id) {
        return condition(id, Kind.TIME, reason(RecipeText.EnvironmentNight), snapshot -> !snapshot.daytime());
    }

    public static RecipeRequirement<RecipeCondition> dimension(ResourceLocation id, int... dimensions) {
        requireChoices(dimensions.length, "dimension");
        var accepted = new IntOpenHashSet(dimensions);
        return location(id, Kind.DIMENSION, reason(RecipeText.EnvironmentDimension, Arrays.toString(dimensions)), accepted::contains);
    }

    public static RecipeRequirement<RecipeCondition> moonPhase(ResourceLocation id, int... phases) {
        requireChoices(phases.length, "moon phase");
        for (int phase : phases) {
            if (phase < 0 || phase > 7) throw new IllegalArgumentException("Moon phase must be in [0, 7]");
        }
        var accepted = new IntOpenHashSet(phases);
        var description = new Description(Kind.MOON_PHASE, reason(RecipeText.EnvironmentMoonPhase, Arrays.toString(phases)),
            IntImmutableList.of(phases.clone()));
        return RecipeRequirements.CONDITION.requirement(id, new Declared(description, snapshot -> accepted.contains(snapshot.moonPhase())));
    }

    public static RecipeRequirement<RecipeCondition> weather(ResourceLocation id, Weather weather) {
        return switch (weather) {
            case CLEAR ->
                condition(id, Kind.CLEAR, reason(RecipeText.EnvironmentClear), snapshot -> !snapshot.raining() && !snapshot.thundering());
            case RAIN ->
                condition(id, Kind.RAIN, reason(RecipeText.EnvironmentRain), snapshot -> snapshot.raining() && !snapshot.thundering());
            case THUNDER -> condition(id, Kind.THUNDER, reason(RecipeText.EnvironmentThunder), EnvironmentSnapshot::thundering);
        };
    }

    private static void requireChoices(int count, String name) {
        if (count == 0) throw new IllegalArgumentException("At least one " + name + " is required");
    }

    private static ProcessResult.Blocked reason(RecipeText text, String... arguments) {
        return new ProcessResult.Blocked(text.getTranslationKey(), List.of(arguments));
    }

    private static RecipeRequirement<RecipeCondition> condition(ResourceLocation id, Kind kind, ProcessResult.Blocked reason,
                                                                Predicate<EnvironmentSnapshot> matches) {
        return RecipeRequirements.CONDITION.requirement(id, new Declared(new Description(kind, reason, IntImmutableList.of()), matches));
    }

    private static RecipeRequirement<RecipeCondition> location(ResourceLocation id, Kind kind, ProcessResult.Blocked reason,
                                                              IntPredicate matches) {
        return RecipeRequirements.CONDITION.requirement(id, new Declared(new Description(kind, reason, IntImmutableList.of()),
            snapshot -> matches.test(kind == Kind.HEIGHT ? snapshot.position().getY() : snapshot.dimension()), matches));
    }

    public enum Kind {BIOME, HEIGHT, TIME, DIMENSION, MOON_PHASE, CLEAR, RAIN, THUNDER}

    public enum Weather {CLEAR, RAIN, THUNDER}

    public record Description(Kind kind, ProcessResult.Blocked reason, IntImmutableList moonPhases) {
    }

    public static final class Declared implements RecipeCondition {
        private final Description description;
        private final Predicate<EnvironmentSnapshot> matches;
        private final @Nullable IntPredicate location;

        private Declared(Description description, Predicate<EnvironmentSnapshot> matches) {
            this(description, matches, null);
        }

        private Declared(Description description, Predicate<EnvironmentSnapshot> matches, @Nullable IntPredicate location) {
            this.description = description;
            this.matches = matches;
            this.location = location;
        }

        public Description description() {
            return description;
        }

        public ProcessResult check(EnvironmentSnapshot snapshot) {
            return matches.test(snapshot) ? ProcessResult.SUCCESS : description.reason();
        }

        @Override
        public ProcessResult check(RecipeProcess process, int parallelism) {
            if (location != null) {
                var lifecycle = process.owner().lifecycle();
                if (lifecycle == null) return UNAVAILABLE;
                var identity = lifecycle.identity();
                int value = description.kind() == Kind.HEIGHT ? identity.controllerPos().getY() : identity.dimension();
                return location.test(value) ? ProcessResult.SUCCESS : description.reason();
            }
            var snapshot = process.environment();
            return snapshot == null ? UNAVAILABLE : check(snapshot);
        }
    }
}
