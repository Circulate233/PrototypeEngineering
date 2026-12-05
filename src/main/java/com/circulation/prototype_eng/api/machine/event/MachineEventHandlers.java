package com.circulation.prototype_eng.api.machine.event;

import java.util.Objects;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.component.MachineSystem;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleListener;
import net.minecraft.util.ResourceLocation;

import java.util.List;

public final class MachineEventHandlers implements MachineLifecycleListener {
    private static final ResourceLocation ID = new ResourceLocation(Tags.MOD_ID, "machine_events");
    public static final ComponentType<MachineInstance, MachineEventHandlers> TYPE = new ComponentType<>(ID,
        ignored -> new MachineEventHandlers(), List.of(new MachineSystem<>() {
            @Override
            public ResourceLocation id() {
                return ID;
            }

            @Override
            public void onEvent(MachineInstance machine, MachineEventHandlers component, MachineEvent event) {
                Objects.requireNonNull(machine.type()).dispatchEvent(event);
            }
        }));

    @Override
    public void onLoaded(MachineLifecycleEvent.Loaded event) {
        Objects.requireNonNull(event.machine().type()).dispatchEvent(event);
    }

    @Override
    public void onUnloaded(MachineLifecycleEvent.Unloaded event) {
        Objects.requireNonNull(event.machine().type()).dispatchEvent(event);
    }

    @Override
    public void onFormedChanged(MachineLifecycleEvent.FormedChanged event) {
        Objects.requireNonNull(event.machine().type()).dispatchEvent(event);
    }

    @Override
    public void onControllerBroken(MachineLifecycleEvent.ControllerBroken event) {
        Objects.requireNonNull(event.machine().type()).dispatchEvent(event);
    }
}
