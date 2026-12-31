package com.circulation.prototype_eng.api.network;

import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.machine.ComputerController;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.api.network.resource.ComputerSupplyFixtures;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponent;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentInventory;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentRegistry;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.localization.GuiText;
import com.circulation.prototype_eng.storage.BufferedComputationHatch;
import com.circulation.prototype_eng.storage.SlottedResourceBuffer;
import com.circulation.prototype_eng.testsupport.TestResources;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMaps;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComputerInputInventoryTest {
    private static final ResourceLocation COMPUTER = new ResourceLocation("prototype_eng_test", "async_inventory");

    @Test
    void externalInventoryMustProveBothThePhysicalBindingAndEveryInstalledProvider() throws Exception {
        var owner = Thread.currentThread();
        var registry = new NetworkComputerComponentRegistry();
        var card = ComputerSupplyFixtures.key("owner_card");
        ComputerSupplyFixtures.register(registry, card, _ -> new NetworkComputerComponent.Capture(
            Reference2DoubleMaps.emptyMap(), () -> {
                assertSame(owner, Thread.currentThread());
                return true;
            }));
        registry.freeze();
        var computer = new ComputerController(type());
        var lifecycle = new MachineLifecycle(computer, new Host(owner), new MachineLifecycleRegistry());
        var capacities = Reference2LongMaps.<AEKeyType>singleton(ComputerSupplyFixtures.TYPE, 1L);
        var source = new AtomicReference<>(new SlottedResourceBuffer(1, capacities, () -> {}));
        var reader = MachineComputerComponents.component(ComputerController.COMPONENTS.id(), registry, _ -> {
            assertSame(owner, Thread.currentThread());
            var storage = source.get();
            return new MachineComputerComponents.Sources(List.of(storage),
                (NetworkRuntime.ConcurrentProof) () -> source.get() == storage);
        }).create(computer);
        lifecycle.assemble(() -> computer.components().put(ComputerController.COMPONENTS, reader));
        lifecycle.load(MachineLifecycleEvent.LoadBoundary.FRESH);
        try {
            lifecycle.form(new MachineHatches(List.of(), List.of(), List.of()));
            var initial = computer.installedInventory();
            var proof = assertInstanceOf(NetworkRuntime.ConcurrentProof.class, reader.compositionProof(reader.compositionVersion()));
            assertSame(initial, readOnWorker(computer));
            var original = source.getAndSet(new SlottedResourceBuffer(1, capacities, () -> {}));
            assertFalse(proof.getAsBoolean());
            var replacement = readOnWorker(computer);
            assertNotSame(initial, replacement);
            assertSame(replacement, readOnWorker(computer));
            source.set(original);
            assertFalse(proof.getAsBoolean());
            assertTrue(original.tryReplaceSlot(0, null, new GenericStack(card, 1)));
            var withCard = readOnWorker(computer);
            assertEquals(card, withCard.components().getFirst().item());
            assertFalse(reader.compositionProof(reader.compositionVersion()) instanceof NetworkRuntime.ConcurrentProof);
            assertSame(withCard, readOnWorker(computer));
        } finally {
            lifecycle.unload(MachineLifecycleEvent.UnloadReason.CHUNK_UNLOAD);
        }
    }

    @Test
    void workerUsesPublishedNativeInventoryUntilItsProviderOrBindingsChange() throws Exception {
        var owner = Thread.currentThread();
        var keyType = new TestResources.KeyType("async_inventory_components");
        AEKeyTypes.register(keyType);
        var item = new TestResources.Key(keyType, "component");
        var supply = new AtomicLong(2);
        var proofThread = new AtomicReference<Thread>();
        var registry = new NetworkComputerComponentRegistry();
        ComputerSupplyFixtures.register(registry, item, _ -> {
            assertSame(owner, Thread.currentThread());
            long captured = supply.get();
            return new NetworkComputerComponent.Capture(captured, Reference2DoubleMaps.emptyMap(), Reference2DoubleMaps.emptyMap(), 0,
                (NetworkRuntime.ConcurrentProof) () -> {
                    proofThread.set(Thread.currentThread());
                    return captured == supply.get();
                });
        });
        registry.freeze();
        var hatch = new BufferedComputationHatch(1, () -> {});
        assertTrue(hatch.inventory().tryReplaceSlot(0, null, new GenericStack(item, 1)));
        var computer = new ComputerController(type());
        var lifecycle = new MachineLifecycle(computer, new Host(owner), new MachineLifecycleRegistry());
        var reader = MachineComputerComponents.component(ComputerController.COMPONENTS.id(), registry).create(computer);
        lifecycle.assemble(() -> computer.components().put(ComputerController.COMPONENTS, reader));
        lifecycle.load(MachineLifecycleEvent.LoadBoundary.FRESH);
        try {
            lifecycle.form(new MachineHatches(List.of(hatch), List.of(), List.of()));
            var before = computer.installedInventory();
            proofThread.set(null);
            assertSame(before, readOnWorker(computer));
            assertNotNull(proofThread.get());
            assertNotSame(owner, proofThread.get());

            var newSupply = supply.incrementAndGet();
            var after = readOnWorker(computer);
            assertNotSame(before, after);
            assertEquals(newSupply, after.concurrencyPerTick());

            reader.invalidateSupply();
            var refreshed = readOnWorker(computer);
            assertNotSame(after, refreshed);
            assertEquals(newSupply, refreshed.concurrencyPerTick());

            lifecycle.form(new MachineHatches(List.of(new BufferedComputationHatch(1, () -> {})), List.of(), List.of()));
            assertTrue(readOnWorker(computer).components().isEmpty());
        } finally {
            lifecycle.unload(MachineLifecycleEvent.UnloadReason.CHUNK_UNLOAD);
        }
    }

    @Test
    void customComputerCanPublishItsOwnWorkerInventory() throws Exception {
        var registry = new NetworkComputerComponentRegistry();
        registry.freeze();
        var computer = new ComputerController(type()) {
            private final NetworkComputerComponentInventory published = NetworkComputerComponentInventory.capture(registry, this, List.of());

            @Override
            public NetworkComputerComponentInventory concurrentInstalledInventory() {
                assertTrue(RecipeOwnerCalls.onWorker());
                return published;
            }

            @Override
            public NetworkComputerComponentInventory installedInventory() {
                throw new AssertionError("A valid custom snapshot must not request another inventory read");
            }
        };
        assertSame(computer.published, readOnWorker(computer));
    }

    @Test
    void inventoryOverrideStillRunsOnTheOwner() throws Exception {
        var owner = Thread.currentThread();
        var registry = new NetworkComputerComponentRegistry();
        registry.freeze();
        var computer = new ComputerController(type()) {
            @Override
            public NetworkComputerComponentInventory installedInventory() {
                assertSame(owner, Thread.currentThread());
                return NetworkComputerComponentInventory.capture(registry, this, List.of());
            }
        };
        assertTrue(readOnWorker(computer).components().isEmpty());
    }

    private static MachineType type() {
        return MachineType.builder(COMPUTER, GuiText.ResourceStorage, COMPUTER).build();
    }

    private static NetworkComputerComponentInventory readOnWorker(ComputerController computer) throws Exception {
        var calls = new RecipeOwnerCalls();
        var read = new FutureTask<>(() -> ComputerInputWork.installedInventory(computer));
        var worker = Thread.ofVirtual().start(() -> calls.runLane(read));
        long start = System.nanoTime();
        while (!read.isDone() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) {
            calls.service(TimeUnit.MILLISECONDS.toNanos(1));
        }
        assertTrue(read.isDone(), "The inventory read did not return");
        worker.join();
        return read.get();
    }

    private record Host(Thread owner) implements MachineLifecycleHost {
        @Override
        public MachineIdentity identity() {
            return new MachineIdentity(COMPUTER, 0, BlockPos.ORIGIN);
        }

        @Override
        public World world() {
            throw new AssertionError("No game world required");
        }

        @Override
        public Object worldIdentity() {
            return this;
        }

        @Override
        public UUID placementPlayer() {
            return new UUID(0, 0);
        }

        @Override
        public void requireServerThread() {
            assertSame(owner, Thread.currentThread());
        }
    }
}
