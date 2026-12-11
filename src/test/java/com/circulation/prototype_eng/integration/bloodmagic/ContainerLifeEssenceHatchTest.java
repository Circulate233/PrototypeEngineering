package com.circulation.prototype_eng.integration.bloodmagic;

import WayofTime.bloodmagic.core.data.Binding;
import WayofTime.bloodmagic.iface.IBindable;
import WayofTime.bloodmagic.orb.BloodOrb;
import WayofTime.bloodmagic.orb.IBloodOrb;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerLifeEssenceHatchTest {
    @Test
    void aeContainerMovesOnlyABoundOrbThroughItsSingleMachineSlot() {
        Bootstrap.register();
        var world = new MenuWorld();
        var profile = new GameProfile(UUID.randomUUID(), "menu_test");
        var player = new EntityPlayer(world, profile) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
        var tile = new BloodMagicHatchTile(BloodMagicHatchTile.Kind.LIFE_ESSENCE);
        tile.setWorld(world);
        world.tile = tile;
        var menu = Objects.requireNonNull(ContainerLifeEssenceHatch.open(player.inventory, tile));
        var slot = menu.orbSlot();
        assertFalse(slot.isItemValid(new ItemStack(Items.COAL)));
        assertFalse(slot.isItemValid(new ItemStack(new Orb(null))));
        var rejected = new ItemStack(Items.COAL);
        assertSame(rejected, Objects.requireNonNull(tile.orbSlot()).insertItem(0, rejected, false));
        var orb = new Orb(UUID.randomUUID());
        var stack = new ItemStack(orb);
        assertTrue(slot.isItemValid(stack));
        player.inventory.setInventorySlotContents(0, stack);
        int hotbar = menu.inventorySlots.indexOf(menu.inventorySlots.stream()
                                                                    .filter(candidate -> candidate.inventory == player.inventory && candidate.getSlotIndex() == 0).findFirst().orElseThrow());

        menu.transferStackInSlot(player, hotbar);
        assertSame(orb, slot.getStack().getItem());
        assertTrue(player.inventory.getStackInSlot(0).isEmpty());
        menu.transferStackInSlot(player, slot.slotNumber);
        assertFalse(slot.getHasStack());
        assertTrue(player.inventory.mainInventory.stream().anyMatch(item -> item.getItem() == orb));

        assertNull(ContainerLifeEssenceHatch.open(player.inventory, new BloodMagicHatchTile(BloodMagicHatchTile.Kind.WILL_INPUT)));
        assertNull(ContainerLifeEssenceHatch.open(player.inventory, new BloodMagicHatchTile(BloodMagicHatchTile.Kind.WILL_OUTPUT)));
    }

    @Test
    void actualModelStateFollowsOrbTransfersAndSyncsWithoutTheOrbItem() {
        Bootstrap.register();
        var world = new MenuWorld();
        var block = new BloodMagicHatchBlock.LifeEssence();
        var state = block.getDefaultState();
        var server = Objects.requireNonNull(block.createTileEntity(world, state));
        var client = Objects.requireNonNull(block.createTileEntity(world, state));
        var slot = Objects.requireNonNull(server.orbSlot());
        var stack = new ItemStack(new Orb(UUID.randomUUID(), 5));
        world.tile = server;

        assertTrue(slot.insertItem(0, stack, true).isEmpty());
        assertSame(state, block.getActualState(state, world, BlockPos.ORIGIN));
        assertTrue(slot.insertItem(0, stack, false).isEmpty());
        assertEquals(BloodMagicHatchTile.OrbAppearance.ARCHMAGE,
            block.getActualState(state, world, BlockPos.ORIGIN).getValue(BloodMagicHatchBlock.LifeEssence.ORB));

        world.tile = client;
        var packet = Unpooled.buffer();
        try {
            server.writeToStream(packet);
            assertTrue(client.readFromStream(packet));
            assertFalse(packet.isReadable());
            assertTrue(Objects.requireNonNull(client.orbSlot()).getStackInSlot(0).isEmpty());
            assertEquals(BloodMagicHatchTile.OrbAppearance.ARCHMAGE,
                block.getActualState(state, world, BlockPos.ORIGIN).getValue(BloodMagicHatchBlock.LifeEssence.ORB));

            slot.extractItem(0, 1, false);
            packet.clear();
            server.writeToStream(packet);
            assertTrue(client.readFromStream(packet));
            assertSame(state, block.getActualState(state, world, BlockPos.ORIGIN));
        } finally {
            packet.release();
        }
    }

    private static final class Orb extends Item implements IBloodOrb, IBindable {
        private final @Nullable Binding owner;
        private final BloodOrb tier;

        private Orb(@Nullable UUID owner) {
            this(owner, 1);
        }

        private Orb(@Nullable UUID owner, int tier) {
            this.owner = owner == null ? null : new Binding(owner, "offline_orb_owner");
            this.tier = new BloodOrb("menu_test", tier, 5000, 1);
        }

        @Override
        public @Nullable Binding getBinding(ItemStack stack) {
            return owner;
        }

        @Override
        public BloodOrb getOrb(ItemStack stack) {
            return tier;
        }
    }

    private static final class MenuWorld extends World {
        private @Nullable TileEntity tile;

        private MenuWorld() {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "blood_magic"),
                new WorldProviderSurface(), new Profiler(), false);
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
        public @NotNull BlockPos getSpawnPoint() {
            return BlockPos.ORIGIN;
        }

        @Override
        public @Nullable TileEntity getTileEntity(@NotNull BlockPos pos) {
            return BlockPos.ORIGIN.equals(pos) ? tile : null;
        }

        @Override
        public boolean isBlockModifiable(@NotNull EntityPlayer player, @NotNull BlockPos pos) {
            return true;
        }
    }
}
