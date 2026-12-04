package com.circulation.prototype_eng.api.integration.top;

import net.minecraftforge.fml.common.eventhandler.Event;

import java.util.Objects;

/**
 * Fired on the Forge event bus at the end of common post-init, before the display registry freezes.
 * Callbacks use AE2's tooltip API and can be registered without TOP installed.
 */
public final class ProbeInfoRegistrationEvent extends Event {
    private final ProbeInfoRegistry registry;

    public ProbeInfoRegistrationEvent(ProbeInfoRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "TOP display registry");
    }

    public ProbeInfoRegistry registry() {
        return registry;
    }
}
