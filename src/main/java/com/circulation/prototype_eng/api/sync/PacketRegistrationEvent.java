package com.circulation.prototype_eng.api.sync;

import net.minecraftforge.fml.common.eventhandler.Event;

public final class PacketRegistrationEvent extends Event {
    private final PacketRegistry registry;

    public PacketRegistrationEvent(PacketRegistry registry) {
        this.registry = registry;
    }

    public PacketRegistry registry() {
        return registry;
    }
}
