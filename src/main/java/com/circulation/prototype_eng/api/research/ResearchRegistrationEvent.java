package com.circulation.prototype_eng.api.research;

import com.circulation.prototype_eng.api.research.content.ResearchContentResources;
import net.minecraftforge.fml.common.eventhandler.Event;


/**
 * Java research declarations, after computing resources freeze and before recipes are registered.
 */
public final class ResearchRegistrationEvent extends Event {
    private final ResearchRegistry registry;

    public ResearchRegistrationEvent(ResearchRegistry registry) {
        this.registry = registry;
    }

    @SuppressWarnings("unused") // Addons declare their research trees through this event.
    public ResearchRegistry registry() {
        return registry;
    }

    @SuppressWarnings("unused") // Addons register common-side bundled content during this event.
    public ResearchContentResources contents() {
        return ResearchContentResources.INSTANCE;
    }
}
