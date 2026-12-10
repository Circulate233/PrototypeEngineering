package com.circulation.prototype_eng.api.machine.component;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.energy.EnergyInput;
import com.circulation.prototype_eng.api.energy.EnergyOutput;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.storage.ResourceHatch;
import com.circulation.prototype_eng.api.storage.ResourceInputGroups;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;

import java.util.List;

/**
 * Immutable discovered hatch bindings, installed by the host at its machine ownership boundary.
 * Discovery belongs to the server thread; recipe execution uses only the captured public contracts.
 * Replacing these bindings does not reactivate old contexts or waive their lifecycle validation.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public final class MachineHatches {
    public static final ComponentType<MachineInstance, MachineHatches> TYPE =
        new ComponentType<>(new ResourceLocation(Tags.MOD_ID, "hatches"), _ -> MachineHatches.EMPTY, ObjectLists.emptyList());
    private static final MachineHatches EMPTY = new MachineHatches(List.of(), List.of(), List.of());
    private final List<? extends ResourceHatch> resources;
    private final List<? extends EnergyInput> energyInputs;
    private final List<? extends EnergyOutput> energyOutputs;
    private volatile ResourceInputGroups.Capture inputGroups;

    /**
     * Borrows resource/output bindings and orders energy inputs with independent sources first.
     * All lists must remain unchanged for the binding lifetime.
     */
    public MachineHatches(List<? extends ResourceHatch> resources,
                          List<? extends EnergyInput> energyInputs,
                          List<? extends EnergyOutput> energyOutputs) {
        this.resources = resources;
        this.energyInputs = independentEnergyFirst(energyInputs);
        this.energyOutputs = energyOutputs;
    }

    private static List<? extends EnergyInput> independentEnergyFirst(List<? extends EnergyInput> sources) {
        boolean shared = false;
        for (int index = 0; index < sources.size(); index++) {
            if (sources.get(index).resourceStorage() != null) shared = true;
            else if (shared) {
                var ordered = new ObjectArrayList<EnergyInput>(sources.size());
                for (int pass = 0; pass < 2; pass++) {
                    for (int sourceIndex = 0; sourceIndex < sources.size(); sourceIndex++) {
                        var source = sources.get(sourceIndex);
                        if ((source.resourceStorage() != null) == (pass == 1)) ordered.add(source);
                    }
                }
                return ordered;
            }
        }
        return sources;
    }

    public static MachineHatches get(MachineInstance machine) {
        var hatches = machine.components().get(TYPE);
        return hatches == null ? EMPTY : hatches;
    }

    public List<? extends ResourceHatch> resources() {
        return resources;
    }

    /**
     * Reuse immutable partitions until a physical color/partition membership changes.
     */
    public ResourceInputGroups.Capture inputGroups() {
        var captured = inputGroups;
        if (captured != null && captured.current(this)) return captured;
        captured = ResourceInputGroups.capture(this);
        inputGroups = captured;
        return captured;
    }

    public List<? extends EnergyInput> energyInputs() {
        return energyInputs;
    }

    public List<? extends EnergyOutput> energyOutputs() {
        return energyOutputs;
    }
}
