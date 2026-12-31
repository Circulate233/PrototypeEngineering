package com.circulation.prototype_eng.recipe;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlotsNbt;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotDefinition;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.event.RecipeCheckEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeStartEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.CheckpointRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementTransaction;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.SelectiveRequirement;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceReservation;
import com.circulation.prototype_eng.localization.RecipeText;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import it.unimi.dsi.fastutil.objects.Reference2LongArrayMap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TypedRecipeEventsTest {
    private static final KeyType TYPE = new KeyType("typed_event");
    private static final Key RAW = new Key(TYPE, "raw");
    private static final Key RESULT = new Key(TYPE, "result");

    private static BufferedResourceHatch hatch(HatchMode mode) {
        var capacities = new Reference2LongArrayMap<AEKeyType>();
        capacities.put(TYPE, 100);
        return new BufferedResourceHatch(mode, 2, capacities, () -> {
        });
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("typed_event", path);
    }

    @Test
    void batchedRollbackRetainsEveryFailureAndResumesTheWorkerCleanup() throws Exception {
        var owner = Thread.currentThread();
        var calls = new RecipeOwnerCalls();
        var process = new RecipeProcess(new MachineInstance(), new RecipeBuilder(id("rollback"), 1).build(), 0);
        var event = new RecipeStartEvent(process, RecipeEvent.Phase.PRE);
        var first = new IllegalStateException("first");
        var second = new AssertionError("second");
        var cleaned = new AtomicBoolean();
        record Step(Runnable action) implements RequirementTransaction {
            @Override public ProcessResult result() { return ProcessResult.SUCCESS; }
            @Override public void commit() { throw new AssertionError("Unexpected commit"); }
            @Override public void rollback() { action.run(); }
        }
        event.addTransaction(CallbackThread.ASYNC, new Step(() -> {
            assertTrue(RecipeOwnerCalls.onWorkerFor(owner));
            cleaned.set(true);
        }));
        event.addTransaction(CallbackThread.OWNER, new Step(() -> {
            assertSame(owner, Thread.currentThread());
            throw second;
        }));
        event.addTransaction(CallbackThread.OWNER, new Step(() -> {
            assertSame(owner, Thread.currentThread());
            throw first;
        }));
        var task = new FutureTask<>(() -> calls.runLane(() ->
            assertSame(first, assertThrows(IllegalStateException.class, event::rollback))), null);
        Thread.startVirtualThread(task);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!task.isDone() && System.nanoTime() < deadline) calls.service(TimeUnit.MILLISECONDS.toNanos(1));
        task.get(5, TimeUnit.SECONDS);
        assertTrue(cleaned.get());
        assertEquals(List.of(second), List.of(first.getSuppressed()));
    }

    @Test
    void machineRejectionStopsLaterCallbacksAndFailureSuccessDoesNotCompleteRolledBackWork() {
        var callbacks = new ArrayList<String>();
        var type = MachineType.builder(id("ordered_machine"), RecipeText.Cancelled, id("shape"))
                              .onEvent(RecipeTickEvent.class, _ -> {
                                  callbacks.add("reject");
                                  return ProcessResult.failure(true, new TextComponentString("Rejected"));
                              })
                              .onEvent(RecipeTickEvent.class, _ -> {
                                  callbacks.add("later-machine");
                                  return ProcessResult.SUCCESS;
                              })
                              .onEvent(RecipeFailureEvent.class, event -> {
                                  callbacks.add("failure");
                                  assertEquals("Rejected", event.cause().getUnformattedText());
                                  return ProcessResult.SUCCESS;
                              }).build();
        var recipe = new RecipeBuilder(id("ordered_recipe"), 1)
            .onEvent(RecipeTickEvent.class, _ -> {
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
                var token = Objects.requireNonNull(stock.reserveExtract(stock.snapshot(), RAW, 2).reservation());
                event.addTransaction(new RequirementTransaction() {
                    @Override
                    public ProcessResult result() {
                        return ProcessResult.SUCCESS;
                    }

                    @Override
                    public List<? extends ResourceReservation> reservations() {
                        return List.of(token);
                    }

                    @Override
                    public void commit() {
                    }

                    @Override
                    public void rollback() {
                    }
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
        var configured = new DefaultRecipePool(id("pool"), "tests.pool", List.of(source))
            .withEvent(RecipeTickEvent.class, _ -> {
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
            .onEvent(RecipeStartEvent.class, _ -> {
                starts.incrementAndGet();
                return ProcessResult.SUCCESS;
            })
            .onEvent(RecipeTickEvent.class, _ -> ready.get() ? ProcessResult.SUCCESS : ProcessResult.blocked(new TextComponentString("Waiting")))
            .build();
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
    void resetAndRestoreKeepCommittedCheckpointAndStartIoWithoutReplayingThem() {
        var input = hatch(HatchMode.INPUT);
        var output = hatch(HatchMode.OUTPUT);
        var stock = Objects.requireNonNull(input.input());
        var products = Objects.requireNonNull(output.output());
        stock.insert(RAW, 10, Actionable.MODULATE);
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(input, output), List.of(), List.of()));
        var checkpointIo = RecipeRequirements.RESOURCES.requirement(id("checkpoint_io"),
            new ResourceRequirement(List.of(), List.of(new GenericStack(RESULT, 3))));
        var selection = RecipeRequirements.SELECTIVE.requirement(id("checkpoint_selection"), new SelectiveRequirement(List.of(checkpointIo)));
        var fail = new AtomicBoolean();
        var recipe = new RecipeBuilder(id("checkpoint_rewind"), 4)
            .addRequirement(RecipeRequirements.RESOURCES.requirement(id("base_io"),
                new ResourceRequirement(List.of(new GenericStack(RAW, 2)), List.of(), List.of(new GenericStack(RESULT, 1)), List.of(), false)))
            .addRequirement(RecipeRequirements.CHECKPOINT.requirement(id("checkpoint"), new CheckpointRequirement(2, selection, true)))
            .onEvent(RecipeTickEvent.class, event -> fail.get() && event.phase() == RecipeEvent.Phase.POST
                ? ProcessResult.failure(false, new TextComponentString("Interrupted")) : ProcessResult.SUCCESS)
            .onEvent(RecipeFailureEvent.class, event -> {
                assertTrue(event.canChangeProgress());
                assertThrows(IllegalArgumentException.class, () -> event.setRetryProgress(Double.NaN));
                assertThrows(IllegalArgumentException.class, () -> event.setRetryProgress(event.progress() + 1));
                event.resetProgress();
                return ProcessResult.SUCCESS;
            }).build();
        var codec = RecipeProcessNbt.builder(recipe, "rewind")
                                    .resources(new ResourceKeyNbt(location -> location.equals(TYPE.getId()) ? TYPE : null)).build();
        var process = new RecipeProcess(machine, recipe, 33);
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(5, products.amount(RESULT));
        assertEquals(process.state(), codec.decode(machine, codec.encode(process)).state());

        fail.set(true);
        assertTrue(process.tick().failed());
        assertEquals(0, process.state().progress());
        assertEquals(2, process.state().successfulTicks());
        assertEquals(5, products.amount(RESULT));
        var restored = codec.decode(machine, codec.encode(process));
        assertEquals(process.identity(), restored.identity());
        assertEquals(process.state(), restored.state());

        fail.set(false);
        for (int tick = 0; tick < recipe.durationTicks(); tick++) assertSame(ProcessResult.SUCCESS, restored.tick());
        assertEquals(8, stock.amount(RAW));
        assertEquals(9, products.amount(RESULT));
        assertEquals(6, restored.state().successfulTicks());
        assertEquals(RecipeProcess.Lifecycle.COMPLETED, restored.state().lifecycle());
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
