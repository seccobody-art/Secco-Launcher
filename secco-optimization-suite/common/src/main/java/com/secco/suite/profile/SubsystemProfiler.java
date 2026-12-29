package com.secco.suite.profile;

import java.util.Arrays;

/**
 * Low-overhead subsystem profiler. Fixed-size ring buffers; no allocation on the record path.
 * Disabled by default. Safe to call from any thread; record() is a no-op when disabled.
 */
public final class SubsystemProfiler {
    public enum Subsystem {
        ENTITY, BLOCK_ENTITY, PARTICLE, SOUND, PATHFINDING, WORLD, CHUNK
    }

    private static final int CAPACITY = 4096;
    private static final SubsystemProfiler INSTANCE = new SubsystemProfiler();

    // Stage 22: one static volatile flag so the Mixin hook guard is a single volatile read.
    private static volatile boolean enabled = false;
    private final Object lock = new Object();
    private final long[][] buffers = new long[Subsystem.values().length][CAPACITY];
    private final int[] writeIndex = new int[Subsystem.values().length];
    private final long[] count = new long[Subsystem.values().length];
    private final long[] sum = new long[Subsystem.values().length];
    private final long[] max = new long[Subsystem.values().length];

    private SubsystemProfiler() {
    }

    public static SubsystemProfiler get() {
        return INSTANCE;
    }

    public static boolean isActive() {
        return enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean value) {
        enabled = value;
    }

    public void record(Subsystem subsystem, long durationNs) {
        if (!enabled || durationNs < 0L) {
            return;
        }
        int i = subsystem.ordinal();
        synchronized (lock) {
            long[] buf = buffers[i];
            int w = writeIndex[i];
            buf[w] = durationNs;
            writeIndex[i] = (w + 1) % CAPACITY;
            count[i]++;
            sum[i] += durationNs;
            if (durationNs > max[i]) {
                max[i] = durationNs;
            }
        }
    }

    public Snapshot snapshot(Subsystem subsystem) {
        int i = subsystem.ordinal();
        synchronized (lock) {
            int c = (int) Math.min(count[i], CAPACITY);
            long[] copy = new long[c];
            int w = writeIndex[i];
            // oldest first
            int start = (count[i] >= CAPACITY) ? w : 0;
            for (int k = 0; k < c; k++) {
                copy[k] = buffers[i][(start + k) % CAPACITY];
            }
            Arrays.sort(copy);
            double avgMs = count[i] > 0L ? (sum[i] / (double) count[i]) / 1000000.0 : 0.0;
            return new Snapshot(subsystem.name(), count[i], sum[i], avgMs,
                    percentileMs(copy, c, 0.50), percentileMs(copy, c, 0.95),
                    percentileMs(copy, c, 0.99), max[i] / 1000000.0);
        }
    }

    public void reset() {
        synchronized (lock) {
            for (int i = 0; i < buffers.length; i++) {
                writeIndex[i] = 0;
                count[i] = 0L;
                sum[i] = 0L;
                max[i] = 0L;
                Arrays.fill(buffers[i], 0L);
            }
        }
    }

    private static double percentileMs(long[] sortedAscending, int count, double percentile) {
        if (count <= 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(percentile * count) - 1;
        if (index < 0) {
            index = 0;
        }
        if (index >= count) {
            index = count - 1;
        }
        return sortedAscending[index] / 1000000.0;
    }

    public static final class Snapshot {
        private final String name;
        private final long count;
        private final long totalNs;
        private final double avgMs;
        private final double p50Ms;
        private final double p95Ms;
        private final double p99Ms;
        private final double maxMs;

        Snapshot(String name, long count, long totalNs, double avgMs, double p50Ms,
                 double p95Ms, double p99Ms, double maxMs) {
            this.name = name;
            this.count = count;
            this.totalNs = totalNs;
            this.avgMs = avgMs;
            this.p50Ms = p50Ms;
            this.p95Ms = p95Ms;
            this.p99Ms = p99Ms;
            this.maxMs = maxMs;
        }

        public String getName() {
            return name;
        }

        public long getCount() {
            return count;
        }

        public long getTotalNs() {
            return totalNs;
        }

        public double getAvgMs() {
            return avgMs;
        }

        public double getP50Ms() {
            return p50Ms;
        }

        public double getP95Ms() {
            return p95Ms;
        }

        public double getP99Ms() {
            return p99Ms;
        }

        public double getMaxMs() {
            return maxMs;
        }

        @Override
        public String toString() {
            return name + " count=" + count + " avg_ms=" + avgMs
                    + " p50_ms=" + p50Ms + " p95_ms=" + p95Ms
                    + " p99_ms=" + p99Ms + " max_ms=" + maxMs;
        }
    }
}