package com.circulation.prototype_eng.network;

import ae2.api.config.Actionable;
import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.attribute.StandardMachineAttributes;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.component.MachineSystem;
import com.circulation.prototype_eng.api.machine.identity.MachineIdentityRegistry;
import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.api.machine.persistence.MachineAssembly;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlotsNbt;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotDefinition;
import com.circulation.prototype_eng.api.network.MachineNetworkDevice;
import com.circulation.prototype_eng.api.network.NetworkDeviceRole;
import com.circulation.prototype_eng.api.network.NetworkDeviceSnapshot;
import com.circulation.prototype_eng.api.network.NetworkRuntime;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceModifier;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.EnergyRequirement;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeCatalog;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanner;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanning;
import com.circulation.prototype_eng.api.recipe.scanning.ScanLimits;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.structure.MachineStructureHost;
import com.circulation.prototype_eng.api.structure.StructureBounds;
import com.circulation.prototype_eng.api.structure.StructureConfiguration;
import com.circulation.prototype_eng.api.structure.StructureHatchBinding;
import com.circulation.prototype_eng.api.structure.StructurePattern;
import com.circulation.prototype_eng.api.structure.StructureQuery;
import com.circulation.prototype_eng.api.team.OwnerTeamResolution;
import com.circulation.prototype_eng.api.team.OwnerTeamResolutionStatus;
import com.circulation.prototype_eng.api.team.OwnerTeamType;
import com.circulation.prototype_eng.energy.EnergyBuffer;
import com.circulation.prototype_eng.localization.GuiText;
import com.circulation.prototype_eng.structure.TemplateStructure;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectSets;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMaps;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineNetworkDeviceTest {
    private static final UUID OWNER = new UUID(0, 1);
    private static final UUID OTHER_PLACER = new UUID(0, 2);
    private static final ScanLimits SCAN = new ScanLimits(10, 10);

    private static ResourceLocation id(String path) {
        return new ResourceLocation("network_device_test", path);
    }

    @Test
    void structureAndSupplyProofsKeepTheirOwnThreadsAndRevokeOldPermits() throws Exception {
        for (boolean bindingAsync : List.of(false, true)) {
            for (boolean supplyAsync : List.of(false, true)) {
                try (var fixture = new Fixture()) {
                    var host = new StructureHost(bindingAsync);
                    var supplyThread = new AtomicReference<Thread>();
                    BooleanSupplier supply = () -> {
                        supplyThread.set(Thread.currentThread());
                        return true;
                    };
                    var device = MachineNetworkDevice.capturedComponent(id("custom_device"), fixture.ownershipType,
                        (_, identity) -> new NetworkRuntime.Capture(new NetworkDeviceSnapshot(identity.identity(),
                            NetworkDeviceRole.NETWORK_CENTER, 1, true, identity.loadOrder(), Reference2DoubleMaps.emptyMap(),
                            NetworkResourceModifier.EMPTY, 0, 0), supplyAsync ? (NetworkRuntime.ConcurrentProof) supply::getAsBoolean : supply),
                        _ -> fixture.network);
                    var type = MachineType.builder(id("machine"), GuiText.ResourceStorage, id("structure"))
                        .component(fixture.ownershipType).component(device).build();
                    var assembly = MachineAssembly.builder(type, "v1").component(fixture.ownershipType, MachineOwnership.CODEC)
                        .recreated(device).build();
                    var machine = fixture.attach(assembly.create(host, new MachineLifecycleRegistry()), 50);
                    assertTrue(fixture.network.refresh());
                    var attachment = Objects.requireNonNull(machine.owner.components().get(device));
                    var permit = Objects.requireNonNull(attachment.workPermit());
                    supplyThread.set(null);
                    host.proofThread = null;
                    var calls = new RecipeOwnerCalls();
                    var task = new FutureTask<>(() -> calls.runLane(() -> assertTrue(permit.authorized())), null);
                    var worker = Thread.startVirtualThread(task);
                    if (!bindingAsync || !supplyAsync) {
                        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                        while (!task.isDone() && System.nanoTime() < deadline) calls.service(TimeUnit.MILLISECONDS.toNanos(1));
                    }
                    task.get(5, TimeUnit.SECONDS);
                    assertSame(bindingAsync ? worker : Thread.currentThread(), host.proofThread);
                    assertSame(supplyAsync ? worker : Thread.currentThread(), supplyThread.get());
                    host.configuration = new StructureConfiguration(host.configuration.definition(), BlockOrientation.NORTH_UP);
                    assertFalse(permit.authorized());
                    assertNull(attachment.workPermit());
                }
            }
        }
    }

    private static final class StructureHost implements MachineStructureHost {
        private final Thread owner = Thread.currentThread();
        private final boolean concurrent;
        private volatile Thread proofThread;
        private volatile StructureConfiguration configuration = new StructureConfiguration(
            new TemplateStructure(id("structure"), BlockOrientation.NORTH_UP, BlockPos.ORIGIN, false,
                new StructurePattern(new BlockPos2ObjectMap<>()), List.of(), List.of()), BlockOrientation.NORTH_UP);

        StructureHost(boolean concurrent) {
            this.concurrent = concurrent;
        }

        @Override public MachineIdentity identity() { return new MachineIdentity(id("machine"), 0, BlockPos.ORIGIN); }
        @Override public Object worldIdentity() { return this; }
        @Override public World world() { throw new AssertionError("Unexpected world read"); }
        @Override public UUID placementPlayer() { return OWNER; }
        @Override public void requireServerThread() { assertSame(owner, Thread.currentThread()); }
        @Override public boolean isAreaLoaded(StructureBounds bounds) { throw new AssertionError("Unexpected area query"); }
        @Override public <T> T read(StructureQuery<T> query, BlockPos position) { throw new AssertionError("Unexpected block read"); }
        @Override public StructureHatchBinding hatchesAt(BlockPos position) { throw new AssertionError("Unexpected hatch query"); }

        @Override public StructureConfiguration structureConfiguration() {
            requireServerThread();
            proofThread = Thread.currentThread();
            return configuration;
        }

        @Override public NetworkRuntime.@Nullable ConcurrentProof networkStructureProof(StructureConfiguration captured) {
            requireServerThread();
            if (!concurrent) return null;
            return () -> {
                proofThread = Thread.currentThread();
                return configuration == captured;
            };
        }
    }

    @Test
    void pendingAndRejectedNetworksPauseAdmissionAndExistingWorkWhileOrdinaryComponentsKeepRunning() {
        try (var fixture = new Fixture()) {
            var machine = fixture.create();
            machine.owner.onSchedule();
            assertTrue(machine.work().activeProcesses().isEmpty());
            assertEquals(RecipeScanner.Status.PAUSED, fixture.scanner(machine).scan(SCAN).status());
            assertFalse(machine.work().start(new RecipeProcess(machine.owner, fixture.firstRecipe, 17)));
            assertEquals(1, fixture.ordinaryTicks(machine));
            assertEquals(50, machine.input.storedEnergy());

            assertTrue(fixture.network.refresh());
            machine.owner.onSchedule();
            var first = machine.process("first");
            var committed = first.state();
            assertEquals(1, committed.successfulTicks());
            assertEquals(45, machine.input.storedEnergy());
            assertNull(machine.work().requireSlot("second").process());

            fixture.rejected = true;
            assertTrue(fixture.network.refresh());
            machine.owner.onSchedule();
            machine.work().tickProcesses();
            first.tick();
            assertEquals(RecipeScanner.Status.PAUSED, fixture.scanner(machine).scan(SCAN).status());
            assertEquals(committed, first.state());
            assertNull(machine.work().requireSlot("second").process());
            assertEquals(45, machine.input.storedEnergy());
            assertEquals(3, fixture.ordinaryTicks(machine));

            fixture.rejected = false;
            assertTrue(fixture.network.refresh());
            machine.owner.onSchedule();
            assertSame(first, machine.process("first"));
            assertEquals(2, first.state().successfulTicks());
            assertEquals(1, machine.process("second").state().successfulTicks());
            assertEquals(38, machine.input.storedEnergy(), "Recovery ticks the old process without replaying its START");
            assertEquals(4, fixture.ordinaryTicks(machine));
        }
    }

    @Test
    void explicitOfflinePolicyAllowsRealRecipeWorkWithoutNetworkPermission() {
        try (var fixture = new Fixture(0)) {
            var machine = fixture.create();
            machine.owner.onSchedule();
            assertEquals(1, machine.process("first").state().successfulTicks());
            assertEquals(45, machine.input.storedEnergy());
            fixture.rejected = true;
            assertTrue(fixture.network.refresh());
            machine.owner.onSchedule();
            assertEquals(2, machine.process("first").state().successfulTicks());
            assertEquals(38, machine.input.storedEnergy());
        }
    }

    @Test
    void aCopiedSavePausesBothInstancesAndTheRestoredSurvivorNeedsAFreshCaptureBeforeResuming() {
        try (var fixture = new Fixture()) {
            var original = fixture.create();
            assertTrue(fixture.network.refresh());
            original.owner.onSchedule();
            var originalPermit = Objects.requireNonNull(fixture.networkDevice(original).workPermit());
            var originalWork = Objects.requireNonNull(originalPermit.reserve(id("saved_work"), 0, Reference2DoubleMaps.emptyMap()));
            var first = original.process("first");
            var committed = first.state();
            var saved = fixture.assembly.encode(original.owner);
            var restored = fixture.restore(saved, new MachineLifecycleRegistry());
            var resumed = restored.process("first");
            assertNotSame(fixture.scanner(original), fixture.scanner(restored));
            assertNotSame(first, resumed);
            assertEquals(fixture.ownership(original).identity(), fixture.ownership(restored).identity());
            assertEquals(OWNER, fixture.ownership(restored).identity().ownerId());

            assertTrue(fixture.network.refresh());
            assertFalse(originalWork.commit());
            originalWork.rollback();
            original.owner.onSchedule();
            restored.owner.onSchedule();
            restored.work().tickProcesses();
            first.tick();
            resumed.tick();
            assertEquals(RecipeScanner.Status.PAUSED, fixture.scanner(restored).scan(SCAN).status());
            assertEquals(committed, first.state());
            assertEquals(committed, resumed.state());
            assertNull(original.work().requireSlot("second").process());
            assertNull(restored.work().requireSlot("second").process());
            assertEquals(45, original.input.storedEnergy());
            assertEquals(45, restored.input.storedEnergy());
            assertEquals(2, fixture.ordinaryTicks(original));
            assertEquals(1, fixture.ordinaryTicks(restored));

            fixture.unload(original);
            restored.owner.onSchedule();
            assertEquals(committed, resumed.state(), "Restored uniqueness cannot revive the pre-conflict publication");
            assertEquals(45, restored.input.storedEnergy());
            assertTrue(fixture.network.refresh());
            var restoredPermit = Objects.requireNonNull(fixture.networkDevice(restored).workPermit());
            var restoredWork = Objects.requireNonNull(restoredPermit.reserve(id("saved_work"), 1, Reference2DoubleMaps.emptyMap()));
            assertTrue(restoredWork.commit());
            restored.owner.onSchedule();
            assertEquals(2, resumed.state().successfulTicks());
            assertEquals(1, restored.process("second").state().successfulTicks());
            assertEquals(38, restored.input.storedEnergy(), "Restored progress resumes without another START charge");
            assertEquals(committed, first.state());

            fixture.unload(restored);
            assertTrue(fixture.identities.uniqueRegistrations().isEmpty());
            assertTrue(fixture.network.refresh());
        }
    }

    private record AssembledMachine(MachineInstance owner, EnergyBuffer input) {
        private MachineWorkSlots work() {
            return Objects.requireNonNull(owner.components().get(MachineWorkSlots.TYPE));
        }

        private RecipeProcess process(String name) {
            return Objects.requireNonNull(work().requireSlot(name).process());
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final Thread ownerThread = Thread.currentThread();
        private final Object world = new Object();
        private final List<AssembledMachine> machines = new ObjectArrayList<>();
        private final MachineIdentityRegistry identities = new MachineIdentityRegistry(this::requireOwner);
        private final NetworkRuntime network = new NetworkRuntime(identities, owner -> this.rejected
            ? OwnerTeamResolution.rejected(owner, OwnerTeamResolutionStatus.NO_TEAM, "test owner has no team")
            : OwnerTeamResolution.resolved(owner, "team", OwnerTeamType.SERVER, ObjectSets.singleton(owner), null),
            this::requireOwner);
        private final ComponentType<MachineInstance, MachineOwnership> ownershipType = new ComponentType<>(id("ownership"),
            owner -> new MachineOwnership(owner, _ -> identities), List.of());
        private final MachineRecipe firstRecipe = recipe("first_recipe");
        private final MachineRecipe secondRecipe = recipe("second_recipe");
        private final RecipeCatalog catalog = new RecipeCatalog(List.of(new DefaultRecipePool(id("recipes"), "network_device_test.recipes",
            List.of(firstRecipe, secondRecipe))));
        private final ComponentType<MachineInstance, RecipeScanner> scannerType = RecipeScanning.component(id("scanner"),
            host -> new RecipeScanner(host, catalog, () -> 17), SCAN, _ -> true);
        private final ComponentType<MachineInstance, int[]> ordinaryType = new ComponentType<>(id("ordinary"), _ -> new int[1],
            List.of(new MachineSystem<>() {
                @Override
                public ResourceLocation id() {
                    return MachineNetworkDeviceTest.id("ordinary_tick");
                }

                @Override
                public void onTick(MachineInstance owner, int[] ticks) {
                    ticks[0]++;
                }
            }));
        private final MachineAssembly assembly;
        private final ComponentType<MachineInstance, MachineNetworkDevice> networkType;
        private boolean rejected;

        private Fixture() {
            this(-1);
        }

        private Fixture(int requiresNetwork) {
            network.beginTick(0);
            networkType = MachineNetworkDevice.component(id("network"),
                ownershipType, (owner, identity) -> new NetworkDeviceSnapshot(identity.identity(), NetworkDeviceRole.NETWORK_CENTER,
                    1, Objects.requireNonNull(owner.lifecycle()).formed(), identity.loadOrder(), Reference2DoubleMaps.emptyMap(),
                    NetworkResourceModifier.EMPTY, 0, 0), _ -> network);
            var builder = MachineType.builder(id("machine"), GuiText.ResourceStorage, id("structure"))
                                     .component(ownershipType).component(networkType).component(MachineWorkSlots.TYPE)
                                     .component(scannerType).component(ordinaryType).recipePool(id("recipes"))
                                     .workSlot(new WorkSlotDefinition("first")).workSlot(new WorkSlotDefinition("second"))
                                     .attribute(StandardMachineAttributes.MAX_CONCURRENT_PROCESSES, 2);
            if (requiresNetwork != -1) builder.requiresNetwork(requiresNetwork == 1);
            var type = builder.build();
            var codec = new MachineWorkSlotsNbt("slots-v1", List.of(
                RecipeProcessNbt.builder(firstRecipe, "recipe-v1").build(),
                RecipeProcessNbt.builder(secondRecipe, "recipe-v1").build()));
            assembly = MachineAssembly.builder(type, "machine-v1").component(ownershipType, MachineOwnership.CODEC)
                                      .recreated(networkType, scannerType, ordinaryType).workSlots(codec).build();
        }

        private static MachineRecipe recipe(String name) {
            var energy = RecipeRequirements.ENERGY.requirement(id(name + "_energy"), new EnergyRequirement(3, 2, 0, 0, false));
            return new MachineRecipe(id(name), 100, List.of(energy));
        }

        private AssembledMachine create() {
            return attach(assembly.create(new Host(world, BlockPos.ORIGIN, OWNER), new MachineLifecycleRegistry()), 50);
        }

        private AssembledMachine restore(NBTTagCompound saved, MachineLifecycleRegistry listeners) {
            return attach(assembly.restore(new Host(world, new BlockPos(1, 0, 0), OTHER_PLACER), saved, listeners), 45);
        }

        private AssembledMachine attach(MachineInstance owner, long stored) {
            var input = new EnergyBuffer(100, () -> {
            });
            input.receiveEnergy(stored, Actionable.MODULATE);
            Objects.requireNonNull(owner.lifecycle()).form(new MachineHatches(List.of(), List.of(input), List.of()));
            var machine = new AssembledMachine(owner, input);
            machines.add(machine);
            return machine;
        }

        private RecipeScanner scanner(AssembledMachine machine) {
            return Objects.requireNonNull(machine.owner.components().get(scannerType));
        }

        private MachineOwnership ownership(AssembledMachine machine) {
            return Objects.requireNonNull(machine.owner.components().get(ownershipType));
        }

        private MachineNetworkDevice networkDevice(AssembledMachine machine) {
            return Objects.requireNonNull(machine.owner.components().get(networkType));
        }

        private int ordinaryTicks(AssembledMachine machine) {
            return Objects.requireNonNull(machine.owner.components().get(ordinaryType))[0];
        }

        private void unload(AssembledMachine machine) {
            Objects.requireNonNull(machine.owner.lifecycle()).unload(MachineLifecycleEvent.UnloadReason.CHUNK_UNLOAD);
        }

        private void requireOwner() {
            if (Thread.currentThread() != ownerThread) {
                throw new IllegalStateException("Not the test server owner");
            }
        }

        @Override
        public void close() {
            machines.forEach(this::unload);
            network.close();
            identities.close();
        }
    }

    private record Host(Object worldIdentity, BlockPos position,
                        @Nullable UUID placementPlayer) implements MachineLifecycleHost {
        @Override
        public MachineIdentity identity() {
            return new MachineIdentity(id("machine"), 0, position);
        }

        @Override
        public World world() {
            throw new AssertionError("Network tests do not load a Minecraft world");
        }

        @Override
        public void requireServerThread() {
        }
    }
}
