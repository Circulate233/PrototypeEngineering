package com.circulation.prototype_eng.api.research;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/**
 * Loading-thread registration, followed by one atomic validated publication for runtime readers.
 */
@SuppressWarnings("unused")
public final class ResearchRegistry {
    public static final ResearchRegistry INSTANCE = new ResearchRegistry();
    private final Object2ObjectLinkedOpenHashMap<ResourceLocation, ResearchDefinition> registrations = new Object2ObjectLinkedOpenHashMap<>();
    @Nullable
    private volatile Frozen frozen;

    /**
     * Visit stage boundaries rather than every level of a potentially unbounded research.
     */
    private static void validateSymmetricMutex(ResearchDefinition definition, ResearchLevelStage stage,
                                               ResearchDefinition counterpart, ResearchMutexRule rule) {
        if (stage.lastLevel() > counterpart.maxLevel()) {
            throw new IllegalArgumentException("Mutex research lacks matching level coverage: " + counterpart.id());
        }
        int cursor = stage.firstLevel();
        while (true) {
            var otherStage = counterpart.stageForLevel(cursor);
            boolean found = false;
            var elements2 = otherStage.mutexRules();
            for (int index2 = 0; index2 < elements2.size(); index2++) {
                var other = elements2.get(index2);
                if (other.researchId().equals(definition.id()) && other.minLevel() == rule.minLevel()) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new IllegalArgumentException("Research mutex must be symmetric with the same level: " + definition.id() + " and " + counterpart.id());
            }
            if (otherStage.lastLevel() >= stage.lastLevel()) {
                return;
            }
            cursor = Math.incrementExact(otherStage.lastLevel());
        }
    }

    /**
     * Kahn's traversal avoids recursive stack growth on long research dependency chains.
     */
    private static void validatePrerequisiteGraph(Object2IntOpenHashMap<ResourceLocation> remaining,
                                                  Object2ObjectOpenHashMap<ResourceLocation, ObjectArrayList<ResearchDefinition>> dependants,
                                                  ObjectArrayList<ResearchDefinition> ready, int size) {
        int visited = 0;
        while (visited < ready.size()) {
            var id = ready.get(visited++).id();
            var following = dependants.get(id);
            if (following == null) {
                continue;
            }
            for (int index = 0; index < following.size(); index++) {
                var dependant = following.get(index);
                if (remaining.addTo(dependant.id(), -1) == 1) {
                    ready.add(dependant);
                }
            }
        }
        if (visited != size) {
            throw new IllegalArgumentException("Research prerequisite graph contains a cycle");
        }
    }

    public ResearchDefinition register(ResearchDefinition definition) {
        if (frozen != null) {
            throw new IllegalStateException("Research registration has ended");
        }
        if (registrations.putIfAbsent(definition.id(), definition) != null) {
            throw new IllegalArgumentException("Duplicate research " + definition.id());
        }
        return definition;
    }

    public boolean isFrozen() {
        return frozen != null;
    }

    public void freeze() {
        if (frozen != null) {
            throw new IllegalStateException("Research registry already frozen");
        }
        var ordered = new ObjectArrayList<ResearchDefinition>(registrations.size());
        var remaining = new Object2IntOpenHashMap<ResourceLocation>(registrations.size());
        var dependants = new Object2ObjectOpenHashMap<ResourceLocation, ObjectArrayList<ResearchDefinition>>();
        var ready = new ObjectArrayList<ResearchDefinition>(registrations.size());
        for (var definition : registrations.values()) {
            ordered.add(definition);
            int prerequisiteCount = 0;
            var elements4 = definition.stages();
            for (int index4 = 0; index4 < elements4.size(); index4++) {
                var stage = elements4.get(index4);
                for (var prerequisite : stage.prerequisites().object2IntEntrySet()) {
                    validateReference(definition, prerequisite.getKey(), prerequisite.getIntValue(), "prerequisite");
                    var following = dependants.computeIfAbsent(prerequisite.getKey(), _ -> new ObjectArrayList<>(1));
                    // A prerequisite used by several stages contributes one edge.
                    if (following.isEmpty() || following.getLast() != definition) {
                        following.add(definition);
                        prerequisiteCount++;
                    }
                }
                var elements3 = stage.mutexRules();
                for (int index3 = 0; index3 < elements3.size(); index3++) {
                    var mutex = elements3.get(index3);
                    var counterpart = validateReference(definition, mutex.researchId(), mutex.minLevel(), "mutex");
                    validateSymmetricMutex(definition, stage, counterpart, mutex);
                }
            }
            if (prerequisiteCount == 0) ready.add(definition);
            else remaining.put(definition.id(), prerequisiteCount);
        }
        validatePrerequisiteGraph(remaining, dependants, ready, ordered.size());
        var orderedById = new ObjectArrayList<>(ordered);
        orderedById.sort(Comparator.comparing(ResearchDefinition::id));
        frozen = new Frozen(registrations, ordered, orderedById, ready);
    }

    public ResearchDefinition require(ResourceLocation id) {
        var definition = requireFrozen().byId.get(id);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown research " + id);
        }
        return definition;
    }

    public ObjectList<ResearchDefinition> all() {
        return requireFrozen().ordered;
    }

    /**
     * Stable GUI order is prepared once at definition freeze, independently of registration order.
     */
    public ObjectList<ResearchDefinition> sortedById() {
        return requireFrozen().orderedById;
    }

    /** Read-only order with all prerequisites of every stage preceding each dependent. */
    public ObjectList<ResearchDefinition> prerequisiteOrder() {
        return requireFrozen().prerequisiteOrder;
    }

    private ResearchDefinition validateReference(ResearchDefinition owner, ResourceLocation id, int level, String kind) {
        if (owner.id().equals(id)) {
            throw new IllegalArgumentException("Research cannot " + kind + " itself: " + id);
        }
        var target = registrations.get(id);
        if (target == null || level > target.maxLevel()) {
            throw new IllegalArgumentException("Missing or out-of-range research " + kind + " " + id + " for " + owner.id());
        }
        return target;
    }

    private Frozen requireFrozen() {
        var current = frozen;
        if (current == null) {
            throw new IllegalStateException("Research registry is not ready");
        }
        return current;
    }

    private record Frozen(Object2ObjectLinkedOpenHashMap<ResourceLocation, ResearchDefinition> byId,
                          ObjectList<ResearchDefinition> ordered,
                          ObjectList<ResearchDefinition> orderedById,
                          ObjectList<ResearchDefinition> prerequisiteOrder) {
    }
}
