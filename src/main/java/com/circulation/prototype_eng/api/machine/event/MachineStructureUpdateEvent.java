package com.circulation.prototype_eng.api.machine.event;

import com.circulation.prototype_eng.api.machine.MachineInstance;

public record MachineStructureUpdateEvent(MachineInstance machine, boolean formed,
                                          long generation) implements MachineEvent {
}
