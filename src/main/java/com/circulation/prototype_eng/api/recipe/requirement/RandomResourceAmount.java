package com.circulation.prototype_eng.api.recipe.requirement;

import ae2.api.stacks.AEKey;

import java.util.Objects;
import java.util.random.RandomGenerator;

public record RandomResourceAmount(AEKey key, long minimum, long maximum, boolean input) {
    public RandomResourceAmount {
        Objects.requireNonNull(key);
        if (minimum < 0 || maximum < minimum)
            throw new IllegalArgumentException("Invalid inclusive resource amount range");
    }

    public long sample(RandomGenerator random, int parallelism) {
        if (parallelism < 1) throw new IllegalArgumentException("Invalid parallelism");
        if (minimum == maximum) return Math.multiplyExact(minimum, parallelism);
        long total = 0;
        for (int i = 0; i < parallelism; i++) {
            long roll = maximum < Long.MAX_VALUE ? random.nextLong(minimum, maximum + 1)
                : minimum == 0 ? random.nextLong() & Long.MAX_VALUE : random.nextLong(minimum - 1, maximum) + 1;
            total = Math.addExact(total, roll);
        }
        return total;
    }
}
