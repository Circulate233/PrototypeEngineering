package com.circulation.prototype_eng.api.resource;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.Event;

import java.nio.file.Path;

/**
 * Declares mod resource roots before research and machine runtime registration.
 */
public final class ModResourceRegistrationEvent extends Event {
    private final ObjectLinkedOpenHashSet<String> mods = new ObjectLinkedOpenHashSet<>();

    public void register(String modId) {
        if (!Loader.isModLoaded(modId))
            throw new IllegalArgumentException("Resource owner mod is not loaded: " + modId);
        if (!mods.add(modId)) throw new IllegalArgumentException("Duplicate mod resource declaration: " + modId);
    }

    public ModResources resources() {
        var roots = new ObjectLinkedOpenHashSet<Path>(mods.size());
        var containers = Loader.instance().getIndexedModList();
        for (String id : mods) roots.add(containers.get(id).getResource().toPath().toAbsolutePath().normalize());
        return new ModResources(new ObjectArrayList<>(roots));
    }
}
