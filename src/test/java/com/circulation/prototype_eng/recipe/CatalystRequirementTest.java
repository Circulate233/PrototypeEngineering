package com.circulation.prototype_eng.recipe;

import ae2.api.config.Actionable;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.client.jei.JeiPatternRecipe;
import com.circulation.prototype_eng.api.client.jei.JeiRecipeDisplay;
import com.circulation.prototype_eng.api.client.jei.RecipeJeiDisplays;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.overlay.EnergyRequirementPatch;
import com.circulation.prototype_eng.api.recipe.overlay.RecipeOverlayTypes;
import com.circulation.prototype_eng.api.recipe.overlay.ResourceRequirementPatch;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.CatalystRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveModifierDescriptor;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveModifiers;
import com.circulation.prototype_eng.api.recipe.selective.SelectiveState;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.ResourceStorage;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.integration.jei.DefaultRecipeDisplays;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalystRequirementTest {
    private static final KeyType TYPE = new KeyType("catalyst_fixture");
    private static final Key CATALYST = new Key(TYPE, "external_ae_key");
    private static final Key MATERIAL = new Key(TYPE, "material");
    private static final Key PRODUCT = new Key(TYPE, "product");

    private static ResourceLocation id(String path) {
        return new ResourceLocation("catalyst_fixture", path);
    }

    @Test
    void catalystChangesStartInputsAndEnergyBeforeReservationsAndRestoresEffectsWithoutReplay() {
        var fixture = new Fixture();
        var materials = RecipeRequirements.RESOURCES.requirement(id("materials"), new ResourceRequirement(
            List.of(new GenericStack(MATERIAL, 10)), List.of(new GenericStack(PRODUCT, 1))));
        var energy = RecipeRequirements.ENERGY.requirement(id("energy"), new EnergyRequirement(12, 0, 0, 0, false));
        var applications = new AtomicInteger();
        var catalyst = CatalystRequirement.of(id("catalyst"), new GenericStack(CATALYST, 2), 100, List.of(
            new SelectiveModifierDescriptor(id("discount"), context -> {
                applications.incrementAndGet();
                context.putRequirementOverlay(materials, "materials", RecipeOverlayTypes.RESOURCE_IO,
                    new ResourceRequirementPatch(List.of(new GenericStack(MATERIAL, 3)), null, null,
                        List.of(new GenericStack(PRODUCT, 2)), -1, 200));
                context.putRequirementOverlay(energy, "energy", RecipeOverlayTypes.ENERGY_RATES,
                    new EnergyRequirementPatch(4, -1, -1, -1, -1));
                context.mulProcessSpeed("speed", 2);
            })));
        var process = fixture.process(3, materials, energy, catalyst);
        fixture.input.insert(CATALYST, 2, Actionable.MODULATE);
        fixture.input.insert(MATERIAL, 5, Actionable.MODULATE);
        fixture.power.receiveEnergy(4, Actionable.MODULATE);
        assertInstanceOf(ProcessResult.Blocked.class, process.tick());
        assertEquals(2, fixture.input.availableAmount(CATALYST));
        assertEquals(4, fixture.power.storedEnergy());
        assertNull(SelectiveState.getOrCreate(process).selection(catalyst.path(null)));

        fixture.input.insert(MATERIAL, 1, Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.probeStart(process));
        assertEquals(2, fixture.input.availableAmount(CATALYST));
        assertEquals(6, fixture.input.availableAmount(MATERIAL));
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(0, fixture.input.amount(CATALYST));
        assertEquals(0, fixture.input.amount(MATERIAL));
        assertEquals(0, fixture.power.storedEnergy());
        assertEquals(List.of(new GenericStack(PRODUCT, 4)), process.outputs().outputs());
        assertTrue(process.outputs().inputs().contains(new GenericStack(CATALYST, 2)));

        var codec = RecipeProcessNbt.builder(process.recipe(), "catalyst-v1")
                                    .resources(new ResourceKeyNbt(id -> id.equals(TYPE.getId()) ? TYPE : null)).build();
        int appliedBeforeRestore = applications.get();
        var restored = codec.decode(fixture.machine, codec.encode(process));
        assertEquals(2, restored.attributes().value(StandardMachineAttributes.PROCESS_SPEED));
        assertSame(ProcessResult.SUCCESS, restored.tick());
        assertEquals(4, fixture.output.amount(PRODUCT));
        assertEquals(1, restored.attributes().value(StandardMachineAttributes.PROCESS_SPEED));
        assertEquals(appliedBeforeRestore, applications.get());
    }

    @Test
    void oneNonConsumedCatalystServesAllParallelsAndMissingInputLeavesTheRecipeAvailable() {
        var fixture = new Fixture();
        var catalyst = CatalystRequirement.of(id("catalyst"), new GenericStack(CATALYST, 1), 0,
            List.of(SelectiveModifiers.processSpeedMultiplier(id("boost"), "speed", 2)));
        var missing = fixture.process(5, catalyst);
        assertSame(ProcessResult.SUCCESS, missing.tick());
        assertEquals(1, missing.state().progress());

        fixture.input.insert(CATALYST, 1, Actionable.MODULATE);
        var matching = fixture.process(5, catalyst);
        matching.attributes().setBase(StandardMachineAttributes.PROCESS_PARALLELISM, 3);
        assertSame(ProcessResult.SUCCESS, matching.tick());
        assertEquals(2, matching.state().progress());
        assertEquals(1, fixture.input.availableAmount(CATALYST));
    }

    @Test
    void triesOrderedCatalystsAndLeavesOptionalCandidatesOutOfProcessingPatterns() {
        var fixture = new Fixture();
        fixture.input.insert(MATERIAL, 1, Actionable.MODULATE);
        fixture.input.insert(CATALYST, 2, Actionable.MODULATE);
        var index = new AtomicInteger(-1);
        var options = new CatalystRequirement(List.of(new GenericStack(MATERIAL, 2), new GenericStack(CATALYST, 1)),
            100, List.of(new SelectiveModifierDescriptor(id("choice"), context -> index.set(context.candidateIndex()))),
            List.of("Optional effect"));
        var process = fixture.process(5, RecipeRequirements.CATALYST.requirement(id("alternatives"), options));
        assertSame(ProcessResult.SUCCESS, process.tick());
        assertEquals(1, index.get());
        assertEquals(1, fixture.input.availableAmount(MATERIAL));
        assertEquals(1, fixture.input.amount(CATALYST));

        var display = DefaultRecipeDisplays.describe(process.recipe(), new RecipeJeiDisplays());
        assertEquals(options.candidates(), display.resources().stream().map(JeiRecipeDisplay.Resource::stack).toList());
        assertSame(display.resources().get(0).candidates(), display.resources().get(1).candidates());
        var pattern = JeiPatternRecipe.fromGroups(List.of(display.resources()), List.of(), process.recipe().durationTicks());
        assertTrue(pattern.inputs().isEmpty());
    }

    @Test
    void modifierFailureReleasesEarlierEffectsAndTheCatalystReservation() {
        var fixture = new Fixture();
        fixture.input.insert(CATALYST, 1, Actionable.MODULATE);
        var failure = new IllegalStateException("catalyst test");
        var catalyst = CatalystRequirement.of(id("catalyst"), new GenericStack(CATALYST, 1), 100, List.of(
            SelectiveModifiers.processSpeedMultiplier(id("boost"), "speed", 2),
            new SelectiveModifierDescriptor(id("failure"), _ -> {
                throw failure;
            })));
        var process = fixture.process(5, catalyst);
        assertSame(failure, assertThrows(IllegalStateException.class, process::tick));
        assertEquals(1, fixture.input.availableAmount(CATALYST));
        assertEquals(1, process.attributes().value(StandardMachineAttributes.PROCESS_SPEED));
        assertNull(SelectiveState.getOrCreate(process).selection(catalyst.path(null)));
    }

    private static final class Fixture {
        private final BufferedResourceHatch hatch = new BufferedResourceHatch(HatchMode.MIXED, 2,
            Reference2LongMaps.singleton(TYPE, 100), () -> {
        });
        private final MachineInstance machine = new MachineInstance();
        private final EnergyBuffer power = new EnergyBuffer(100, () -> {
        });
        private final @NotNull ResourceStorage input = Objects.requireNonNull(hatch.input());
        private final @NotNull ResourceStorage output = Objects.requireNonNull(hatch.output());

        private RecipeProcess process(int ticks, RecipeRequirement<?>... requirements) {
            machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(hatch), List.of(power), List.of()));
            return new RecipeProcess(machine, new MachineRecipe(id("recipe"), ticks, List.of(requirements)), 21);
        }
    }
}
