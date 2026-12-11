package com.circulation.prototype_eng.api.machine.event;

import com.circulation.prototype_eng.api.machine.MachineInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Collects the main controller screen's additional information for one viewer.
 * Read machine state only during this server-side callback.
 */
public final class MachineGuiInfoEvent implements MachineEvent {
    private final MachineInstance machine;
    private final EntityPlayer viewer;
    private final Consumer<ITextComponent> lines;

    public MachineGuiInfoEvent(MachineInstance machine, EntityPlayer viewer, Consumer<ITextComponent> lines) {
        this.machine = machine;
        this.viewer = viewer;
        this.lines = lines;
    }

    @Override
    public MachineInstance machine() {
        return machine;
    }

    public EntityPlayer viewer() {
        return viewer;
    }

    public void addLine(ITextComponent line) {
        lines.accept(Objects.requireNonNull(line));
    }

    public void addLine(String text) {
        addLine(new TextComponentString(text));
    }
}
