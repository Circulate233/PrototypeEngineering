package com.circulation.prototype_eng.api.machine.event;

import ae2.api.stacks.AEKey;
import com.circulation.prototype_eng.api.machine.MachineInstance;

@FunctionalInterface
public interface ControllerInventoryCallback {
    void accept(MachineInstance machine, AEKey key, long amount, int slot);
}
