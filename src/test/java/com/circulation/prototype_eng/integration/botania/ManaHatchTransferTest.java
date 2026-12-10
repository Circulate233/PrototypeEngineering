package com.circulation.prototype_eng.integration.botania;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirements;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeStage;
import com.circulation.prototype_eng.api.recipe.requirement.ResourceRequirement;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.ReservationResult;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import com.circulation.prototype_eng.recipe.RecipeStageExecutor;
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
import net.minecraftforge.common.capabilities.Capability;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vazkii.botania.common.block.tile.mana.TileSpreader;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.*;

class ManaHatchTransferTest {
    private static final ManaKey KEY = ManaKey.INSTANCE;
    private Capability<ResourceHatch> previousResource;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void registerCapability() throws ReflectiveOperationException {
        if (!AEKeyTypes.getAll().contains(ManaKey.TYPE)) AEKeyTypes.register(ManaKey.TYPE);
        previousResource = HatchCapabilities.RESOURCE;
        var constructor = Capability.class.getDeclaredConstructor(String.class, Capability.IStorage.class, Callable.class);
        constructor.setAccessible(true);
        HatchCapabilities.RESOURCE = (Capability<ResourceHatch>) constructor.newInstance(ResourceHatch.class.getName(), null, null);
    }

    @AfterEach
    void restoreCapability() {
        HatchCapabilities.RESOURCE = previousResource;
    }

    @Test
    void recipeOutputSuppliesAdjacentSpreadersWithoutSpendingHeldMana() {
        var tile = new ManaHatchTile(2, HatchMode.OUTPUT, KEY);
        var hatch = Objects.requireNonNull(HatchCapabilities.findResource(tile, null));
        assertNull(hatch.input());
        var output = Objects.requireNonNull(hatch.output());
        assertFalse(tile.canRecieveManaFromBursts());
        assertEquals(0, tile.insertMana(25, Actionable.MODULATE));

        var recipe = Objects.requireNonNull(output.reserveInsert(output.snapshot(), KEY, 100).reservation());
        assertTrue(ResourceTransactions.commit(List.of(recipe)));
        var held = Objects.requireNonNull(output.reserveExtract(output.snapshot(), KEY, 20).reservation());
        var full = new Spreader(30);
        full.recieveMana(30);
        var first = new Spreader(75);
        first.recieveMana(10);
        var second = new Spreader(80);
        var distant = new Spreader(80);
        var unloaded = new Spreader(80);
        tile.setPos(BlockPos.ORIGIN);
        tile.setWorld(new NeighborWorld(Map.of(BlockPos.ORIGIN.down(), full, BlockPos.ORIGIN.up(), first,
            BlockPos.ORIGIN.north(), second, BlockPos.ORIGIN.east(), unloaded, BlockPos.ORIGIN.south(2), distant)));

        tile.update();
        assertEquals(75, first.getCurrentMana());
        assertEquals(15, second.getCurrentMana());
        assertEquals(30, full.getCurrentMana());
        assertEquals(0, distant.getCurrentMana());
        assertEquals(0, unloaded.getCurrentMana());
        assertEquals(20, tile.getCurrentMana());
        ResourceTransactions.rollback(List.of(held));

        tile.update();
        assertEquals(35, second.getCurrentMana());
        assertEquals(0, tile.getCurrentMana());
    }

