package com.circulation.prototype_eng.integration.bloodmagic;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.container.AEBaseContainer;
import ae2.container.SlotSemantics;
import ae2.container.guisync.GuiSync;
import ae2.container.slot.AppEngSlot;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ContainerLifeEssenceHatch extends AEBaseContainer {
    public static final String TITLE_KEY = "tile.prototype_eng.life_essence_hatch.name";
    public static final int ORB_X = 80;
    public static final int ORB_Y = 34;
    private final BloodMagicHatchTile tile;
    private final ItemStackHandler inventory;
    private final AppEngSlot orbSlot;

    @GuiSync(0)
    public int lifeEssence;
    @GuiSync(1)
    public int capacity;

    private ContainerLifeEssenceHatch(InventoryPlayer player, BloodMagicHatchTile tile, ItemStackHandler inventory) {
        super(player, tile);
        this.tile = tile;
        this.inventory = inventory;
        orbSlot = new AppEngSlot(new PlatformInventoryWrapper(inventory), 0, ORB_X, ORB_Y);
        orbSlot.setEmptyTooltip(() -> List.of(new TextComponentTranslation("chat.prototype_eng.blood_magic.no_orb")));
        addSlotToContainer(orbSlot, SlotSemantics.MACHINE_INPUT);
        addPlayerInventorySlots(8, 84);
        setGuiTitle(new TextComponentTranslation(TITLE_KEY));
        if (isServerSide()) syncFields();
    }

    public static @Nullable ContainerLifeEssenceHatch open(InventoryPlayer player, BloodMagicHatchTile tile) {
        var inventory = tile.orbSlot();
        return inventory == null ? null : new ContainerLifeEssenceHatch(player, tile, inventory);
    }

    public Slot orbSlot() {
        return orbSlot;
    }

    @Override
    public boolean canInteractWith(@NotNull EntityPlayer player) {
        return tile.orbSlot() == inventory && super.canInteractWith(player) && player.world.isBlockModifiable(player, tile.getPos());
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) syncFields();
        super.broadcastChanges();
    }

    private void syncFields() {
        var soul = tile.soul();
        lifeEssence = soul == null ? 0 : (int) soul.read();
        capacity = soul == null ? 0 : soul.capacity();
    }
}
