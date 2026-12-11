package com.circulation.prototype_eng.api.machine.event;

import ae2.api.stacks.AEKey;
import com.circulation.prototype_eng.api.machine.MachineInstance;

/**
 * Completed server-side operations. Amount is positive; slot is the physical zero-based index.
 */
public sealed interface ControllerInventoryEvent extends MachineEvent {
    AEKey key();

    long amount();

    int slot();

    record Insert(MachineInstance machine, AEKey key, long amount, int slot) implements ControllerInventoryEvent {
    }

    record Extract(MachineInstance machine, AEKey key, long amount, int slot) implements ControllerInventoryEvent {
    }
}
