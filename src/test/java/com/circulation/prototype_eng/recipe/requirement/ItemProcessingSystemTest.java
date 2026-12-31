package com.circulation.prototype_eng.recipe.requirement;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKeyType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.ItemProcessingRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedCancellationToken;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedDeadline;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.ResourceStorage;
import com.circulation.prototype_eng.recipe.RecipeStageExecutor;
import com.circulation.prototype_eng.scheduler.planned.PlannedTaskExecutor;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.testsupport.TestResources;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemProcessingSystemTest {
    private static final ResourceLocation ID = new ResourceLocation("item_processing_test", "recipe");

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void nonItemStockIsRejectedWithoutWaitingForForge() throws Exception {
        var type = new TestResources.KeyType("non_item");
        var key = new TestResources.Key(type, "sample");
        var input = new BufferedResourceHatch(HatchMode.INPUT, 1, Reference2LongMaps.singleton(type, 64), () -> {});
        assertEquals(1, Objects.requireNonNull(input.input()).insert(key, 1, Actionable.MODULATE));
        assertRejectedOnWorker(input, ItemProcessingRequirement.fuel(ID, 1));
    }

    @Test
    void toolFilterSkipsUnrelatedStockWithoutVisitingTheOwner() throws Exception {
        var tool = ItemProcessingRequirement.tool(ID, candidate -> {
            assertTrue(RecipeOwnerCalls.onWorker());
            return candidate.getItem() == Items.IRON_AXE;
        }, 1);
        assertRejectedOnWorker(input(key(new ItemStack(Items.WOODEN_AXE)), 1), tool);
        var output = hatch(HatchMode.OUTPUT);
        assertSame(ProcessResult.SUCCESS, start(tool, input(key(new ItemStack(Items.IRON_AXE)), 1), output));
        var worn = new ItemStack(Items.IRON_AXE);
        worn.setItemDamage(1);
        assertEquals(1, Objects.requireNonNull(output.output()).amount(key(worn)));
    }

    private static void assertRejectedOnWorker(BufferedResourceHatch input, RecipeRequirement<?> requirement) throws Exception {
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(new WorkerHatch(input)), List.of(), List.of()));
        var process = new RecipeProcess(machine, new MachineRecipe(ID, 1, List.of(requirement)), 0);
        var calls = new RecipeOwnerCalls();
        var task = new FutureTask<>(() -> calls.runLane(() ->
            assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.probeStart(process))), null);
        Thread.startVirtualThread(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void toolPredicateRunsOnOwnerInStockOrderAndStopsAfterChoosingATool() {
        var owner = Thread.currentThread();
        var first = key(new ItemStack(Items.WOODEN_AXE));
        var chosenStack = new ItemStack(Items.IRON_AXE);
        var chosen = key(chosenStack);
        var later = key(new ItemStack(Items.DIAMOND_AXE));
        var firstInput = input(first, 1);
        var chosenInput = input(chosen, 1);
        var laterInput = input(later, 1);
        var output = hatch(HatchMode.OUTPUT);
        var visited = new ObjectArrayList<AEItemKey>();
        var requirement = ItemProcessingRequirement.tool(ID, CallbackThread.OWNER, candidate -> {
            assertSame(owner, Thread.currentThread());
            visited.add(candidate);
            return !first.equals(candidate);
        }, 1);

        assertSame(ProcessResult.SUCCESS, start(requirement, input(key(new ItemStack(Items.APPLE)), 1),
            firstInput, chosenInput, laterInput, output));
        assertEquals(List.of(first, chosen), visited);
        assertEquals(1, Objects.requireNonNull(firstInput.input()).amount(first));
        assertEquals(0, Objects.requireNonNull(chosenInput.input()).amount(chosen));
        assertEquals(1, Objects.requireNonNull(laterInput.input()).amount(later));
        chosenStack.setItemDamage(1);
        assertEquals(1, Objects.requireNonNull(output.output()).amount(key(chosenStack)));
    }

    @Test
    void fuelReturnsContainersForRoundedConsumptionAndReleasesInputWhenOutputIsMissing() {
        var lavaBucket = new ItemStack(Items.LAVA_BUCKET);
        int burn = TileEntityFurnace.getItemBurnTime(lavaBucket);
        assertTrue(burn > 1);
        var fuel = key(lavaBucket);
        var input = input(fuel, 3);
        var contents = Objects.requireNonNull(input.input());
        var requirement = ItemProcessingRequirement.fuel(ID, burn + 1L);
        assertInstanceOf(ProcessResult.Blocked.class, start(requirement, input));
        assertEquals(3, contents.availableAmount(fuel));

        var output = hatch(HatchMode.OUTPUT);
        assertSame(ProcessResult.SUCCESS, start(requirement, input, output));
        assertEquals(1, contents.amount(fuel));
        assertEquals(2, Objects.requireNonNull(output.output()).amount(key(new ItemStack(Items.BUCKET))));
    }

    private static AEItemKey key(ItemStack stack) {
        return Objects.requireNonNull(AEItemKey.of(stack));
    }

    private static BufferedResourceHatch hatch(HatchMode mode) {
        return new BufferedResourceHatch(mode, 1, Reference2LongMaps.singleton(AEKeyType.items(), 64), () -> {});
    }

    private static BufferedResourceHatch input(AEItemKey key, long amount) {
        var hatch = hatch(HatchMode.INPUT);
        assertEquals(amount, Objects.requireNonNull(hatch.input()).insert(key, amount, Actionable.MODULATE));
        return hatch;
    }

    private static ProcessResult start(RecipeRequirement<?> requirement, BufferedResourceHatch... hatches) {
        var workerHatches = new ObjectArrayList<ResourceHatch>(hatches.length);
        for (var hatch : hatches) workerHatches.add(new WorkerHatch(hatch));
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(workerHatches, List.of(), List.of()));
        var process = new RecipeProcess(machine, new MachineRecipe(ID, 1, List.of(requirement)), 0);
        var calls = new RecipeOwnerCalls();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var tasks = new PlannedTaskExecutor(executor, new ExecutorService[]{executor});
            var job = new PlannedTaskExecutor.Job<>(new PlannedCancellationToken(), () -> {
                var result = new AtomicReference<ProcessResult>();
                calls.runLane(() -> result.set(RecipeStageExecutor.execute(process, RecipeStage.START)));
                return result.get();
            });
            var batch = tasks.runPrepare(List.of(job), PlannedDeadline.after(Duration.ofSeconds(5)), _ -> {}, calls);
            batch.awaitQuiescence();
            return switch (batch.results().getFirst()) {
                case PlannedTaskExecutor.Success<ProcessResult>(var result) -> result;
                case PlannedTaskExecutor.Failure<ProcessResult>(var failure) -> throw new AssertionError(failure);
                case PlannedTaskExecutor.Stopped<ProcessResult>(var reason, _) -> throw new AssertionError(reason);
            };
        }
    }

    private record WorkerHatch(BufferedResourceHatch backing) implements ResourceHatch {
        @Override
        public @Nullable ResourceStorage input() {
            return backing.input();
        }

        @Override
        public @Nullable ResourceStorage output() {
            return backing.output();
        }

        @Override
        public boolean isValid() {
            assertTrue(RecipeOwnerCalls.onWorker());
            return backing.isValid();
        }
    }
}
