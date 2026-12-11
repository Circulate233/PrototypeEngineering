package com.circulation.prototype_eng.recipe;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.client.jei.RecipeJeiDisplays;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.event.RecipeExecutionEvent;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.matching.NamedResourceMatcher;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.probability.ResourceChance;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.CheckpointRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.DynamicInputGroup;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.InventoryInputRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RandomResourceAmount;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourcePresenceRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.localization.JeiText;
import com.circulation.prototype_eng.localization.MachineGuiText;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import it.unimi.dsi.fastutil.objects.Reference2LongArrayMap;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourcePresenceRequirementTest {
    private static final KeyType TYPE = new KeyType("resource_presence");
    private static final Key CATALYST = new Key(TYPE, "catalyst");
    private static final Key MATERIAL = new Key(TYPE, "material");
    private static final Key OUTPUT = new Key(TYPE, "output");

    private static MachineInstance machine(BufferedResourceHatch... hatches) {
        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(hatches), List.of(), List.of()));
        return machine;
    }

    private static BufferedResourceHatch hatch(HatchMode mode) {
        var capacities = new Reference2LongArrayMap<AEKeyType>();
        capacities.put(TYPE, 10_000);
        return new BufferedResourceHatch(mode, 3, capacities, () -> {
        });
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("presence_test", path);
    }

    @Test
    void probesAndExecutionRecheckSharedCatalystsWithoutConsumingOrMultiplyingThem() {
        var input = hatch(HatchMode.INPUT);
        var output = hatch(HatchMode.OUTPUT);
        var stock = Objects.requireNonNull(input.input());
        var product = Objects.requireNonNull(output.output());
        var machine = machine(input, output);
        var recipe = new RecipeBuilder(id("recipe"), 1)
            .addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(id("presence"),
                new ResourcePresenceRequirement(List.of(new GenericStack(CATALYST, 1)))))
            .addInput(id("materials"), new GenericStack(MATERIAL, 1))
            .addOutput(id("materials"), new GenericStack(OUTPUT, 1)).build();
        stock.insert(CATALYST, 1, Actionable.MODULATE);
        stock.insert(MATERIAL, 3, Actionable.MODULATE);
        var process = new RecipeProcess(machine, recipe, 17);
        process.attributes().setResolvedBase(StandardMachineAttributes.PROCESS_PARALLELISM, 3);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertEquals(1, stock.availableAmount(CATALYST));
        assertEquals(3, stock.availableAmount(MATERIAL));
        stock.extract(CATALYST, 1, Actionable.MODULATE);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(3, stock.availableAmount(MATERIAL));
        stock.insert(CATALYST, 1, Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(1, stock.availableAmount(CATALYST));
        assertEquals(0, stock.availableAmount(MATERIAL));
        assertEquals(3, product.amount(OUTPUT));
    }

    @Test
    void failedMultiResourceChecksReleaseAllTemporaryReservations() {
        var input = hatch(HatchMode.INPUT);
        var stock = Objects.requireNonNull(input.input());
        stock.insert(CATALYST, 7, Actionable.MODULATE);
        var recipe = new RecipeBuilder(id("missing"), 1)
            .addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(id("presence"),
                new ResourcePresenceRequirement(List.of(new GenericStack(CATALYST, 7), new GenericStack(MATERIAL, 2))))).build();
        var process = new RecipeProcess(machine(input), recipe, 19);
        assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.probeStart(process));
        assertEquals(7, stock.availableAmount(CATALYST));
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(7, stock.availableAmount(CATALYST));
        stock.insert(MATERIAL, 2, Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(7, stock.availableAmount(CATALYST));
        assertEquals(2, stock.availableAmount(MATERIAL));
    }

    @Test
    void dynamicCatalystsMatchRealInventoryAndDisplayTheirNonconsumingCondition() {
        var input = hatch(HatchMode.INPUT);
        var stock = Objects.requireNonNull(input.input());
        stock.insert(CATALYST, 1, Actionable.MODULATE);
        var matcher = new NamedResourceMatcher(id("matcher"), (candidate, _) -> candidate.equals(CATALYST));
        var dynamic = new DynamicInputGroup(matcher, MATERIAL, 1, List.of(MATERIAL), 8);
        var payload = new ResourceRequirement(List.of(), List.of(), List.of(), List.of(), false,
            ResourceChance.ALWAYS, null, List.of(), List.of(dynamic));
        var recipe = new RecipeBuilder(id("dynamic"), 1)
            .addRequirement(RecipeRequirements.RESOURCE_PRESENCE.requirement(id("presence"),
                new ResourcePresenceRequirement(payload))).build();
        var process = new RecipeProcess(machine(input), recipe, 23);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(1, stock.availableAmount(CATALYST));
        var displays = new RecipeJeiDisplays();
        displays.freeze();
        var display = displays.describe(recipe);
        assertTrue(display.resources().stream().flatMap(row -> row.details().stream())
                          .anyMatch(text -> text.text() == JeiText.NotConsumed));
    }

    @Test
    void inventorySelectionRechecksStockAndCommitsOnlyTheFinalParallelQuantities() {
        var input = hatch(HatchMode.INPUT);
        var stock = Objects.requireNonNull(input.input());
        var dynamic = new InventoryInputRequirement((available, parallels) ->
            available.stream().anyMatch(stack -> stack.what().equals(CATALYST) && stack.amount() >= parallels)
                ? ProcessResult.SUCCESS : new ProcessResult.Blocked("missing catalyst"),
            (available, parallels, consumption) -> {
                Assertions.assertThrows(UnsupportedOperationException.class, available::clear);
                consumption.add(new GenericStack(MATERIAL, parallels));
            });
        var recipe = new RecipeBuilder(id("inventory"), 1)
            .addRequirement(RecipeRequirements.INVENTORY_INPUT.requirement(id("choose"), dynamic)).build();
        var process = new RecipeProcess(machine(input), recipe, 19);
        process.attributes().setResolvedBase(StandardMachineAttributes.PROCESS_PARALLELISM, 3);
        stock.insert(MATERIAL, 3, Actionable.MODULATE);
        assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.probeStart(process));
        stock.insert(CATALYST, 3, Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertEquals(3, stock.availableAmount(MATERIAL));
        stock.extract(MATERIAL, 1, Actionable.MODULATE);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(2, stock.availableAmount(MATERIAL));
        stock.insert(MATERIAL, 1, Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(0, stock.availableAmount(MATERIAL));
        assertEquals(3, stock.availableAmount(CATALYST));
    }

    @Test
    void resultEventReceivesActualRollsAndReloadDeliversOnlyEditedProducts() {
        var input = hatch(HatchMode.INPUT);
        var output = hatch(HatchMode.OUTPUT);
        var owner = machine(input);
        var stock = Objects.requireNonNull(input.input());
        stock.insert(MATERIAL, 100, Actionable.MODULATE);
        var observed = new long[2];
        var callbacks = new AtomicInteger();
        var recipe = new RecipeBuilder(id("rolled"), 2)
            .randomInput(id("take"), MATERIAL, 2, 5)
            .randomOutput(id("give"), MATERIAL, 1, 4)
            .onResults((_, consumed, produced) -> {
                callbacks.incrementAndGet();
                Assertions.assertThrows(UnsupportedOperationException.class, consumed::clear);
                observed[0] = consumed.getFirst().amount();
                observed[1] = produced.removeFirst().amount();
                produced.add(new GenericStack(CATALYST, observed[0] + observed[1]));
            }).build();
        var process = new RecipeProcess(owner, recipe, 98);
        process.attributes().setResolvedBase(StandardMachineAttributes.PROCESS_PARALLELISM, 3);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertEquals(0, callbacks.get());
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(100 - stock.availableAmount(MATERIAL), observed[0]);
        assertTrue(observed[1] >= 3 && observed[1] <= 12);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        var codec = RecipeProcessNbt.builder(recipe, "result")
                                    .resources(new ResourceKeyNbt(_ -> TYPE)).build();
        var restored = codec.decode(machine(input, output), codec.encode(process));
        assertSame(ProcessResult.SUCCESS, restored.tick());
        assertEquals(1, callbacks.get());
        var products = Objects.requireNonNull(output.output());
        assertEquals(0, products.availableAmount(MATERIAL));
        assertEquals(observed[0] + observed[1], products.availableAmount(CATALYST));
    }

    @Test
    void checkpointAndTickProduceAtTheirOwnStagesAndEnergyReportsAcceptedTransfers() {
        var output = hatch(HatchMode.OUTPUT);
        var generated = new EnergyBuffer(3, () -> {
        });
        var stages = new ArrayList<RecipeExecutionEvent.Kind>();
        var type = MachineType.builder(id("stages"),
                                  MachineGuiText.Idle, id("structure"))
                              .onEvent(RecipeExecutionEvent.class, event -> stages.add(event.kind())).build();
        var machine = new MachineInstance(type);
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(output), List.of(), List.of(generated)));
        var checkpoint = RecipeRequirements.RANDOM_AMOUNT.requirement(id("checkpoint_output"),
            new RandomResourceAmount(CATALYST, 5, 5, false));
        var recipe = new RecipeBuilder(id("stages"), 2)
            .addRequirement(RecipeRequirements.CHECKPOINT.requirement(id("checkpoint"),
                new CheckpointRequirement(1, checkpoint)))
            .addRequirement(RecipeRequirements.RESOURCES.requirement(id("tick"),
                new ResourceRequirement(List.of(), List.of(), List.of(new GenericStack(MATERIAL, 2)), List.of(), false)))
            .addRequirement(RecipeRequirements.ENERGY.requirement(id("power"),
                new EnergyRequirement(0, 0, 10, 0, true)))
            .onResults((_, _, outputs) -> assertTrue(outputs.isEmpty())).build();
        var process = new RecipeProcess(machine, recipe, 16);
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(BigInteger.valueOf(3), process.lastTickEnergy(false));
        var stock = Objects.requireNonNull(output.output());
        assertEquals(2, stock.availableAmount(MATERIAL));
        assertEquals(5, stock.availableAmount(CATALYST));
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(BigInteger.ZERO, process.lastTickEnergy(false));
        assertEquals(4, stock.availableAmount(MATERIAL));
        assertEquals(5, stock.availableAmount(CATALYST));
        assertEquals(List.of("STARTED", "TICKED", "TICKED", "FINISHED"), stages.stream().map(Enum::name).toList());
    }
}
