package com.circulation.prototype_eng.api.storage;

import com.circulation.prototype_eng.api.machine.MachineInstance;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * Bindings change on the server thread. Publishing a storage change may run on any worker.
 */
public class RecipeScanSource {
    private static final MachineInstance[] EMPTY = new MachineInstance[0];
    private volatile MachineInstance[] controllers = EMPTY;
    private @Nullable Reference2IntOpenHashMap<MachineInstance> aliases;

    public final void bind(MachineInstance machine) {
        var current = controllers;
        for (var controller : current) {
            if (controller != machine) continue;
            if (aliases == null) aliases = new Reference2IntOpenHashMap<>(1);
            aliases.addTo(machine, 1);
            return;
        }
        var next = Arrays.copyOf(current, current.length + 1);
        next[current.length] = machine;
        controllers = next;
        bindingChanged(machine, true);
    }

    public final void unbind(MachineInstance machine) {
        if (aliases != null && aliases.containsKey(machine)) {
            if (aliases.addTo(machine, -1) == 1) aliases.removeInt(machine);
            return;
        }
        var current = controllers;
        for (int i = 0; i < current.length; i++) {
            if (current[i] != machine) continue;
            var next = current.length == 1 ? EMPTY : Arrays.copyOf(current, current.length - 1);
            if (i < next.length) next[i] = current[next.length];
            controllers = next;
            bindingChanged(machine, false);
            return;
        }
        throw new IllegalStateException("Controller is not bound to this storage");
    }

    protected void bindingChanged(MachineInstance machine, boolean bound) {
    }

    public final List<MachineInstance> controllers() {
        return List.of(controllers);
    }

    public final void requestRecipeScan() {
        for (var machine : controllers) machine.requestRecipeScan();
    }
}
