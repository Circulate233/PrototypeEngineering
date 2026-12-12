package com.circulation.prototype_eng.api.recipe.requirement;

/** Immutable, shared declaration. Unselected steps may run on the exclusive recipe lane. */
public final class RequirementThreading {
    public enum Step { PREPARE, COMPUTE, ACQUIRE, COMMIT, COMPLETE, ROLLBACK, CANCEL, CONTEXT }

    public static final RequirementThreading ASYNC = new RequirementThreading(0);
    public static final RequirementThreading OWNER = onOwner(Step.values());
    public static final RequirementThreading OWNER_EFFECTS = onOwner(Step.PREPARE, Step.ACQUIRE, Step.COMMIT,
        Step.COMPLETE, Step.ROLLBACK, Step.CANCEL, Step.CONTEXT);

    private final int mask;

    private RequirementThreading(int mask) {
        this.mask = mask;
    }

    public static RequirementThreading onOwner(Step... steps) {
        int mask = 0;
        for (var step : steps) mask |= 1 << step.ordinal();
        return mask == 0 ? ASYNC : new RequirementThreading(mask);
    }

    public boolean requiresOwner(Step step) {
        return (mask & (1 << step.ordinal())) != 0;
    }
}
