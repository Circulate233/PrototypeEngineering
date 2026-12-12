package com.circulation.prototype_eng.machine.data;

import com.circulation.prototype_eng.api.data.ComponentData;
import com.circulation.prototype_eng.api.data.DataComponents;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Called only by the joined machine owner; process identity survives a slot transfer, never replacement.
 */
public final class MachineDataSnapshots {
    private final Reference2LongOpenHashMap<RecipeProcess> transferred = new Reference2LongOpenHashMap<>(1);
    private final ObjectArrayList<Occupied> occupied = new ObjectArrayList<>(1);
    private long rosterRevision;
    private long nextIdentity;
    private long revision;
    @Nullable
    private MachineInstance owner;
    @Nullable
    private MachineDataSnapshot previous;

    public MachineDataSnapshot observe(@Nullable MachineInstance machine, long generation) {
        if (machine != null) machine.requirePersistenceBoundary();
        var data = machine == null ? null : snapshot(machine.components().get(DataComponents.MACHINE));
        long roster = machine == null ? 0 : machine.recipeRosterRevision();
        if (machine != owner) {
            clear();
            owner = machine;
        }
        boolean sameRoster = previous != null && rosterRevision == roster;
        var captured = sameRoster ? refreshData(previous.hosts()) : captureRoster(machine);
        rosterRevision = roster;
        if (previous != null && previous.generation() == generation && Objects.equals(previous.machine(), data)
            && (previous.hosts() == captured || !sameRoster && previous.hosts().equals(captured))) return previous;
        revision = Math.incrementExact(revision);
        previous = new MachineDataSnapshot(generation, revision, data, captured);
        return previous;
    }

    private List<MachineDataSnapshot.Host> captureRoster(@Nullable MachineInstance machine) {
        if (machine == null) return List.of();
        for (int i = 0; i < occupied.size(); i++) {
            var entry = occupied.get(i);
            transferred.put(entry.process, entry.identity);
        }
        occupied.clear();
        var registered = machine.recipeHosts();
        // Registration only appends hosts. Slot layouts may change in place within any host.
        List<MachineDataSnapshot.Host> prior = previous == null ? List.of() : previous.hosts();
        var captured = new ObjectArrayList<MachineDataSnapshot.Host>(registered.size());
        for (int i = 0; i < registered.size(); i++) {
            var current = registered.get(i).slots();
            var before = i < prior.size() ? prior.get(i) : null;
            long hostId = before == null ? nextId() : before.identity();
            var slots = new ObjectArrayList<MachineDataSnapshot.Slot>(current.size());
            for (int j = 0; j < current.size(); j++) {
                var slot = current.get(j);
                var old = before != null && j < before.slots().size() ? before.slots().get(j) : null;
                var process = slot.process();
                MachineDataSnapshot.Process fact = null;
                if (process != null) {
                    long id = transferred.getLong(process);
                    if (id == 0) id = nextId();
                    occupied.add(new Occupied(process, id, i, j));
                    var data = snapshot(process.components().get(DataComponents.PROCESS));
                    var priorProcess = old == null ? null : old.process();
                    fact = priorProcess != null && priorProcess.identity() == id && Objects.equals(priorProcess.data(), data)
                        ? priorProcess : new MachineDataSnapshot.Process(id, process.recipe().id(), data);
                }
                slots.add(old != null && old.process() == fact && old.name().equals(slot.name())
                    ? old : new MachineDataSnapshot.Slot(slot.name(), fact));
            }
            captured.add(new MachineDataSnapshot.Host(hostId, slots));
        }
        transferred.clear();
        return captured;
    }

    private long nextId() {
        nextIdentity = Math.incrementExact(nextIdentity);
        return nextIdentity;
    }

    // The roster revision pins the indices. Older snapshots may still be used for chunk replay.
    private List<MachineDataSnapshot.Host> refreshData(List<MachineDataSnapshot.Host> original) {
        ObjectArrayList<MachineDataSnapshot.Host> updated = null;
        for (int i = 0; i < occupied.size(); i++) {
            var entry = occupied.get(i);
            var host = original.get(entry.host);
            var slot = host.slots().get(entry.slot);
            var data = snapshot(entry.process.components().get(DataComponents.PROCESS));
            if (Objects.equals(Objects.requireNonNull(slot.process()).data(), data)) continue;
            if (updated == null) updated = new ObjectArrayList<>(original);
            if (updated.get(entry.host) == host)
                updated.set(entry.host, new MachineDataSnapshot.Host(host.identity(), new ObjectArrayList<>(host.slots())));
            var fact = new MachineDataSnapshot.Process(entry.identity, entry.process.recipe().id(), data);
            updated.get(entry.host).slots().set(entry.slot, new MachineDataSnapshot.Slot(slot.name(), fact));
        }
        return updated == null ? original : updated;
    }

    private static ComponentData.@Nullable Snapshot snapshot(@Nullable ComponentData data) {
        return data == null ? null : data.snapshot();
    }

    public void clear() {
        transferred.clear();
        occupied.clear();
        owner = null;
        previous = null;
    }

    private record Occupied(RecipeProcess process, long identity, int host, int slot) {
    }
}
