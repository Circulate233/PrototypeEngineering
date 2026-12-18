package com.circulation.prototype_eng.container;

import ae2.container.AEBaseContainer;
import ae2.container.SlotSemantics;
import ae2.container.guisync.GuiSync;
import ae2.container.slot.AppEngSlot;
import ae2.helpers.InventoryAction;
import ae2.helpers.externalstorage.GenericStackInv;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.network.NetworkWorkState;
import com.circulation.prototype_eng.integration.ftb.FtbOwnerTeamResolver;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMaps;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Native controller resources, player inventory and the joined machine status snapshot.
 */
public final class ContainerMachine extends AEBaseContainer {
    public static final int INVENTORY_COLUMNS = 4;
    public static final int INVENTORY_X = 139, INVENTORY_Y = 174;
    private static final String VIEW = "view";
    private final MachineControllerHost tile;
    private final ControllerGuiInventory controllerSlots;
    @GuiSync(0)
    public MachineGuiSnapshot snapshot = MachineGuiSnapshot.EMPTY;
    @GuiSync(1)
    public int availableInventorySlots;
    @GuiSync(2)
    private MachineGuiInfo guiInfo = MachineGuiInfo.EMPTY;
    @GuiSync(3)
    public String ownerName = "";
    @GuiSync(4)
    public @Nullable NetworkWorkState networkState;
    @GuiSync(5)
    public boolean teamOwner;
    @GuiSync(6)
    public long concurrency = -1;
    @GuiSync(7)
    public int concurrencyUsed;
    @GuiSync(8)
    public NetworkCenterResourcePacket consumptionUpdate = NetworkCenterResourcePacket.EMPTY;
    @GuiSync(9)
    public boolean networkRequired;
    public final NetworkCenterResourceView consumption = new NetworkCenterResourceView();
    private final NetworkCenterDisplay consumptionDisplay = new NetworkCenterDisplay();
    private int requestedOffset;
    private int visibleRows = MachineGuiSnapshot.MAX_ROWS;
    private final MachineGuiSnapshot.Capture display = new MachineGuiSnapshot.Capture();
    private final Runnable displayRead = this::captureDisplay;
    private boolean captureQueued;
    private boolean infoCaptureFailed;

    public ContainerMachine(InventoryPlayer player, MachineControllerHost tile) {
        super(player, tile.blockEntity());
        this.tile = tile;
        setGuiTitle(tile.type().displayName().text());
        GenericStackInv inventory;
        if (isClientSide()) {
            var clientInventory = new ControllerInventory(null);
            clientInventory.setAvailableSlots(ControllerInventory.CAPACITY);
            inventory = clientInventory;
        } else {
            refreshInventory();
            inventory = tile.controllerInventory();
        }
        controllerSlots = new ControllerGuiInventory(inventory);
        for (int slot = 0; slot < ControllerInventory.CAPACITY; slot++) {
            int index = slot;
            var nativeSlot = new AppEngSlot(controllerSlots, slot, inventoryX(slot), inventoryY(slot)) {
                @Override
                public boolean isSlotEnabled() {
                    return isControllerSlotAvailable(index) && super.isSlotEnabled();
                }
            };
            addSlotToContainer(nativeSlot, SlotSemantics.STORAGE);
        }
        addPlayerInventorySlots(216, 172);
        registerClientAction(VIEW, View.class, 80, view -> {
            if (view != null && canInteractWith(getPlayer()) && view.offset >= 0 && view.rows >= 1 && view.rows <= MachineGuiSnapshot.MAX_ROWS) {
                requestedOffset = view.offset;
                visibleRows = view.rows;
            }
        });
    }

    public static int inventoryX(int slot) {
        return INVENTORY_X + slot % INVENTORY_COLUMNS * 18;
    }

    public static int inventoryY(int slot) {
        return INVENTORY_Y + slot / INVENTORY_COLUMNS * 18;
    }

    public boolean isControllerSlotAvailable(int slot) {
        return slot >= 0 && slot < ControllerInventory.CAPACITY && slot < availableInventorySlots;
    }

    private boolean isSlotAvailable(Slot slot) {
        return slot.slotNumber >= ControllerInventory.CAPACITY || isControllerSlotAvailable(slot.slotNumber);
    }

    private void refreshInventory() {
        if (isServerSide()) availableInventorySlots = tile.refreshControllerInventorySlots();
    }

    public void requestView(int offset, int rows) {
        sendClientAction(VIEW, new View(offset, rows));
    }

    public MachineGuiInfo guiInfo() {
        return guiInfo;
    }

    @Override
    public void onSlotChange(Slot slot) {
        if (slot.slotNumber < ControllerInventory.CAPACITY) controllerSlots.sendChangeNotification(slot.slotNumber);
        super.onSlotChange(slot);
    }

