package com.circulation.prototype_eng.integration.astralsorcery;

import ae2.api.config.Actionable;
import ae2.block.AEBaseBlockItem;
import com.circulation.prototype_eng.api.machine.MultithreadController;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.AstralRequirements;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import hellfirepvp.astralsorcery.common.data.world.WorldCacheManager;
import hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler;
import hellfirepvp.astralsorcery.common.starlight.network.StarlightUpdateHandler;
import hellfirepvp.astralsorcery.common.starlight.transmission.ITransmissionReceiver;
import hellfirepvp.astralsorcery.common.starlight.transmission.ITransmissionSource;
import hellfirepvp.astralsorcery.common.starlight.transmission.TransmissionNetworkHelper;
import hellfirepvp.astralsorcery.common.util.nbt.NBTHelper;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.registries.IForgeRegistry;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarlightHatchTest {
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static StructureComponents.Binding<?> binding(MultithreadController machine, StarlightPort port, int x) {
        var scope = new StructureComponentProvider.Context(machine, new BlockPos(x, 0, 0), 1);
        return new StructureComponents.Binding<>(scope, port.createStructureComponents(scope).iterator().next());
    }

    @Test
    void focusSharesTheWorldClockAndExpiresWithTheBinding(@TempDir Path save) throws Exception {
        var owner = Thread.currentThread();
        var world = new NetworkWorld(save);
        var machine = new MultithreadController();
        var id = new ResourceLocation("astral_test", "focus");
        record Host(NetworkWorld world, MachineIdentity identity, Thread owner) implements MachineLifecycleHost {
            @Override
            public void requireServerThread() {
                assertSame(owner, Thread.currentThread());
            }

            @Override
            public long sampledWorldTick() {
                requireServerThread();
                return world.sampledTick;
            }
        }
        var lifecycle = new MachineLifecycle(machine, new Host(world, new MachineIdentity(id, 0, BlockPos.ORIGIN), owner),
            new MachineLifecycleRegistry());
        lifecycle.load(MachineLifecycleEvent.LoadBoundary.FRESH);
        var tile = new StarlightHatchTile.Input();
        tile.setWorld(world);
        var port = tile.starlightPort();
        var key = "astralsorcery.constellation.aevitas";
        var focus = StarlightRequirements.focus("aevitas");
        var other = StarlightRequirements.focus("evorsio");
        var process = new RecipeProcess(machine, new MachineRecipe(id, 1, List.of()), 1);
        machine.components().put(StructureComponents.TYPE, new StructureComponents(List.of(binding(machine, port, 1))));
        port.observeBeam(key);
        world.setTotalWorldTime(20);
        port.observeBeam("astralsorcery.constellation.evorsio");
        int previousReads = world.clockReads;
        var execution = Objects.requireNonNull(lifecycle.beginScheduled());
        var calls = new RecipeOwnerCalls();
        var scan = execution.delegateWorker(() -> {
            assertSame(ProcessResult.SUCCESS, focus.check(process, 1));
            assertSame(ProcessResult.SUCCESS, other.check(process, 1));
        });
        var task = CompletableFuture.runAsync(() -> calls.runLane(scan));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!task.isDone() && System.nanoTime() < deadline) calls.service(TimeUnit.MILLISECONDS.toNanos(1));
        task.get(1, TimeUnit.SECONDS);
        execution.finishWorker(scan);
        assertEquals(previousReads + 1, world.clockReads);
        assertTrue(execution.tryFinish());
        world.setTotalWorldTime(21);
        world.sampledTick = world.getTotalWorldTime();
        previousReads = world.clockReads;
        var next = Objects.requireNonNull(lifecycle.beginScheduled());
        var check = next.delegateWorker(() -> {
            assertInstanceOf(ProcessResult.Blocked.class, focus.check(process, 1));
            assertSame(ProcessResult.SUCCESS, other.check(process, 1));
        });
        CompletableFuture.runAsync(() -> calls.runLane(check)).get(5, TimeUnit.SECONDS);
        next.finishWorker(check);
        assertTrue(next.tryFinish());
        assertEquals(previousReads, world.clockReads);
        port.unload();
        port.load();
        port.observeBeam(key);
        assertInstanceOf(ProcessResult.Blocked.class, focus.check(process, 1));
        machine.components().put(StructureComponents.TYPE, new StructureComponents(List.of(binding(machine, port, 1))));
        assertSame(ProcessResult.SUCCESS, focus.check(process, 1));
    }

    @Test
    @SuppressWarnings("unchecked")
    void registersAeItemsForBothStarlightBlocks() {
        var registered = new ObjectArrayList<Item>();
        var registry = (IForgeRegistry<Item>) Proxy.newProxyInstance(IForgeRegistry.class.getClassLoader(),
            new Class<?>[]{IForgeRegistry.class}, (_, method, arguments) -> {
                if (!method.getName().equals("register")) throw new UnsupportedOperationException(method.getName());
                registered.add((Item) arguments[0]);
                return null;
            });

        AstralIntegration.registerItems(registry);

        var hatches = AstralIntegration.hatches();
        assertEquals(hatches.size(), registered.size());
        for (int i = 0; i < hatches.size(); i++) {
            var block = hatches.get(i);
            var item = assertInstanceOf(AEBaseBlockItem.class, registered.get(i));
            assertSame(block, item.getBlock());
            assertEquals(block.getRegistryName(), item.getRegistryName());
            assertEquals(block.getTranslationKey(), item.getTranslationKey(new ItemStack(item)));
        }
    }

    @Test
    void workerBalanceChangesArePublishedOnceOnTheOwnerAndAgainOnUnload(@TempDir Path save) {
        var owner = Thread.currentThread();
        class ObservedTile extends TileEntity {
            private int saves;

            @Override
            public void markDirty() {
                assertSame(owner, Thread.currentThread());
                saves++;
            }
        }
        var tile = new ObservedTile();
        tile.setWorld(new NetworkWorld(save));
        var port = new StarlightPort(tile, true);
        assertEquals(0, port.transfer(1, false));
        CompletableFuture.runAsync(() -> {
            port.buffer().receiveEnergy(20, Actionable.MODULATE);
            port.buffer().receiveEnergy(10, Actionable.MODULATE);
        }).join();
        assertEquals(0, tile.saves);
        port.flushChanges();
        port.flushChanges();
        assertEquals(1, tile.saves);
        assertEquals(30, port.transfer(40, false));
        port.unload();
        assertEquals(2, tile.saves);
    }

    @Test
    void workerTickUsesMultipleInputPortsAndRollsBackWhenOutputIsFull() {
        var owner = Thread.currentThread();
        class OwnerTile extends TileEntity {
            @Override
            public boolean isInvalid() {
                assertSame(owner, Thread.currentThread());
                return super.isInvalid();
            }
        }
        var left = new StarlightPort(new OwnerTile(), false);
        var right = new StarlightPort(new OwnerTile(), false);
        var sink = new StarlightPort(new OwnerTile(), true);
        left.transfer(10, true);
        right.transfer(30, true);
        sink.transfer(sink.capacity(), true);

        var machine = new MultithreadController();
        machine.components().put(StructureComponents.TYPE, new StructureComponents(List.of(
            binding(machine, left, 1), binding(machine, sink, 2), binding(machine, right, 3))));
        var id = new ResourceLocation("astral_test", "transfer");
        var recipe = new MachineRecipe(id, 2, List.of(AstralRequirements.starlight(id, 0, 20, 7, 0)));
        var process = new RecipeProcess(machine, recipe, 1);
        assertInstanceOf(ProcessResult.Blocked.class, CompletableFuture.supplyAsync(process::tick).join());
        assertEquals(10, left.amount());
        assertEquals(30, right.amount());
        assertEquals(7, sink.transfer(7, false));
        assertSame(ProcessResult.SUCCESS, CompletableFuture.supplyAsync(process::tick).join());
        assertEquals(20, left.amount() + right.amount());
        assertEquals(sink.capacity(), sink.amount());
        assertInstanceOf(ProcessResult.Blocked.class, CompletableFuture.supplyAsync(process::tick).join());
        assertEquals(20, left.amount() + right.amount());
    }

    @Test
    void unloadingRejectsAnOldReservationAndReloadRequiresRediscovery() {
        var tile = new StarlightHatchTile.Input();
        var port = tile.starlightPort();
        port.transfer(30, true);
        var machine = new MultithreadController();
        machine.components().put(StructureComponents.TYPE, new StructureComponents(List.of(binding(machine, port, 1))));
        var id = new ResourceLocation("astral_test", "reload");
        var requirement = AstralRequirements.starlight(id, 0, 20, 0, 0);
        var process = new RecipeProcess(machine, new MachineRecipe(id, 1, List.of(requirement)), 1);
        var system = requirement.type().system();

        var acquired = CompletableFuture.supplyAsync(() -> system.tick(process, requirement)).join();
        assertSame(ProcessResult.SUCCESS, acquired.result());
        assertEquals(10, port.buffer().energySnapshot().availableEnergy());

        tile.onChunkUnload();
        tile.onLoad();
        assertFalse(ResourceTransactions.commit(acquired.reservations()));
        assertEquals(30, port.amount());
        assertInstanceOf(ProcessResult.Blocked.class, CompletableFuture.supplyAsync(process::tick).join());
        assertEquals(30, port.amount());

        machine.components().put(StructureComponents.TYPE, new StructureComponents(List.of(binding(machine, port, 1))));
        assertSame(ProcessResult.SUCCESS, CompletableFuture.supplyAsync(process::tick).join());
        assertEquals(10, port.amount());
    }

    @Test
    void aeTileRetainsLegacyReservoirAndLinksAndReopensStorageOnLoad() {
        var tile = new StarlightHatchTile.Output();
        var linked = new BlockPos(3, 16, -5);
        var position = new NBTTagCompound();
        NBTHelper.writeBlockPosToNBT(linked, position);
        var positions = new NBTTagList();
        positions.appendTag(position);
        var legacy = new NBTTagCompound();
        legacy.setTag("linked", positions);
        legacy.setBoolean("wasLinkedBefore", true);
        legacy.setLong("Starlight", 100);
        tile.loadTag(legacy);
        assertEquals(List.of(linked), tile.getLinkedPositions());
        var port = tile.starlightPort();
        port.transfer(15, true);
        var saved = new NBTTagCompound();
        tile.saveAdditional(saved);
        tile.onChunkUnload();
        assertEquals(0, port.transfer(5, false));
        tile.onLoad();
        assertEquals(115, port.amount());
        var restored = new StarlightHatchTile.Output();
        restored.loadTag(saved);
        assertEquals(115, restored.starlightPort().amount());
        assertEquals(List.of(linked), restored.getLinkedPositions());
    }

    @Test
    void aeHatchesLinkInTheNativeNetworkAndPublishLinkChanges(@TempDir Path save) {
        var world = new NetworkWorld(save);
        var output = new StarlightHatchTile.Output();
        var input = new StarlightHatchTile.Input();
        output.setWorld(world);
        output.setPos(new BlockPos(0, 20, 0));
        input.setWorld(world);
        input.setPos(new BlockPos(4, 20, 0));
        try {
            output.onLoad();
            input.onLoad();
            output.update();
            input.update();
            var network = WorldNetworkHandler.getNetworkHandler(world);
            var source = assertInstanceOf(ITransmissionSource.class, network.getTransmissionNode(output.getPos()));
            var receiver = assertInstanceOf(ITransmissionReceiver.class, network.getTransmissionNode(input.getPos()));
            assertTrue(output.tryLink(null, input.getPos()));
            output.onLinkCreate(null, input.getPos());
            assertTrue(TransmissionNetworkHelper.hasTransmissionLink(output, input.getPos()));

            var client = new StarlightHatchTile.Output();
            var packet = Unpooled.buffer();
            try {
                output.writeToStream(packet);
                client.readFromStream(packet);
                assertEquals(List.of(input.getPos()), client.getLinkedPositions());
                assertFalse(packet.isReadable());

                output.onChunkUnload();
                assertSame(source, network.getTransmissionNode(output.getPos()));
                output.onLoad();
                output.update();
                assertSame(source, network.getTransmissionNode(output.getPos()));
                assertTrue(output.tryUnlink(null, input.getPos()));
                assertFalse(TransmissionNetworkHelper.hasTransmissionLink(output, input.getPos()));
                packet.clear();
                output.writeToStream(packet);
                client.readFromStream(packet);
                assertTrue(client.getLinkedPositions().isEmpty());
            } finally {
                packet.release();
            }

            output.removeFromNetwork();
            assertNull(network.getTransmissionNode(output.getPos()));
            assertSame(receiver, network.getTransmissionNode(input.getPos()));
        } finally {
            StarlightUpdateHandler.getInstance().informWorldLoad(world);
            WorldCacheManager.wipeCache();
        }
    }

    private static final class NetworkWorld extends World {
        private int clockReads;
        private long sampledTick = Long.MIN_VALUE;

        @Override
        public long getTotalWorldTime() {
            clockReads++;
            return super.getTotalWorldTime();
        }

        private NetworkWorld(Path save) {
            super(new SaveHandlerMP() {
                @Override public @NotNull File getWorldDirectory() { return save.toFile(); }
            }, new WorldInfo(new WorldSettings(0, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "starlight"),
                new WorldProviderSurface(), new Profiler(), false);
        }

        @Override protected @NotNull IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return true; }
        @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) { return Blocks.AIR.getDefaultState(); }
        @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity tile) { }
    }
}
