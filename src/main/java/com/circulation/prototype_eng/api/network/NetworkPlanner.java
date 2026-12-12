package com.circulation.prototype_eng.api.network;

import com.circulation.prototype_eng.api.network.resource.NetworkResourceModifier;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceType;
import com.circulation.prototype_eng.api.team.OwnerTeamResolution;
import com.circulation.prototype_eng.api.team.OwnerTeamResolver;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMaps;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMaps;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;

import java.util.List;
import java.util.UUID;

/**
 * PN selection and contribution rules, with owner capture separated from detached planning.
 */
public final class NetworkPlanner {
    private NetworkPlanner() {
    }

    /**
     * Invoke on the server owner thread after capturing current unique runtimes and active participants.
     * Each owner is resolved once. A provider failure aborts the whole batch; never reuse an older permit.
     * Both lists are borrowed immutable inputs: keep their contents unchanged while the returned Inputs
     * is retained or used by a planner, including across worker execution.
     * Device and participant IDs must be unique; contributions must belong to this epoch.
     * The resolver must return consistent owner/team membership for the batch.
     */
    public static Inputs capture(long epoch, List<NetworkDeviceSnapshot> devices,
                                 List<NetworkContribution> contributions, OwnerTeamResolver resolver) {
        if (devices.isEmpty() && contributions.isEmpty())
            return new Inputs(epoch, devices, contributions, Object2ObjectMaps.emptyMap());
        var resolved = new Object2ObjectOpenHashMap<UUID, OwnerTeamResolution>(1);
        for (int index1 = 0; index1 < devices.size(); index1++) {
            var device = devices.get(index1);
            var ownerId = device.identity().ownerId();
            if (!resolved.containsKey(ownerId)) resolved.put(ownerId, resolver.resolve(ownerId));
        }
        for (int index6 = 0; index6 < contributions.size(); index6++) {
            var contribution = contributions.get(index6);
            var ownerId = contribution.ownerId();
            if (!resolved.containsKey(ownerId)) resolved.put(ownerId, resolver.resolve(ownerId));
        }
        return new Inputs(epoch, devices, contributions, resolved);
    }

    /**
     * Only immutable captures are read here; this method may run on a worker.
     */
    public static NetworkPlan plan(Inputs inputs) {
        var deviceCount = inputs.devices.size();
        if (deviceCount == 0)
            return new NetworkPlan(inputs.epoch, Object2ObjectMaps.emptyMap(), Object2ObjectMaps.emptyMap(), Object2ObjectMaps.emptyMap());
        var states = new Object2ObjectLinkedOpenHashMap<UUID, NetworkWorkState>(deviceCount);
        var teamIds = new Object2ObjectLinkedOpenHashMap<UUID, String>(deviceCount);
        var groups = new Object2ObjectLinkedOpenHashMap<String, TeamInputs>(1);
        for (int index8 = 0; index8 < inputs.devices.size(); index8++) {
            var device = inputs.devices.get(index8);
            var owner = inputs.owners.get(device.identity().ownerId());
            if (!owner.accepted()) {
                states.put(device.identity().machineId(), NetworkWorkState.OWNER_TEAM_REJECTED);
            } else {
                teamIds.put(device.identity().machineId(), owner.teamId());
                groups.computeIfAbsent(owner.teamId(), _ -> new TeamInputs()).add(device);
            }
        }
        for (int index = 0; index < inputs.contributions.size(); index++) {
            var contribution = inputs.contributions.get(index);
            var owner = inputs.owners.get(contribution.ownerId());
            if (!owner.accepted()) continue;
            var group = groups.get(owner.teamId());
            if (group != null && group.center != null) group.contributions.add(contribution);
        }
        var selections = new Object2ObjectLinkedOpenHashMap<String, NetworkPlan.Team>(groups.size());
        for (var it = groups.object2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
            var entry = it.next();
            var group = entry.getValue();
            var devices = group.devices;
            var center = group.center;
            if (center == null) {
                for (int index = 0; index < devices.size(); index++) {
                    var device = devices.get(index);
                    states.put(device.identity().machineId(), device.formed() ? NetworkWorkState.NO_ACTIVE_CENTER : NetworkWorkState.UNFORMED);
                }
                continue;
            }
            NetworkDeviceSnapshot dataCenter = null;
            for (int index3 = 0; index3 < devices.size(); index3++) {
                var device = devices.get(index3);
                if (device.formed() && device.role() == NetworkDeviceRole.DATA_CENTER && device.level() <= center.level()
                    && (dataCenter == null || outranksDataCenter(device, dataCenter))) {
                    dataCenter = device;
                }
            }
            var totals = new Reference2DoubleOpenHashMap<NetworkResourceType>(center.resourcesPerTick().size());
            accumulate(totals, center.resourcesPerTick());
            long concurrency = center.concurrencyPerTick();
            for (int index5 = 0; index5 < devices.size(); index5++) {
                var device = devices.get(index5);
                NetworkWorkState state;
                if (!device.formed()) {
                    state = NetworkWorkState.UNFORMED;
                } else if (device.level() > center.level() && device.role() != NetworkDeviceRole.NETWORK_CENTER) {
                    state = NetworkWorkState.CENTER_LEVEL_INSUFFICIENT;
                } else if (device.role() == NetworkDeviceRole.NETWORK_CENTER) {
                    state = device == center ? NetworkWorkState.ACTIVE_CENTER : NetworkWorkState.SAME_TYPE_CONFLICT;
                } else if (device.role() == NetworkDeviceRole.DATA_CENTER) {
                    state = device == dataCenter ? NetworkWorkState.ACTIVE_DATA_CENTER : NetworkWorkState.SAME_TYPE_CONFLICT;
                } else {
                    state = NetworkWorkState.ACTIVE_DEVICE;
                }
                states.put(device.identity().machineId(), state);
                if (state == NetworkWorkState.ACTIVE_DEVICE || state == NetworkWorkState.ACTIVE_DATA_CENTER) {
                    accumulate(totals, device.resourcesPerTick());
                    concurrency = Math.addExact(concurrency, device.concurrencyPerTick());
                }
            }
            for (int index = 0; index < group.contributions.size(); index++) {
                var contribution = group.contributions.get(index);
                accumulate(totals, contribution.resourcesPerTick());
                concurrency = Math.addExact(concurrency, contribution.concurrencyPerTick());
            }
            var produced = center.resourceModifier().apply(totals);
            if (produced != totals) produced.reference2DoubleEntrySet().removeIf(resource -> resource.getKey().internal());
            selections.put(entry.getKey(), new NetworkPlan.Team(center.identity().machineId(), center.level(),
                dataCenter == null ? null : dataCenter.identity().machineId(), concurrency, produced,
                dataCenter == null ? null : dataCenter.dataCenterResearch()));
        }
        return new NetworkPlan(inputs.epoch, states, teamIds, selections);
    }

