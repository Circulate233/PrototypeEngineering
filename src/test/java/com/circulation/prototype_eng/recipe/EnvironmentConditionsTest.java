package com.circulation.prototype_eng.recipe;

import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions.Weather;
import com.circulation.prototype_eng.api.recipe.requirement.EnvironmentSnapshot;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.localization.RecipeText;
import net.minecraft.init.Biomes;
import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvironmentConditionsTest {
    private static final ResourceLocation CONDITION = new ResourceLocation("fixture", "condition");
    private static final BlockPos CONTROLLER = new BlockPos(35, 74, -12);

    private static void assertBlocked(MachineInstance machine, RecipeRequirement<?> requirement, RecipeText reason) {
        var result = assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.probeStart(process(machine, requirement)));
        assertEquals(reason.getTranslationKey(), result.reason());
    }

    private static RecipeProcess process(MachineInstance machine, RecipeRequirement<?>... conditions) {
        return new RecipeProcess(machine, new MachineRecipe(new ResourceLocation("fixture", "recipe"), 1, List.of(conditions)), 1);
    }

    private static MachineInstance machine(EnvironmentWorld world) {
        var machine = new MachineInstance();
        new MachineLifecycle(machine, new Host(world, new MachineIdentity(CONDITION, 17, CONTROLLER), Thread.currentThread()),
            new MachineLifecycleRegistry());
        return machine;
    }

    @Test
    void capturedConditionsCanRunOnWorkersAfterTheWorldChanges() throws Exception {
        Bootstrap.register();
        var world = new EnvironmentWorld();
        var host = new Host(world, new MachineIdentity(CONDITION, 17, CONTROLLER), Thread.currentThread());
        world.time = 200;
        var captured = EnvironmentSnapshot.capture(host);
        world.time = 14000;
        var condition = assertInstanceOf(EnvironmentConditions.Declared.class, EnvironmentConditions.time(CONDITION, 100, 300).payload());
        try (var worker = Executors.newSingleThreadExecutor()) {
            assertSame(ProcessResult.SUCCESS, worker.submit(() -> condition.check(captured)).get());
        }
        assertInstanceOf(ProcessResult.Blocked.class, condition.check(EnvironmentSnapshot.capture(host)));
    }

    @Test
    void locationChecksUseTheAttachedIdentityWithoutTouchingTheWorld() throws Exception {
        Bootstrap.register();
        var world = new EnvironmentWorld();
        var machine = machine(world);
        try (var worker = Executors.newSingleThreadExecutor()) {
            var result = worker.submit(() -> RecipeStageExecutor.probeStart(process(machine,
                EnvironmentConditions.dimension(CONDITION, 17),
                EnvironmentConditions.height(new ResourceLocation("fixture", "height"), 74, 74))));
            assertSame(ProcessResult.SUCCESS, result.get());
        }
        assertEquals(0, world.samples);
    }

    @Test
    void candidatesShareOneOwnerCaptureAndStartAndTheNextDispatchSeeFreshWeather() throws Exception {
        Bootstrap.register();
        var world = new EnvironmentWorld();
        var machine = machine(world);
        var lifecycle = Objects.requireNonNull(machine.lifecycle());
        lifecycle.load(MachineLifecycleEvent.LoadBoundary.FRESH);
        var clear = EnvironmentConditions.weather(CONDITION, Weather.CLEAR);
        var execution = Objects.requireNonNull(lifecycle.beginScheduled());
        var calls = new RecipeOwnerCalls();
        var owner = Thread.currentThread();
        EnvironmentSnapshot.Source<Long> time = machineLifecycle -> {
            assertSame(owner, Thread.currentThread());
            return machineLifecycle.host().world().getWorldTime();
        };
        EnvironmentSnapshot.Source<Boolean> rain = machineLifecycle -> machineLifecycle.host().world().isRaining();
        var scan = execution.delegateWorker(() -> {
            assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process(machine, clear)));
            assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process(machine, clear)));
        });
        var task = new FutureTask<>(() -> calls.runLane(scan), null);
        Thread.startVirtualThread(task);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!task.isDone() && System.nanoTime() < deadline) calls.service(TimeUnit.MILLISECONDS.toNanos(1));
        task.get(1, TimeUnit.SECONDS);
        execution.finishWorker(scan);
        assertEquals(1, world.samples);
        world.rain = true;
        execution.run(() -> {
            assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.execute(process(machine, clear), RecipeStage.START));
            var first = process(machine, clear);
            assertEquals(world.time, first.environment(time));
            assertEquals(Boolean.TRUE, first.environment(rain));
            world.time++;
            var second = process(machine, clear);
            assertEquals(world.time - 1, second.environment(time));
            assertEquals(Boolean.TRUE, second.environment(rain));
            assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.execute(process(machine, clear), RecipeStage.START));
        });
        assertEquals(2, world.samples);
        assertTrue(execution.tryFinish());
        world.rain = false;
        var next = Objects.requireNonNull(lifecycle.beginScheduled());
        next.run(() -> {
            var fresh = process(machine, clear);
            assertEquals(world.time, fresh.environment(time));
            assertEquals(Boolean.FALSE, fresh.environment(rain));
            assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.execute(fresh, RecipeStage.START));
        });
        assertTrue(next.tryFinish());
    }

    @Test
    void coordinatePresetsUseTheControllerAndNeedNoHatches() {
        Bootstrap.register();
        var world = new EnvironmentWorld();
        var machine = machine(world);
        var process = process(machine,
            EnvironmentConditions.biome(CONDITION, Objects.requireNonNull(Biomes.DESERT.getRegistryName())),
            EnvironmentConditions.height(new ResourceLocation("fixture", "height"), 74, 74),
            EnvironmentConditions.dimension(new ResourceLocation("fixture", "dimension"), 0, 17));
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertEquals(CONTROLLER, world.biomeQuery);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.execute(process, RecipeStage.START));
        assertBlocked(machine, EnvironmentConditions.height(CONDITION, 75, 90), RecipeText.EnvironmentHeight);
        assertBlocked(machine, EnvironmentConditions.dimension(CONDITION, 0, -1), RecipeText.EnvironmentDimension);
        assertBlocked(machine, EnvironmentConditions.biome(CONDITION, Objects.requireNonNull(Biomes.PLAINS.getRegistryName())),
            RecipeText.EnvironmentBiome);
    }

    @Test
    void startRechecksTimeMoonPhaseAndWeatherAfterAdmission() {
        var world = new EnvironmentWorld();
        var machine = machine(world);
        world.time = 23_500;
        var process = process(machine, EnvironmentConditions.time(CONDITION, 23_500, 500),
            EnvironmentConditions.moonPhase(new ResourceLocation("fixture", "moon"), 0, 1),
            EnvironmentConditions.weather(new ResourceLocation("fixture", "weather"), Weather.CLEAR));
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        world.time = 24_500;
        world.rain = true;
        world.thunder = true;
        var blocked = assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.execute(process, RecipeStage.START));
        assertEquals(RecipeText.EnvironmentClear.getTranslationKey(), blocked.reason());
        assertBlocked(machine, EnvironmentConditions.weather(CONDITION, Weather.RAIN), RecipeText.EnvironmentRain);
        assertSame(ProcessResult.SUCCESS,
            RecipeStageExecutor.probeStart(process(machine, EnvironmentConditions.weather(CONDITION, Weather.THUNDER))));

        world.rain = false;
        world.thunder = false;
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.execute(process, RecipeStage.START));
        world.time++;
        assertBlocked(machine, EnvironmentConditions.time(CONDITION, 23_500, 500), RecipeText.EnvironmentTime);
        world.time = 48_000;
        assertBlocked(machine, EnvironmentConditions.moonPhase(CONDITION, 0, 1), RecipeText.EnvironmentMoonPhase);
        assertBlocked(machine, EnvironmentConditions.night(CONDITION), RecipeText.EnvironmentNight);
        world.day = false;
        assertBlocked(machine, EnvironmentConditions.day(CONDITION), RecipeText.EnvironmentDay);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process(machine, EnvironmentConditions.night(CONDITION))));
        assertBlocked(new MachineInstance(), EnvironmentConditions.day(CONDITION), RecipeText.EnvironmentUnavailable);
    }

    private record Host(EnvironmentWorld world, MachineIdentity identity,
                        Thread owner) implements MachineLifecycleHost {
        @Override
        public void requireServerThread() {
            assertSame(owner, Thread.currentThread());
        }
    }

    private static final class EnvironmentWorld extends World {
        private BlockPos biomeQuery;
        private int samples;
        private long time;
        private boolean rain;
        private boolean thunder;
        private boolean day = true;

        EnvironmentWorld() {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.DEFAULT), "environment"),
                new WorldProviderSurface(), new Profiler(), false);
            provider.setDimension(17);
        }

        @Override
        protected @NotNull IChunkProvider createChunkProvider() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return true;
        }

        @Override
        public @NotNull Biome getBiome(@NotNull BlockPos pos) {
            samples++;
            biomeQuery = pos.toImmutable();
            return CONTROLLER.equals(pos) ? Biomes.DESERT : Biomes.PLAINS;
        }

        @Override
        public long getWorldTime() {
            return time;
        }

        @Override
        public boolean isDaytime() {
            return day;
        }

        @Override
        public boolean isRaining() {
            return rain;
        }

        @Override
        public boolean isThundering() {
            return thunder;
        }
    }
}
