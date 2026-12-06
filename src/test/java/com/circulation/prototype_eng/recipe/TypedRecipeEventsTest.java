package com.circulation.prototype_eng.recipe;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlotsNbt;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotDefinition;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import java.util.Set;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeCheckEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeStartEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import it.unimi.dsi.fastutil.objects.Reference2LongArrayMap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TypedRecipeEventsTest {
    private static final KeyType TYPE = new KeyType("typed_event");
    private static final Key RAW = new Key(TYPE, "raw");
    private static final Key RESULT = new Key(TYPE, "result");

    private static BufferedResourceHatch hatch(HatchMode mode) {
        var capacities = new Reference2LongArrayMap<AEKeyType>();
        capacities.put(TYPE, 100);
        return new BufferedResourceHatch(mode, 2, capacities, () -> {});
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("typed_event", path);
    }

    @Test
    void machineRejectionStopsLaterCallbacksAndFailureSuccessDoesNotCompleteRolledBackWork() {
        var callbacks = new java.util.ArrayList<String>();
        var type = com.circulation.prototype_eng.api.machine.MachineType.builder(
                id("ordered_machine"), com.circulation.prototype_eng.localization.RecipeText.Cancelled, id("shape"))
            .onEvent(RecipeTickEvent.class, event -> {
                callbacks.add("reject");
                return ProcessResult.failure(true, new TextComponentString("Rejected"));
            })
            .onEvent(RecipeTickEvent.class, event -> {
                callbacks.add("later-machine");
                return ProcessResult.SUCCESS;
            })
            .onEvent(RecipeFailureEvent.class, event -> {
                callbacks.add("failure");
                assertEquals("Rejected", event.cause().getUnformattedText());
                return ProcessResult.SUCCESS;
            }).build();
        var recipe = new RecipeBuilder(id("ordered_recipe"), 1)
            .onEvent(RecipeTickEvent.class, event -> {
                callbacks.add("later-recipe");
                return ProcessResult.SUCCESS;
            }).build();
        var process = new RecipeProcess(new MachineInstance(type), recipe, 18);
        assertInstanceOf(ProcessResult.Failure.class, process.tick());
        assertEquals(List.of("reject", "failure"), callbacks);
        assertEquals(RecipeProcess.Lifecycle.FAILED, process.state().lifecycle());
        assertEquals(0, process.state().progress());
        assertEquals("Rejected", process.state().result().message().getUnformattedText());
    }

    @Test
    void throwingHandlerReleasesEveryRegisteredReservation() {
        var input = hatch(HatchMode.INPUT);
        var stock = Objects.requireNonNull(input.input());
        stock.insert(RAW, 10, Actionable.MODULATE);
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(input), List.of(), List.of()));
        var recipe = new RecipeBuilder(id("throw"), 1).onEvent(RecipeTickEvent.class, event -> {
            stock.context().lock();
            try {
                var token = stock.reserveExtract(stock.snapshot(), RAW, 2).reservation();
                event.addTransaction(new com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction() {
                    @Override public ProcessResult result() { return ProcessResult.SUCCESS; }
                    @Override public List<? extends com.circulation.prototype_eng.api.storage.ResourceReservation> reservations() { return List.of(token); }
                    @Override public void commit() {}
                    @Override public void rollback() {}
                });
            } finally {
                stock.context().unlock();
            }
            throw new IllegalStateException("Handler failed after acquiring a token");
        }).build();
        assertThrows(IllegalStateException.class, () -> new RecipeProcess(machine, recipe, 91).tick());
        assertEquals(10, stock.availableAmount(RAW));
    }

    @Test
    void retainedFailureSurvivesHostedSaveAndResumesTheSameExecution() {
        var failing = new AtomicBoolean(true);
        var recipe = new RecipeBuilder(id("saved_failure"), 1)
            .onEvent(RecipeTickEvent.class, event -> {
                if (event.phase() == RecipeEvent.Phase.PRE && failing.getAndSet(false))
                    return ProcessResult.failure(false, new TextComponentString("Retry this execution"));
                return ProcessResult.SUCCESS;
            }).build();
        var machine = new MachineInstance();
        var definitions = List.of(new WorkSlotDefinition("main", Set.of()));
        var host = new MachineWorkSlots(machine, definitions);
        machine.components().put(MachineWorkSlots.TYPE, host);
        var process = new RecipeProcess(machine, recipe, 33);
        assertTrue(host.start(process));
        host.tickProcesses();
        assertSame(process, host.slots().getFirst().process());
        assertEquals(WorkSlotStatus.FAILED, host.slots().getFirst().status());
        assertEquals(RecipeProcess.Lifecycle.RUNNING, process.state().lifecycle());
        var codec = new MachineWorkSlotsNbt("typed", List.of(RecipeProcessNbt.builder(recipe, "v1").build()));
        var saved = codec.encode(host);
        var otherMachine = new MachineInstance();
        var restored = new MachineWorkSlots(otherMachine, definitions);
        otherMachine.components().put(MachineWorkSlots.TYPE, restored);
        codec.restore(restored, saved);
        assertEquals(WorkSlotStatus.FAILED, restored.slots().getFirst().status());
        assertEquals("Retry this execution", Objects.requireNonNull(restored.slots().getFirst().process()).state().result().message().getUnformattedText());
        restored.tickProcesses();
        assertEquals(WorkSlotStatus.IDLE, restored.slots().getFirst().status());
        assertNull(restored.slots().getFirst().process());
    }

    @Test
    void poolClassRegistrationPreservesTerminalFailureAndDoesNotRunAgain() {
        var attempts = new AtomicInteger();
        var source = new RecipeBuilder(id("terminal"), 1).build();
        var configured = new com.circulation.prototype_eng.api.recipe.DefaultRecipePool(id("pool"), "tests.pool", List.of(source))
            .withEvent(RecipeTickEvent.class, event -> {
                attempts.incrementAndGet();
                return ProcessResult.failure(true, new TextComponentString("Discard this execution"));
            });
        var pool = configured.freeze(configured.recipes(), List.of());
        var recipe = pool.recipes().getFirst();
        var process = new RecipeProcess(new MachineInstance(), recipe, 8);
        assertInstanceOf(ProcessResult.Failure.class, process.tick());
        assertEquals(RecipeProcess.Lifecycle.FAILED, process.state().lifecycle());
        assertInstanceOf(ProcessResult.Failure.class, process.tick());
        assertEquals(1, attempts.get());
    }

    @Test
    void checkingChangesParallelismReversiblyAndPauseRetriesWithoutRepayingStart() {
        var input = hatch(HatchMode.INPUT);
        var output = hatch(HatchMode.OUTPUT);
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(input, output), List.of(), List.of()));
        var stock = Objects.requireNonNull(input.input());
        stock.insert(RAW, 10, Actionable.MODULATE);
        var ready = new AtomicBoolean();
        var starts = new AtomicInteger();
        var recipe = new RecipeBuilder(id("work"), 1)
            .addRequirement(RecipeRequirements.RESOURCES.requirement(id("resources"),
                new ResourceRequirement(List.of(new GenericStack(RAW, 2)), List.of(new GenericStack(RESULT, 1)))))
            .onEvent(RecipeCheckEvent.class, event -> {
                if (event.phase() == RecipeEvent.Phase.PRE) event.setParallelism(3);
                return ProcessResult.SUCCESS;
            })
            .onEvent(RecipeStartEvent.class, event -> {
                starts.incrementAndGet();
                return ProcessResult.SUCCESS;
            })
            .onEvent(RecipeTickEvent.class, event -> {
                return ready.get() ? ProcessResult.SUCCESS : ProcessResult.blocked(new TextComponentString("Waiting"));
            }).build();
        var process = new RecipeProcess(machine, recipe, 42);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertEquals(1, process.attributes().value(StandardMachineAttributes.PROCESS_PARALLELISM, 1));
        assertEquals(10, stock.availableAmount(RAW));
        assertEquals(0, starts.get());
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(0, process.state().progress());
        assertEquals(4, stock.availableAmount(RAW));
        assertEquals(1, starts.get());
        ready.set(true);
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(4, stock.availableAmount(RAW));
        assertEquals(3, Objects.requireNonNull(output.output()).availableAmount(RESULT));
    }

    @Test
    void postTickFailureRollsBackIoAndFailureCallbackCanKeepTheProcess() {
        var output = hatch(HatchMode.OUTPUT);
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(output), List.of(), List.of()));
        var fail = new AtomicBoolean(true);
        var recipe = new RecipeBuilder(id("post"), 1)
            .addRequirement(RecipeRequirements.RESOURCES.requirement(id("io"),
                new ResourceRequirement(List.of(), List.of(), List.of(new GenericStack(RESULT, 2)), List.of(), false)))
            .onEvent(RecipeTickEvent.class, event -> {
                if (event.phase() == RecipeEvent.Phase.POST && fail.getAndSet(false))
                    return ProcessResult.failure(true, new TextComponentString("Fatal"));
                return ProcessResult.SUCCESS;
            })
            .onEvent(RecipeFailureEvent.class, event -> {
                assertTrue(event.destructRecipe());
                return ProcessResult.failure(false, new TextComponentString("Paused by failure handler"));
            }).build();
        var process = new RecipeProcess(machine, recipe, 9);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(RecipeProcess.Lifecycle.RUNNING, process.state().lifecycle());
        assertTrue(process.state().result().failed());
        assertEquals(0, Objects.requireNonNull(output.output()).availableAmount(RESULT));
        assertEquals("Paused by failure handler", process.state().result().message().getUnformattedText());
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(2, Objects.requireNonNull(output.output()).availableAmount(RESULT));
    }

    @Test
    void typedOutputCallbackGetsImmutableInputsAndCompleteEditableProducts() {
        var output = hatch(HatchMode.OUTPUT);
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(output), List.of(), List.of()));
        var recipe = new RecipeBuilder(id("output"), 0).randomOutput(id("roll"), RESULT, 1, 3)
            .onEvent(RecipeOutputEvent.class, event -> {
                assertThrows(UnsupportedOperationException.class, () -> event.inputs().add(new GenericStack(RAW, 1)));
                event.outputs().clear();
                event.outputs().add(new GenericStack(RAW, 2));
            }).build();
        var copy = RecipeBuilder.from(recipe).build();
        assertEquals(recipe.events(), copy.events());
        assertSame(ProcessResult.SUCCESS, new RecipeProcess(machine, copy, 7).tick());
        assertEquals(2, Objects.requireNonNull(output.output()).availableAmount(RAW));
        assertEquals(0, Objects.requireNonNull(output.output()).availableAmount(RESULT));
    }
}