    @Override
    public void doAction(EntityPlayerMP player, InventoryAction action, int slot, long id) {
        refreshInventory();
        if (slot >= 0 && slot < ControllerInventory.CAPACITY && !isControllerSlotAvailable(slot)) return;
        super.doAction(player, action, slot, id);
    }

    @Override
    public @NotNull ItemStack slotClick(int slotId, int dragType, @NotNull ClickType clickType, @NotNull EntityPlayer player) {
        refreshInventory();
        if (slotId >= 0 && slotId < ControllerInventory.CAPACITY && !isControllerSlotAvailable(slotId))
            return ItemStack.EMPTY;
        return super.slotClick(slotId, dragType, clickType, player);
    }

    @Override
    public @NotNull ItemStack transferStackInSlot(@NotNull EntityPlayer player, int index) {
        refreshInventory();
        if (index >= 0 && index < ControllerInventory.CAPACITY && !isControllerSlotAvailable(index))
            return ItemStack.EMPTY;
        return super.transferStackInSlot(player, index);
    }

    @Override
    protected boolean isValidQuickMoveDestination(Slot slot, ItemStack stack, boolean fromPlayer) {
        return isSlotAvailable(slot) && super.isValidQuickMoveDestination(slot, stack, fromPlayer);
    }

    @Override
    public boolean canDragIntoSlot(@NotNull Slot slot) {
        return isSlotAvailable(slot) && super.canDragIntoSlot(slot);
    }

    @Override
    public boolean canMergeSlot(@NotNull ItemStack stack, @NotNull Slot slot) {
        return isSlotAvailable(slot) && super.canMergeSlot(stack, slot);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide() && !captureQueued && canInteractWith(getPlayer())) {
            captureQueued = true;
            tile.readDisplayAtBoundary(displayRead);
        }
        super.broadcastChanges();
    }

    private void captureDisplay() {
        try {
            if (getPlayer().openContainer != this || !canInteractWith(getPlayer())) return;
            refreshInventory();
            var machine = tile.machine();
            if (machine == null || !machine.active()) {
                display.clear();
                var lifecycle = machine == null ? null : machine.lifecycle();
                snapshot = MachineGuiSnapshot.unavailable(tile.formed(), tile.type().structureId().toString(),
                    lifecycle == null ? null : lifecycle.structureMismatchPosition());
            } else {
                snapshot = display.read(machine, requestedOffset, visibleRows);
            }
            captureNetwork(machine);
            captureInfo(machine);
            if (machine != null && machine.networkDevice() != null) super.broadcastChanges();
        } finally {
            captureQueued = false;
        }
    }

    private void captureNetwork(@Nullable MachineInstance machine) {
        var device = machine == null ? null : machine.networkDevice();
        var view = device == null ? null : device.view();
        networkRequired = machine != null && machine.requiresNetwork();
        var team = view == null ? null : view.team();
        var owner = machine == null ? null : FtbOwnerTeamResolver.displayOwner(getPlayer().world.getMinecraftServer(), machine);
        ownerName = owner == null ? "" : owner.name();
        teamOwner = owner != null && owner.team();
        networkState = view == null ? null : view.displayState(networkRequired);
        concurrency = team == null ? -1 : team.concurrencyPerTick();
        concurrencyUsed = team == null ? 0 : view.usedConcurrency();
        var update = consumptionDisplay.capture(view == null ? Reference2DoubleMaps.emptyMap() : view.consumption(), _ -> 0);
        if (update != null) consumptionUpdate = update;
    }

    @Override
    public void addListener(IContainerListener listener) {
        consumptionUpdate = consumptionDisplay.fullPacket();
        super.addListener(listener);
    }

    @Override
    public void onServerDataSync(ShortSet updatedFields) {
        if (updatedFields.contains((short) 8)) consumption.receive(consumptionUpdate);
        super.onServerDataSync(updatedFields);
    }

    private void captureInfo(@Nullable MachineInstance machine) {
        if (machine == null) {
            guiInfo = MachineGuiInfo.EMPTY;
            infoCaptureFailed = false;
            return;
        }
        var type = tile.type();
        try {
            guiInfo = MachineGuiInfo.capture(type, machine, getPlayer(), guiInfo);
            infoCaptureFailed = false;
        } catch (RuntimeException failure) {
            if (!infoCaptureFailed)
                PrototypeEngineering.LOGGER.error("Failed to collect GUI information for machine {} at {}", type.id(), tile.blockEntity().getPos(), failure);
            infoCaptureFailed = true;
            guiInfo = MachineGuiInfo.EMPTY;
        }
    }

    /**
     * AE2's Gson codec reads this bounded view request; it grants no inventory permissions.
     */
    public static final class View {
        int offset;
        int rows;

        @SuppressWarnings("unused") // AE2's Gson codec constructs this wire DTO.
        public View() {
        }

        public View(int offset, int rows) {
            this.offset = offset;
            this.rows = rows;
        }
    }
}
