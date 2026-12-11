package com.circulation.prototype_eng.api.machine;

/**
 * Elapsed callback time. Each mean covers the last 32 completed samples, including failures.
 */
public final class MachineTiming {
    public final Samples callbacks = new Samples();
    public final Samples searches = new Samples();

    public static final class Samples {
        private final long[] window = new long[32];
        private int size;
        private int next;
        private long sum;

        public synchronized void recordSince(long startNanos) {
            long elapsed = System.nanoTime() - startNanos;
            sum += elapsed - window[next];
            window[next] = elapsed;
            next = (next + 1) % window.length;
            if (size < window.length) size++;
        }

        public synchronized double meanMicros() {
            return size == 0 ? 0 : (double) sum / size / 1000;
        }
    }
}