    private static boolean outranksDataCenter(NetworkDeviceSnapshot candidate, NetworkDeviceSnapshot retained) {
        if (candidate.level() != retained.level()) {
            return candidate.level() > retained.level();
        }
        if (candidate.storedResearchCount() != retained.storedResearchCount()) {
            return candidate.storedResearchCount() > retained.storedResearchCount();
        }
        return candidate.identity().machineId().compareTo(retained.identity().machineId()) < 0;
    }

    private static final class TeamInputs {
        private final ObjectArrayList<NetworkDeviceSnapshot> devices = new ObjectArrayList<>();
        private final ObjectArrayList<NetworkContribution> contributions = new ObjectArrayList<>();
        private NetworkDeviceSnapshot center;

        private void add(NetworkDeviceSnapshot device) {
            devices.add(device);
            if (device.formed() && device.role() == NetworkDeviceRole.NETWORK_CENTER && (center == null
                || device.level() > center.level() || device.level() == center.level()
                && device.identity().machineId().compareTo(center.identity().machineId()) < 0)) {
                center = device;
            }
        }
    }

    private static void accumulate(Reference2DoubleOpenHashMap<NetworkResourceType> totals, Reference2DoubleMap<NetworkResourceType> contribution) {
        if (contribution.isEmpty()) return;
        for (var it = Reference2DoubleMaps.fastIterator(contribution); it.hasNext(); ) {
            var entry = it.next();
            if (entry.getKey().internal()) continue;
            double amount = entry.getDoubleValue();
            NetworkResourceModifier.sum(amount, totals.getDouble(entry.getKey()));
            totals.addTo(entry.getKey(), amount);
        }
    }

    /**
     * Frozen batch, constructible only through validated owner-thread capture.
     */
    public static final class Inputs {
        private final long epoch;
        private final List<NetworkDeviceSnapshot> devices;
        private final List<NetworkContribution> contributions;
        private final Object2ObjectMap<UUID, OwnerTeamResolution> owners;

        private Inputs(long epoch, List<NetworkDeviceSnapshot> devices, List<NetworkContribution> contributions,
                       Object2ObjectMap<UUID, OwnerTeamResolution> owners) {
            this.epoch = epoch;
            this.devices = devices;
            this.contributions = contributions;
            this.owners = owners;
        }

        OwnerTeamResolution owner(UUID ownerId) {
            return owners.get(ownerId);
        }

        Inputs withDevices(List<NetworkDeviceSnapshot> devices) {
            return new Inputs(epoch, devices, contributions, owners);
        }
    }
}
