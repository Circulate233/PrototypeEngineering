package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.AECapabilities;
import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import ae2.api.storage.MEStorage;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import io.netty.buffer.Unpooled;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.common.tiles.essentia.TileTube;
import thaumicenergistics.common.me.key.AEEssentiaKey;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EssentiaHatchTest {
    private static @Nullable Field installedModList;

    @BeforeAll
    static void setup() throws ReflectiveOperationException {
        Bootstrap.register();
        var field = Loader.class.getDeclaredField("namedMods");
        field.setAccessible(true);
        if (field.get(Loader.instance()) == null) {
            field.set(Loader.instance(), Map.of());
            installedModList = field;
        }
        if (!AEKeyTypes.getAll().contains(EssentiaKey.TYPE)) AEKeyTypes.register(EssentiaKey.TYPE);
    }

    @AfterAll
    static void undoFixture() throws IllegalAccessException {
        if (installedModList != null) installedModList.set(Loader.instance(), null);
    }

    private static void fillTube(TileTube tube, Aspect aspect) {
        var tag = new NBTTagCompound();
        tag.setString("type", aspect.getTag());
        tag.setInteger("amount", 1);
        tube.readSyncNBT(tag);
    }

    @Test
    void internalKeyAndThaumicEnergisticsUseTheSamePayload() {
        var nativeKey = Objects.requireNonNull(AEEssentiaKey.of(Aspect.AIR));
        var localKey = new EssentiaKey(Aspect.AIR);
        assertEquals(nativeKey.getType().getId(), localKey.getType().getId());
        assertEquals(nativeKey.getId(), localKey.getId());
        assertEquals(nativeKey.toTag(), localKey.toTag());
        assertEquals(nativeKey, nativeKey.getType().loadKeyFromTag(localKey.toTag()));
        assertEquals(localKey, localKey.getType().loadKeyFromTag(nativeKey.toTag()));
        var packet = new PacketBuffer(Unpooled.buffer());
        try {
            nativeKey.writeToPacket(packet);
            localKey.writeToPacket(packet);
            packet.writeBoolean(true);
            assertEquals(localKey, localKey.getType().readFromPacket(packet));
            assertEquals(nativeKey, nativeKey.getType().readFromPacket(packet));
            assertTrue(packet.readBoolean());
        } finally {
            packet.release();
        }
    }

    @Test
    void bothDirectionsUseOnlyTheirFacingAndInputPullsDifferentAspectsFromARealTube() {
        var direct = new EssentiaHatchBlock(true);
        var reverse = new EssentiaHatchBlock(false);
        for (var face : EnumFacing.VALUES) {
            var input = direct.createHatch(null, direct.getStateFromMeta(face.getIndex()));
            var output = reverse.createHatch(null, reverse.getStateFromMeta(face.getIndex()));
            for (var side : EnumFacing.VALUES) {
                assertEquals(side == face, input.canInputFrom(side));
                assertFalse(input.canOutputTo(side));
                assertFalse(output.canInputFrom(side));
                assertEquals(side == face, output.canOutputTo(side));
            }
            assertFalse(input.isConnectable(null));
        }

        var input = direct.createHatch(null, direct.getDefaultState());
        var from = BlockPos.ORIGIN.offset(input.getForward());
        var tube = new TileTube() {
            @Override
            public void syncTile(boolean rerender) {
            }

            @Override
            public void markDirty() {
            }
        };
        var world = new TubeWorld(Map.of(BlockPos.ORIGIN, input, from, tube));
        input.setWorld(world);
        tube.setWorld(world);
        tube.setPos(from);
        fillTube(tube, Aspect.AIR);
        input.update();
        fillTube(tube, Aspect.FIRE);
        input.update();
        var storage = Objects.requireNonNull(input.input());
        assertEquals(1, storage.amount(ThaumcraftIntegration.key(Aspect.AIR)));
        assertEquals(1, storage.amount(ThaumcraftIntegration.key(Aspect.FIRE)));
        assertTrue(input.setLabel(Aspect.AIR));
        fillTube(tube, Aspect.FIRE);
        input.update();
        assertEquals(1, tube.getEssentiaAmount(input.getForward().getOpposite()));
        assertEquals(1, storage.amount(ThaumcraftIntegration.key(Aspect.FIRE)));
        assertSame(Aspect.AIR, input.getSuctionType(input.getForward()));
    }

    @Test
    void recipeReservationsShareCapacityAndALabelFiltersBothOutputPathsAfterReload() {
        var block = new EssentiaHatchBlock(false);
        var tile = block.createHatch(null, block.getStateFromMeta(EnumFacing.WEST.getIndex()));
        var storage = Objects.requireNonNull(tile.output());
        var air = ThaumcraftIntegration.key(Aspect.AIR);
        var fire = ThaumcraftIntegration.key(Aspect.FIRE);
        int airAmount = tile.capacity() / 3;
        int fireAmount = tile.capacity() - airAmount;
        assertEquals(airAmount, storage.insert(air, airAmount, Actionable.MODULATE));
        var reservation = Objects.requireNonNull(storage.reserveInsert(storage.snapshot(), fire, fireAmount).reservation());
        assertEquals(0, storage.insert(air, 1, Actionable.SIMULATE));
        assertFalse(tile.setLabel(Aspect.AIR));
        assertTrue(ResourceTransactions.commit(List.of(reservation)));
        assertEquals(tile.capacity(), tile.getEssentiaAmount(EnumFacing.WEST));
        var requester = new TileTube();
        requester.setSuction(Aspect.FIRE, 32);
        tile.setWorld(new TubeWorld(Map.of(BlockPos.ORIGIN.west(), requester)));
        assertSame(Aspect.FIRE, tile.getEssentiaType(EnumFacing.WEST));
        assertTrue(tile.setLabel(Aspect.AIR));

        var nbt = new NBTTagCompound();
        tile.saveAdditional(nbt);
        var restored = block.createHatch(null, block.getStateFromMeta(EnumFacing.WEST.getIndex()));
        restored.loadTag(nbt);
        var restoredStorage = Objects.requireNonNull(restored.output());
        assertEquals(airAmount, restored.getEssentiaAmount(EnumFacing.WEST));
        assertSame(Aspect.AIR, restored.getEssentiaType(EnumFacing.WEST));
        assertEquals(0, restored.takeEssentia(Aspect.AIR, 1, EnumFacing.EAST));
        assertEquals(0, restored.takeEssentia(Aspect.FIRE, 1, EnumFacing.WEST));
        assertEquals(airAmount, restored.takeEssentia(Aspect.AIR, airAmount, EnumFacing.WEST));
        assertEquals(ReservationResult.Status.INSUFFICIENT,
            restoredStorage.reserveInsert(restoredStorage.snapshot(), fire, 1).status());
        assertEquals(fireAmount, restoredStorage.amount(fire));
        assertTrue(restored.setLabel(null));
        assertEquals(fireAmount, restored.takeEssentia(Aspect.FIRE, fireAmount, EnumFacing.WEST));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aeStoragePortUsesTheSameDirectionalFilteredInventory() throws ReflectiveOperationException {
        var previous = AECapabilities.ME_STORAGE;
        var constructor = Capability.class.getDeclaredConstructor(String.class, Capability.IStorage.class, Callable.class);
        constructor.setAccessible(true);
        AECapabilities.ME_STORAGE = (Capability<MEStorage>) constructor.newInstance(MEStorage.class.getName(), null, null);
        try {
            var block = new EssentiaHatchBlock(true);
            var tile = block.createHatch(null, block.getDefaultState());
            var face = tile.getForward();
            var port = Objects.requireNonNull(tile.getCapability(AECapabilities.ME_STORAGE, face));
            var air = ThaumcraftIntegration.key(Aspect.AIR);
            var fire = ThaumcraftIntegration.key(Aspect.FIRE);
            var source = IActionSource.empty();
            assertNull(tile.getCapability(AECapabilities.ME_STORAGE, face.getOpposite()));
            assertNull(tile.getCapability(AECapabilities.ME_STORAGE, null));
            assertEquals(4, port.insert(air, 4, Actionable.MODULATE, source));
            assertEquals(3, tile.addEssentia(Aspect.FIRE, 3, face));
            assertEquals(4, Objects.requireNonNull(tile.input()).amount(air));
            assertTrue(tile.setLabel(Aspect.AIR));
            assertEquals(0, port.insert(fire, 1, Actionable.MODULATE, source));
            assertEquals(0, port.extract(air, 1, Actionable.MODULATE, source));
            var rotated = block.getOrientationStrategy().setFacing(block.getDefaultState(), face.getOpposite());
            tile.syncOrientationFromBlockState(rotated);
            assertEquals(0, port.insert(air, 1, Actionable.MODULATE, source));
            assertEquals(1, tile.addEssentia(Aspect.AIR, 1, face.getOpposite()));
        } finally {
            AECapabilities.ME_STORAGE = previous;
        }
    }

    @Test
    void configuredCapacityStillAllowsRollbackOfPreviouslySavedEssentia() {
        var block = new EssentiaHatchBlock(false);
        var tile = block.createHatch(null, block.getDefaultState());
        var storage = Objects.requireNonNull(tile.output());
        var air = ThaumcraftIntegration.key(Aspect.AIR);
        var fire = ThaumcraftIntegration.key(Aspect.FIRE);
        int saved = tile.capacity() + 5;
        storage.restore(List.of(new GenericStack(air, saved), new GenericStack(fire, 5)));
        assertTrue(tile.setLabel(Aspect.FIRE));
        var reservation = Objects.requireNonNull(storage.reserveExtract(storage.snapshot(), air, 10).reservation());
        var context = storage.context();
        context.lock();
        try {
            reservation.apply();
        } finally {
            context.unlock();
        }
        ResourceTransactions.rollback(List.of(reservation));
        assertEquals(saved, storage.amount(air));
        assertEquals(0, storage.insert(fire, 1, Actionable.SIMULATE));
        assertEquals(5, tile.takeEssentia(Aspect.FIRE, 5, tile.getForward()));
        assertEquals(0, storage.insert(fire, 1, Actionable.SIMULATE));
    }

    private static final class TubeWorld extends World {
        private final Map<BlockPos, TileEntity> tiles;

        TubeWorld(Map<BlockPos, TileEntity> tiles) {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.DEFAULT), "essentia"),
                new WorldProviderSurface(), new Profiler(), false);
            this.tiles = tiles;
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
        public long getTotalWorldTime() {
            return 0;
        }

        @Override
        public boolean isBlockLoaded(@NotNull BlockPos pos) {
            return true;
        }

        @Override
        public @Nullable TileEntity getTileEntity(@NotNull BlockPos pos) {
            return tiles.get(pos);
        }
    }
}
