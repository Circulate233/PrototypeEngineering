package com.circulation.prototype_eng.research;

import com.circulation.prototype_eng.api.network.resource.NetworkResourceType;
import com.circulation.prototype_eng.api.research.PlayerResearchState;
import com.circulation.prototype_eng.api.research.ResearchDefinition;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import com.circulation.prototype_eng.api.research.ResearchStartContext;
import com.circulation.prototype_eng.api.research.TeamResearchView;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import net.minecraft.util.ResourceLocation;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ResearchEligibility {
    private final ResearchRegistry registry;

    public ResearchEligibility(ResearchRegistry registry) {
        this.registry = registry;
        if (!registry.isFrozen()) {
            throw new IllegalStateException("Research eligibility requires a frozen registry");
        }
    }

    private static void requireTeamId(String teamId) {
        if (teamId.isBlank() || !teamId.equals(teamId.trim())) {
            throw new IllegalArgumentException("Research team id must be canonical non-blank text");
        }
    }

    /**
     * Current members contribute their personal maximum; old direct levels remain readable for
     * saved worlds and unfinished legacy transactions. Blacklists and prerequisites filter the view. Conditions run for each structurally eligible target.
     * Resources and membership must be captured by the server owner before calling this method.
     * Supplied membership sets and blacklists remain borrowed read-only while any view retains them.
     */
    public TeamResearchView calculate(String teamId, Collection<UUID> currentMembers,
                                      Map<UUID, PlayerResearchState> playerStates,
                                      Object2IntMap<ResourceLocation> teamOwnedResearch, int networkCenterLevel,
                                      Set<ResourceLocation> blacklistedResearchIds,
                                      Reference2DoubleMap<NetworkResourceType> availableResources) {
        requireTeamId(teamId);
        if (networkCenterLevel < 0) {
            throw new IllegalArgumentException("Negative network center level");
        }
        var structuralView = calculateStructuralValidated(teamId, currentMembers, playerStates, teamOwnedResearch, blacklistedResearchIds);
        var startable = new Object2IntOpenHashMap<ResourceLocation>();
        var elements3 = registry.all();
        for (int index3 = 0; index3 < elements3.size(); index3++) {
            var definition = elements3.get(index3);
            int completed = structuralView.completedLevel(definition.id());
            if (completed >= definition.maxLevel()) {
                continue;
            }
            int target = completed + 1;
            if (structurallyEligible(structuralView, definition.id(), target)
                && definition.startCondition().canStart(new ResearchStartContext(definition.id(), target, null,
                teamId, structuralView.sharedLevels(), availableResources, networkCenterLevel))) {
                startable.put(definition.id(), target);
            }
        }
        return new TeamResearchView(registry, teamId, structuralView.members(), structuralView.sharedLevels(),
            startable, structuralView.blacklistedResearchIds());
    }

    /**
     * Captures source levels and structural rules for server admission and queue retention without running start conditions.
     */
    public TeamResearchView calculateStructural(String teamId, Collection<UUID> currentMembers,
                                                Map<UUID, PlayerResearchState> playerStates,
                                                Object2IntMap<ResourceLocation> teamOwnedResearch,
                                                Set<ResourceLocation> blacklistedResearchIds) {
        requireTeamId(teamId);
        return calculateStructuralValidated(teamId, currentMembers, playerStates, teamOwnedResearch, blacklistedResearchIds);
    }

    private TeamResearchView calculateStructuralValidated(String teamId, Collection<UUID> currentMembers,
                                                          Map<UUID, PlayerResearchState> playerStates,
                                                          Object2IntMap<ResourceLocation> teamOwnedResearch,
                                                          Set<ResourceLocation> blacklistedResearchIds) {
        var members = currentMembers instanceof Set<UUID> set ? set : new ObjectOpenHashSet<>(currentMembers);
        var raw = teamOwnedResearch;
        for (var member : members) raw = mergeLevels(teamOwnedResearch, raw, playerStates.get(member).completedLevelsSnapshot());
        return effectiveLevels(teamId, members, raw, blacklistedResearchIds);
    }

    /** Reads only the immutable player snapshots already held by the current projection. */
    public TeamResearchView calculateFromSnapshots(String teamId, Set<UUID> members,
                                                   List<PlayerResearchState.Snapshot> snapshots,
                                                   Object2IntMap<ResourceLocation> teamOwnedResearch,
                                                   Set<ResourceLocation> blacklist) {
        requireTeamId(teamId);
        var raw = teamOwnedResearch;
        for (int i = 0; i < snapshots.size(); i++) {
            var snapshot = snapshots.get(i);
            if (members.contains(snapshot.playerUuid())) raw = mergeLevels(teamOwnedResearch, raw, snapshot.completedLevels());
        }
        return effectiveLevels(teamId, members, raw, blacklist);
    }

    // Only copy the borrowed team snapshot when a member raises a level.
    private static Object2IntMap<ResourceLocation> mergeLevels(Object2IntMap<ResourceLocation> team, Object2IntMap<ResourceLocation> raw,
                                                               Object2IntMap<ResourceLocation> levels) {
        if (levels.isEmpty()) return raw;
        if (raw.isEmpty()) return new Object2IntOpenHashMap<>(levels);
        for (var entries = Object2IntMaps.fastIterator(levels); entries.hasNext(); ) {
            var entry = entries.next();
            if (entry.getIntValue() <= raw.getOrDefault(entry.getKey(), 0)) continue;
            if (raw == team) raw = new Object2IntOpenHashMap<>(team);
            raw.put(entry.getKey(), entry.getIntValue());
        }
        return raw;
    }

    private TeamResearchView effectiveLevels(String teamId, Set<UUID> members, Object2IntMap<ResourceLocation> raw,
                                             Set<ResourceLocation> blacklistedResearchIds) {
        if (raw.isEmpty())
            return new TeamResearchView(registry, teamId, members, Object2IntMaps.emptyMap(), Object2IntMaps.emptyMap(), blacklistedResearchIds);
        var effective = new Object2IntOpenHashMap<ResourceLocation>(raw.size());
        var order = registry.prerequisiteOrder();
        for (int index = 0; index < order.size(); index++) {
            var definition = order.get(index);
            var id = definition.id();
            int candidate = raw.getOrDefault(id, 0);
            if (candidate == 0 || definition.specialOnly() || blacklistedResearchIds.contains(id)) continue;
            int level = resolveEffective(definition, candidate, effective);
            if (level > 0) effective.put(id, level);
        }
        return new TeamResearchView(registry, teamId, members, effective, Object2IntMaps.emptyMap(), blacklistedResearchIds);
    }

    /**
     * Rechecks a real player start with the captured membership and supplied current context. The
     * team-wide candidate cache is never used as permission, nor substituted for the player predicate.
     */
    public boolean canStart(TeamResearchView view, ResourceLocation researchId, int targetLevel, UUID requestedBy,
                            Reference2DoubleMap<NetworkResourceType> availableResources, int networkCenterLevel) {
        requireView(view);
        if (!view.members().contains(requestedBy)) {
            throw new IllegalArgumentException("Research requester is not a captured member of team " + view.teamId());
        }
        if (networkCenterLevel < 0) {
            throw new IllegalArgumentException("Negative network center level");
        }
        if (!structurallyEligible(view, researchId, targetLevel)) {
            return false;
        }
        var definition = registry.require(researchId);
        return definition.startCondition().canStart(new ResearchStartContext(researchId, targetLevel, requestedBy,
            view.teamId(), view.sharedLevels(), availableResources, networkCenterLevel));
    }

    /**
     * Existing queue retention checks rules only; an admission condition is not a continuation gate.
     */
    public boolean structurallyEligible(TeamResearchView view, ResourceLocation researchId, int targetLevel) {
        requireView(view);
        var definition = registry.require(researchId);
        int completed = view.completedLevel(researchId);
        if (targetLevel < 1 || targetLevel > definition.maxLevel() || completed >= definition.maxLevel()
            || targetLevel != completed + 1 || definition.specialOnly() || view.blacklistedResearchIds().contains(researchId)) {
            return false;
        }
        var stage = definition.stageForLevel(targetLevel);
        for (var entry : stage.prerequisites().object2IntEntrySet()) {
            if (view.completedLevel(entry.getKey()) < entry.getIntValue()) {
                return false;
            }
        }
        var elements2 = stage.mutexRules();
        for (int index2 = 0; index2 < elements2.size(); index2++) {
            var rule = elements2.get(index2);
            if (view.completedLevel(rule.researchId()) >= rule.minLevel()) {
                return false;
            }
        }
        return true;
    }

    private static int resolveEffective(ResearchDefinition definition, int candidate, Object2IntMap<ResourceLocation> effective) {
        stages:
        while (candidate > 0) {
            var stage = definition.stageForLevel(candidate);
            for (var prerequisite : stage.prerequisites().object2IntEntrySet()) {
                if (effective.getInt(prerequisite.getKey()) < prerequisite.getIntValue()) {
                    candidate = stage.firstLevel() - 1;
                    continue stages;
                }
            }
            return candidate;
        }
        return 0;
    }

    private void requireView(TeamResearchView view) {
        if (view.registry() != registry) {
            throw new IllegalArgumentException("Research view belongs to another definition registry");
        }
    }

}