    @Test
    void loadingAnOverCapacityOutputPreservesManaAndKeepsTheSharedTierLimit() {
        var input = new ManaHatchTile(1, HatchMode.INPUT, KEY);
        int limit = input.configuredCapacity();
        var saved = new NBTTagCompound();
        saved.setInteger("Tier", 1);
        saved.setString("Direction", "OUTPUT");
        var entry = new NBTTagCompound();
        entry.setTag("Key", ResourceKeyNbt.INSTANCE.encode(KEY));
        entry.setInteger("Slot", 0);
        entry.setLong("Quantity", limit + 60L);
        var stored = new NBTTagList();
        stored.appendTag(entry);
        saved.setTag("Output", stored);
        var restored = new ManaHatchTile(2, HatchMode.INPUT, KEY);
        restored.loadTag(saved);
        assertEquals(limit, restored.configuredCapacity());
        var output = Objects.requireNonNull(Objects.requireNonNull(HatchCapabilities.findResource(restored, null)).output());
        assertEquals(limit + 60L, output.amount(KEY));
        assertEquals(25, output.extract(KEY, 25, Actionable.MODULATE));
        assertEquals(0, output.insert(KEY, 25, Actionable.SIMULATE));
        assertEquals(ReservationResult.Status.INSUFFICIENT, output.reserveInsert(output.snapshot(), KEY, 25).status());
        assertEquals(60, output.extract(KEY, 60, Actionable.MODULATE));
        assertEquals(25, output.insert(KEY, 100, Actionable.MODULATE));

        var tag = new NBTTagCompound();
        restored.saveAdditional(tag);
        var reloaded = new ManaHatchTile(1, HatchMode.INPUT, KEY);
        reloaded.loadTag(tag);
        assertEquals(limit, reloaded.getCurrentMana());
        assertFalse(reloaded.canRecieveManaFromBursts());
    }

    @Test
    void mixedHatchUsesOneBalanceForRecipeStagesBurstsAndSpreaders() {
        var tile = new ManaHatchTile(1, HatchMode.MIXED, KEY);
        var hatch = Objects.requireNonNull(HatchCapabilities.findResource(tile, null));
        assertSame(hatch.input(), hatch.output());
        int capacity = tile.configuredCapacity();
        tile.recieveMana(capacity);

        var machine = new MachineInstance();
        machine.components().put(MachineHatches.TYPE, new MachineHatches(List.of(hatch), List.of(), List.of()));
        var recipe = new MachineRecipe(new ResourceLocation("mana_test", "mixed"), 1, List.of(
            RecipeRequirements.RESOURCES.requirement(new ResourceLocation("mana_test", "balance"),
                new ResourceRequirement(List.of(new GenericStack(KEY, 50)), List.of(new GenericStack(KEY, 40))))));
        var process = new RecipeProcess(machine, recipe, 1);
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.execute(process, RecipeStage.START));
        assertEquals(50, tile.getAvailableSpaceForMana());
        assertSame(ProcessResult.SUCCESS, RecipeStageExecutor.execute(process, RecipeStage.END));
        assertEquals(10, tile.getAvailableSpaceForMana());
        tile.recieveMana(20);
        assertEquals(capacity, tile.getCurrentMana());

        var spreader = new Spreader(30);
        tile.setWorld(new NeighborWorld(Map.of(BlockPos.ORIGIN.up(), spreader)));
        tile.update();
        assertEquals(30, spreader.getCurrentMana());
        assertEquals(30, tile.getAvailableSpaceForMana());
        var saved = new NBTTagCompound();
        tile.saveAdditional(saved);
        var reloaded = new ManaHatchTile(2, HatchMode.INPUT, KEY);
        reloaded.loadTag(saved);
        var restoredHatch = Objects.requireNonNull(HatchCapabilities.findResource(reloaded, null));
        assertSame(restoredHatch.input(), restoredHatch.output());
        assertEquals(capacity - 30, reloaded.getCurrentMana());
    }

    private static final class Spreader extends TileSpreader {
        private final int capacity;

        Spreader(int capacity) { this.capacity = capacity; }

        @Override public int getMaxMana() { return capacity; }
        @Override public void markDirty() { }
    }

    private static final class NeighborWorld extends World {
        private final Map<BlockPos, TileEntity> tiles;

        NeighborWorld(Map<BlockPos, TileEntity> tiles) {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.DEFAULT), "mana"),
                new WorldProviderSurface(), new Profiler(), false);
            this.tiles = tiles;
        }

        @Override protected @NotNull IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return true; }
        @Override public long getTotalWorldTime() { return 1; }
        @Override public boolean isBlockLoaded(@NotNull BlockPos pos) { return !BlockPos.ORIGIN.east().equals(pos); }
        @Override public @Nullable TileEntity getTileEntity(@NotNull BlockPos pos) { return tiles.get(pos); }
        @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity tile) { }
    }
}
