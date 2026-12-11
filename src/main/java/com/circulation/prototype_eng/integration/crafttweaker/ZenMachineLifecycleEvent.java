package com.circulation.prototype_eng.integration.crafttweaker;

import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.machine.event.MachineStructureUpdateEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;

@ZenRegister
@ZenClass("mods.prototype_eng.MachineLifecycleEvent")
@SuppressWarnings("unused")
public record ZenMachineLifecycleEvent(MachineEvent value) {
    @ZenGetter("controller")
    public ZenControllerContext controller() {
        return new ZenControllerContext(value.machine());
    }

    @ZenGetter("formed")
    public boolean formed() {
        if (value instanceof MachineStructureUpdateEvent update) return update.formed();
        if (value instanceof MachineLifecycleEvent lifecycle) return lifecycle.context().formed();
        return controller().formed();
    }

    @ZenGetter("previousFormed")
    public boolean previousFormed() {
        if (!(value instanceof MachineLifecycleEvent.FormedChanged changed))
            throw new IllegalStateException("Not a formation change event");
        return changed.previousFormed();
    }

    @ZenGetter("loadBoundary")
    public String loadBoundary() {
        if (!(value instanceof MachineLifecycleEvent.Loaded loaded))
            throw new IllegalStateException("Not a load event");
        return loaded.boundary().name();
    }

    @ZenGetter("unloadReason")
    public String unloadReason() {
        if (!(value instanceof MachineLifecycleEvent.Unloaded unloaded))
            throw new IllegalStateException("Not an unload event");
        return unloaded.reason().name();
    }

    @ZenGetter("generation")
    public long generation() {
        if (!(value instanceof MachineStructureUpdateEvent update))
            throw new IllegalStateException("Not a structure update event");
        return update.generation();
    }
}
