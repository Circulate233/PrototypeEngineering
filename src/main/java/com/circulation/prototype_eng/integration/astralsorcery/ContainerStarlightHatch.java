package com.circulation.prototype_eng.integration.astralsorcery;

import ae2.container.AEBaseContainer;
import ae2.container.guisync.GuiSync;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.text.TextComponentTranslation;
import org.jetbrains.annotations.NotNull;

public final class ContainerStarlightHatch extends AEBaseContainer {
    private final StarlightPort port;
    @GuiSync(0)
    public long starlight;
    @GuiSync(1)
    public long capacity;
    @GuiSync(2)
    public String constellation = "";

    public ContainerStarlightHatch(InventoryPlayer player, StarlightPort port) {
        super(player, port.tile());
        this.port = port;
        addPlayerInventorySlots(8, 84);
        setGuiTitle(new TextComponentTranslation(titleKey()));
        if (isServerSide()) syncFields();
    }

    public String titleKey() {
        return port.output() ? "tile.prototype_eng.starlight_output_hatch.name" : "tile.prototype_eng.starlight_input_hatch.name";
    }

    @Override
    public boolean canInteractWith(@NotNull EntityPlayer player) {
        return super.canInteractWith(player) && player.world.isBlockModifiable(player, port.tile().getPos());
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) syncFields();
        super.broadcastChanges();
    }

    private void syncFields() {
        starlight = port.amount();
        capacity = port.capacity();
        constellation = port.constellation();
    }
}
