package com.circulation.prototype_eng.integration.appflux;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.energy.EnergyInput;
import com.circulation.prototype_eng.api.energy.EnergyOutput;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.api.machine.persistence.MachineAssembly;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessCodecs;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.recipe.scanning.ScanLimits;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.ResourceStorage;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import com.circulation.prototype_eng.api.structure.StructureHatchBinding;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.localization.RecipeText;
import com.circulation.prototype_eng.recipe.RecipeStageExecutor;
import com.circulation.prototype_eng.storage.BufferedResourceHatch;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import com.glodblock.github.appflux.common.me.key.FluxKey;
import com.glodblock.github.appflux.common.me.key.type.EnergyType;
import com.glodblock.github.appflux.common.me.key.type.FluxKeyType;
import it.unimi.dsi.fastutil.objects.Reference2LongArrayMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppliedFluxIntegrationTest {
    private static final KeyType MATERIALS = new KeyType("appflux_materials");
    private static final Key MATERIAL = new Key(MATERIALS, "material");
    private static Capability<ResourceHatch> previousResource;
    private static Capability<EnergyInput> previousInput;
    private static Capability<EnergyOutput> previousOutput;

    @BeforeAll
    static void setup() throws ReflectiveOperationException {
        if (!AEKeyTypes.getAll().contains(FluxKeyType.TYPE)) AEKeyTypes.register(FluxKeyType.TYPE);
        AEKeyTypes.register(MATERIALS);
        previousResource = HatchCapabilities.RESOURCE;
        previousInput = HatchCapabilities.ENERGY_INPUT;
        previousOutput = HatchCapabilities.ENERGY_OUTPUT;
        HatchCapabilities.RESOURCE = capability(ResourceHatch.class);
        HatchCapabilities.ENERGY_INPUT = capability(EnergyInput.class);
        HatchCapabilities.ENERGY_OUTPUT = capability(EnergyOutput.class);
        AppliedFluxIntegration.register();
    }

    @AfterAll
    static void restoreCapabilities() {
        HatchCapabilities.RESOURCE = previousResource;
        HatchCapabilities.ENERGY_INPUT = previousInput;
        HatchCapabilities.ENERGY_OUTPUT = previousOutput;
        HatchCapabilities.registerResourceEnergyInputs(_ -> null);
    }

    @SuppressWarnings("unchecked")
    private static <T> Capability<T> capability(Class<T> type) throws ReflectiveOperationException {
        var constructor = Capability.class.getDeclaredConstructor(String.class, Capability.IStorage.class, Callable.class);
        constructor.setAccessible(true);
        return (Capability<T>) constructor.newInstance(type.getName(), null, null);
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("appflux_test", path);
    }

    private static BufferedResourceHatch hatch(HatchMode mode) {
        var capacities = new Reference2LongArrayMap<AEKeyType>();
        capacities.put(FluxKeyType.TYPE, Long.MAX_VALUE);
        capacities.put(MATERIALS, 100);
        return new BufferedResourceHatch(mode, 2, capacities, () -> {
        });
    }

    private static EnergyInput energy(ResourceHatch hatch) {
        return Objects.requireNonNull(AppliedFluxIntegration.energyInput(hatch));
    }

    @Test
    void discoveryKeepsStableBindingsUsesOnlyInputAndPreservesNativeEnergyAndSideRestrictions() {
        var resource = hatch(HatchMode.MIXED);
        var input = Objects.requireNonNull(resource.input());
        var output = Objects.requireNonNull(resource.output());
        input.insert(FluxKey.of(EnergyType.FE), 31, Actionable.MODULATE);
        output.insert(FluxKey.of(EnergyType.FE), 79, Actionable.MODULATE);
        var tile = new ExternalTile(resource, null);
        var view = Objects.requireNonNull(HatchCapabilities.findEnergyInput(tile, null));
        var bound = new StructureHatchBinding(tile, resource, view, null);
        assertTrue(bound.isCurrent(new StructureHatchBinding(tile, resource,
            HatchCapabilities.findEnergyInput(tile, null), null)));
        assertSame(input.context(), view.context());
        assertSame(resource.inputStorageIdentity(), view.storageIdentity());
        assertEquals(31, view.extractEnergy(100, Actionable.MODULATE));
        assertEquals(79, output.amount(AppliedFluxIntegration.FE));
        assertNull(HatchCapabilities.findEnergyInput(tile, EnumFacing.SOUTH));
        assertNull(AppliedFluxIntegration.energyInput(hatch(HatchMode.OUTPUT)));
        var nativeEnergy = new EnergyBuffer(50, () -> {
        });
        assertSame(nativeEnergy, HatchCapabilities.findEnergyInput(new ExternalTile(resource, nativeEnergy), null));
        tile.invalidate();
        assertNull(HatchCapabilities.findEnergyInput(tile, null));
    }

    @Test
    void resourceAndEnergyReservationsShareHoldsAndRollbackWithoutDuplicatingTheBalance() {
        var resource = hatch(HatchMode.INPUT);
        var storage = Objects.requireNonNull(resource.input());
        storage.insert(AppliedFluxIntegration.FE, 20, Actionable.MODULATE);
        var view = energy(resource);
        var materialHold = Objects.requireNonNull(storage.reserveExtract(storage.snapshot(), FluxKey.of(EnergyType.FE), 12).reservation());
        assertEquals(8, view.energySnapshot().availableEnergy());
        assertEquals(ReservationResult.Status.INSUFFICIENT, view.reserveExtractEnergy(view.energySnapshot(), 9).status());
        var powerHold = Objects.requireNonNull(view.reserveExtractEnergy(view.energySnapshot(), 8).reservation());
        assertEquals(0, storage.availableAmount(AppliedFluxIntegration.FE));
        assertEquals(0, view.extractEnergy(20, Actionable.MODULATE));
        ResourceTransactions.rollback(List.of(materialHold, powerHold));
        assertEquals(20, view.storedEnergy());
        var old = view.energySnapshot();
        storage.extract(AppliedFluxIntegration.FE, 1, Actionable.MODULATE);
        assertEquals(ReservationResult.Status.STALE_SNAPSHOT, view.reserveExtractEnergy(old, 1).status());
        var committed = Objects.requireNonNull(view.reserveExtractEnergy(view.energySnapshot(), 7).reservation());
        assertTrue(ResourceTransactions.commit(List.of(committed)));
        assertEquals(12, storage.amount(AppliedFluxIntegration.FE));
    }

    @Test
    void duplicateViewsAndMaterialFeCannotCoverMissingRecipeEnergyOrChargePartialInputs() {
        var resource = hatch(HatchMode.MIXED);
        var storage = Objects.requireNonNull(resource.input());
        storage.insert(MATERIAL, 3, Actionable.MODULATE);
        storage.insert(AppliedFluxIntegration.FE, 15, Actionable.MODULATE);
        Objects.requireNonNull(resource.output()).insert(AppliedFluxIntegration.FE, 400, Actionable.MODULATE);
        var nativeEnergy = new EnergyBuffer(100, () -> {
        });
        nativeEnergy.receiveEnergy(2, Actionable.MODULATE);
        var view = energy(resource);
        var owner = new MachineInstance();
        owner.components().put(MachineHatches.TYPE, new MachineHatches(List.of(resource, resource),
            List.of(view, new FluxEnergyInput(resource, storage), nativeEnergy, nativeEnergy), List.of()));
        var recipe = new MachineRecipe(id("shared"), 1, List.of(
            RecipeRequirements.RESOURCES.requirement(id("materials"), new ResourceRequirement(
                List.of(new GenericStack(MATERIAL, 3), new GenericStack(AppliedFluxIntegration.FE, 8)), List.of())),
            RecipeRequirements.ENERGY.requirement(id("power"), new EnergyRequirement(10, 0, 0, 0, false))));
        var process = new RecipeProcess(owner, recipe, 1);
        assertInstanceOf(ProcessResult.Blocked.class, RecipeStageExecutor.execute(process, RecipeStage.START));
        assertEquals(3, storage.amount(MATERIAL));
        assertEquals(15, view.storedEnergy());
        assertEquals(2, nativeEnergy.storedEnergy());
        storage.insert(AppliedFluxIntegration.FE, 1, Actionable.MODULATE);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.execute(process, RecipeStage.START));
        assertEquals(0, storage.amount(MATERIAL));
        assertEquals(0, view.storedEnergy());
        assertEquals(0, nativeEnergy.storedEnergy());
        assertEquals(400, Objects.requireNonNull(resource.output()).amount(AppliedFluxIntegration.FE));
    }

    @Test
    void formedMachineScansAndCompletesEnergyRecipeWithoutAnIndependentEnergyHatch() {
        var source = new RecipeRegistry();
        var type = MachineType.builder(id("machine"), RecipeText.Cancelled, id("shape"))
                              .recipePool(id("pool")).processing(source, new ScanLimits(4, 4)).build();
        var recipe = new MachineRecipe(id("powered"), 3, List.of(
            RecipeRequirements.ENERGY.requirement(id("power"), new EnergyRequirement(5, 2, 0, 0, false))));
        source.register(new DefaultRecipePool(id("pool"), "pool", List.of(recipe)));
        source.registerProcessCodecs(new RecipeProcessCodecs(List.of(RecipeProcessNbt.builder(recipe, "1").build())));
        source.freeze(List.of(type));
        var resource = hatch(HatchMode.INPUT);
        Objects.requireNonNull(resource.input()).insert(AppliedFluxIntegration.FE, 11, Actionable.MODULATE);
        var view = energy(resource);
        var assembly = MachineAssembly.defaults(type);
        var machine = assembly.create(new Host(), new MachineLifecycleRegistry());
        Objects.requireNonNull(machine.lifecycle()).form(new MachineHatches(List.of(resource), List.of(view), List.of()));
        Objects.requireNonNull(machine.components().get(type.recipeScanner())).scan(new ScanLimits(4, 4));
        var slots = Objects.requireNonNull(machine.components().get(MachineWorkSlots.TYPE));
        assertEquals(1, slots.activeProcesses().size());
        var process = slots.activeProcesses().getFirst();
        for (int tick = 0; tick < 3; tick++) slots.tickProcesses();
        assertEquals(RecipeProcess.Lifecycle.COMPLETED, process.state().lifecycle());
        assertEquals(0, view.storedEnergy());
    }

    @Test
    void realFluxKeyAndBothResourceSidesSurviveNbtReloadWithLongQuantities() {
        var resource = hatch(HatchMode.MIXED);
        var input = Objects.requireNonNull(resource.input());
        long amount = (long) Integer.MAX_VALUE + 5_123;
        input.insert(FluxKey.of(EnergyType.FE), amount, Actionable.MODULATE);
        input.insert(MATERIAL, 17, Actionable.MODULATE);
        Objects.requireNonNull(resource.output()).insert(AppliedFluxIntegration.FE, 29, Actionable.MODULATE);
        var view = energy(resource);
        assertEquals(amount, view.extractEnergy(Long.MAX_VALUE, Actionable.SIMULATE));
        assertEquals(amount, view.storedEnergy());
        var tag = new NBTTagCompound();
        resource.save(tag);
        var restored = hatch(HatchMode.MIXED);
        restored.load(tag);
        resource.invalidate();
        assertFalse(view.isValid());
        assertEquals(0, view.extractEnergy(1, Actionable.MODULATE));
        assertEquals(ReservationResult.Status.INVALID_STORAGE, view.reserveExtractEnergy(view.energySnapshot(), 1).status());
        var next = energy(restored);
        assertEquals(amount, next.storedEnergy());
        assertEquals(amount, next.extractEnergy(Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(17, Objects.requireNonNull(restored.input()).amount(MATERIAL));
        assertEquals(29, Objects.requireNonNull(restored.output()).amount(AppliedFluxIntegration.FE));
    }

    @Test
    void replacingExternalInputRetiresTheOldViewAndKeepsNewBindingsStable() {
        var first = hatch(HatchMode.INPUT);
        var second = hatch(HatchMode.INPUT);
        var hatch = new MutableHatch(Objects.requireNonNull(first.input()));
        var before = energy(hatch);
        hatch.storage = Objects.requireNonNull(second.input());
        var after = energy(hatch);
        assertNotSame(before, after);
        assertFalse(before.isValid());
        assertSame(after, energy(hatch));
    }

    private static final class MutableHatch implements ResourceHatch {
        private ResourceStorage storage;

        private MutableHatch(ResourceStorage storage) {
            this.storage = storage;
        }

        @Override
        public ResourceStorage input() {
            return storage;
        }

        @Override
        public @Nullable ResourceStorage output() {
            return null;
        }

        @Override
        public boolean isValid() {
            return true;
        }
    }

    private static final class ExternalTile extends TileEntity {
        private final ResourceHatch resource;
        private final @Nullable EnergyInput nativeEnergy;

        private ExternalTile(ResourceHatch resource, @Nullable EnergyInput nativeEnergy) {
            this.resource = resource;
            this.nativeEnergy = nativeEnergy;
        }

        @Override
        public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
            if (capability == HatchCapabilities.ENERGY_INPUT) return HatchCapabilities.ENERGY_INPUT.cast(nativeEnergy);
            if (capability == HatchCapabilities.RESOURCE && side != EnumFacing.SOUTH)
                return HatchCapabilities.RESOURCE.cast(resource);
            return null;
        }
    }

    private static final class Host implements MachineLifecycleHost {
        @Override
        public MachineIdentity identity() {
            return new MachineIdentity(id("machine"), 0, BlockPos.ORIGIN);
        }

        @Override
        public World world() {
            throw new AssertionError("Logical assembly does not access World");
        }

        @Override
        public void requireServerThread() {
        }
    }
}
