package com.secco.suite.bench;

import com.secco.suite.bench.ParticleTickModel.Sheet;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/**
 * JVM harness benchmark: vanilla-equivalent ParticleManager.tick() model vs the proposed
 * emitter scratch-list reuse. It measures thread-allocated bytes, tick duration percentiles,
 * CPU time and GC deltas. It does NOT measure Minecraft frametime or Android performance.
 *
 * Run from the test classpath with e.g.:
 *   java -Xms64m -Xmx64m -cp ... com.secco.suite.bench.ParticleTickBenchmark 50000 200000
 */
public final class ParticleTickBenchmark {
    private static final int SCENARIO_PARTICLES_ONLY = 0;
    private static final int SCENARIO_EMITTERS_ACTIVE = 1;
    private static final int SCENARIO_EMITTERS_WITH_DEATHS = 2;

    private ParticleTickBenchmark() {
    }

    public static void main(String[] args) {
        int warmup = args.length > 0 ? Integer.parseInt(args[0]) : 20_000;
        int ticks = args.length > 1 ? Integer.parseInt(args[1]) : 200_000;
        System.out.println("Stage 12 ParticleManager.tick harness benchmark");
        System.out.println("java=" + System.getProperty("java.version")
                + " maxHeap=" + Runtime.getRuntime().maxMemory()
                + " warmup=" + warmup + " ticks=" + ticks);
        System.out.println("NOTE: JVM model only; not Minecraft frametime, not Android, not runtime mixin proof.");
        System.out.println();
        for (int scenario = 0; scenario < 3; scenario++) {
            String name = scenarioName(scenario);
            System.out.println("Scenario: " + name);
            Result baseline = measure(false, scenario, warmup, ticks);
            Result proposed = measure(true, scenario, warmup, ticks);
            System.out.println("  vanilla : " + baseline);
            System.out.println("  proposed: " + proposed);
            System.out.println(String.format(Locale.ROOT,
                    "  delta   : alloc=%.2f B/tick (%.2f%%), p99=%.4f ms",
                    proposed.allocatedBytesPerTick - baseline.allocatedBytesPerTick,
                    baseline.allocatedBytesPerTick == 0.0 ? 0.0
                            : 100.0 * (proposed.allocatedBytesPerTick - baseline.allocatedBytesPerTick)
                            / baseline.allocatedBytesPerTick,
                    proposed.p99Ms - baseline.p99Ms));
            System.out.println();
        }
    }

    private static String scenarioName(int scenario) {
        switch (scenario) {
            case SCENARIO_PARTICLES_ONLY:
                return "particles_only (5 sheets x 100 particles, 0 emitters)";
            case SCENARIO_EMITTERS_ACTIVE:
                return "emitters_active (5 sheets x 100 particles, 8 alive emitters)";
            case SCENARIO_EMITTERS_WITH_DEATHS:
                return "emitters_with_deaths (5 sheets x 100 particles, 7 alive + 1 dying emitter per tick)";
            default:
                return "unknown";
        }
    }

    private static ParticleTickModel createModel(boolean reuse, int scenario) {
        ParticleTickModel model = new ParticleTickModel(reuse, false);
        for (Sheet sheet : Sheet.values()) {
            for (int i = 0; i < 100; i++) {
                model.spawn(sheet, 1_000_000_000);
            }
        }
        if (scenario == SCENARIO_EMITTERS_ACTIVE) {
            for (int i = 0; i < 8; i++) {
                model.addEmitter(1_000_000_000, 0, Sheet.CUSTOM, 1, false);
            }
        } else if (scenario == SCENARIO_EMITTERS_WITH_DEATHS) {
            for (int i = 0; i < 7; i++) {
                model.addEmitter(1_000_000_000, 0, Sheet.CUSTOM, 1, false);
            }
        }
        return model;
    }

    private static void prepareTick(ParticleTickModel model, int scenario, ParticleTickModel.FakeEmitter dying) {
        if (scenario == SCENARIO_EMITTERS_WITH_DEATHS) {
            model.requeueEmitter(dying, 1);
        }
    }

    private static Result measure(boolean reuse, int scenario, int warmup, int ticks) {
        ParticleTickModel model = createModel(reuse, scenario);
        ParticleTickModel.FakeEmitter dying = scenario == SCENARIO_EMITTERS_WITH_DEATHS
                ? model.createEmitter(1, 0, Sheet.CUSTOM, 1, false) : null;
        for (int i = 0; i < warmup; i++) {
            prepareTick(model, scenario, dying);
            model.tick();
        }

        // Timing pass.
        long[] samples = new long[ticks];
        long cpuBefore = processCpuTimeNs();
        long wallStart = System.nanoTime();
        for (int i = 0; i < ticks; i++) {
            prepareTick(model, scenario, dying);
            long start = System.nanoTime();
            model.tick();
            samples[i] = System.nanoTime() - start;
        }
        long wallNs = System.nanoTime() - wallStart;
        long cpuAfter = processCpuTimeNs();

        // Allocation pass (separate from timing to avoid mixing MXBean overhead into percentiles).
        ParticleTickModel allocModel = createModel(reuse, scenario);
        ParticleTickModel.FakeEmitter allocDying = scenario == SCENARIO_EMITTERS_WITH_DEATHS
                ? allocModel.createEmitter(1, 0, Sheet.CUSTOM, 1, false) : null;
        for (int i = 0; i < warmup / 2; i++) {
            prepareTick(allocModel, scenario, allocDying);
            allocModel.tick();
        }
        long allocStartGc = gcCollectionCount();
        long allocStartGcTime = gcCollectionTime();
        long allocBefore = threadAllocatedBytes();
        for (int i = 0; i < ticks; i++) {
            prepareTick(allocModel, scenario, allocDying);
            allocModel.tick();
        }
        long allocAfter = threadAllocatedBytes();
        allocGcCollections = gcCollectionCount() - allocStartGc;
        allocGcTimeMs = gcCollectionTime() - allocStartGcTime;
        long allocTotal = allocBefore >= 0L && allocAfter >= 0L ? allocAfter - allocBefore : -1L;

        long[] sorted = samples.clone();
        Arrays.sort(sorted);
        long checksum = model.tickedParticleCount + model.tickedEmitterCount + allocModel.tickedParticleCount;
        return new Result(allocTotal, (double) allocTotal / ticks, ticks,
                percentileMs(sorted, 0.50), percentileMs(sorted, 0.95), percentileMs(sorted, 0.99),
                sorted[sorted.length - 1] / 1_000_000.0, wallNs / 1_000_000.0,
                cpuAfter >= 0L && cpuBefore >= 0L ? (cpuAfter - cpuBefore) / 1_000_000.0 : -1.0,
                allocGcCollections, allocGcTimeMs, checksum);
    }

    private static long allocGcCollections;
    private static long allocGcTimeMs;

    private static long gcCollectionCount() {
        long total = 0L;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long count = bean.getCollectionCount();
            if (count > 0L) {
                total += count;
            }
        }
        return total;
    }

    private static long gcCollectionTime() {
        long total = 0L;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long time = bean.getCollectionTime();
            if (time > 0L) {
                total += time;
            }
        }
        return total;
    }

    private static long processCpuTimeNs() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean) {
            return ((com.sun.management.OperatingSystemMXBean) bean).getProcessCpuTime();
        }
        return -1L;
    }

    private static long threadAllocatedBytes() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (bean instanceof com.sun.management.ThreadMXBean) {
            com.sun.management.ThreadMXBean sunBean = (com.sun.management.ThreadMXBean) bean;
            if (sunBean.isThreadAllocatedMemorySupported()) {
                long bytes = sunBean.getThreadAllocatedBytes(Thread.currentThread().getId());
                if (bytes >= 0L) {
                    return bytes;
                }
            }
        }
        return -1L;
    }

    private static double percentileMs(long[] sortedAscendingNs, double percentile) {
        if (sortedAscendingNs.length == 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(percentile * sortedAscendingNs.length) - 1;
        if (index < 0) {
            index = 0;
        }
        if (index >= sortedAscendingNs.length) {
            index = sortedAscendingNs.length - 1;
        }
        return sortedAscendingNs[index] / 1_000_000.0;
    }

    private static final class Result {
        final long totalAllocatedBytes;
        final double allocatedBytesPerTick;
        final int ticks;
        final double p50Ms;
        final double p95Ms;
        final double p99Ms;
        final double maxMs;
        final double wallMs;
        final double cpuMs;
        final long gcCollections;
        final long gcTimeMs;
        final long checksum;

        Result(long totalAllocatedBytes, double allocatedBytesPerTick, int ticks,
               double p50Ms, double p95Ms, double p99Ms, double maxMs, double wallMs,
               double cpuMs, long gcCollections, long gcTimeMs, long checksum) {
            this.totalAllocatedBytes = totalAllocatedBytes;
            this.allocatedBytesPerTick = allocatedBytesPerTick;
            this.ticks = ticks;
            this.p50Ms = p50Ms;
            this.p95Ms = p95Ms;
            this.p99Ms = p99Ms;
            this.maxMs = maxMs;
            this.wallMs = wallMs;
            this.cpuMs = cpuMs;
            this.gcCollections = gcCollections;
            this.gcTimeMs = gcTimeMs;
            this.checksum = checksum;
        }

        @Override
        public String toString() {
            String alloc = totalAllocatedBytes < 0L ? "unsupported"
                    : String.format(Locale.ROOT, "%.2f B/tick total=%.1f KB", allocatedBytesPerTick,
                    totalAllocatedBytes / 1024.0);
            return String.format(Locale.ROOT,
                    "alloc=%s tick_avg=%.4f ms p50=%.4f ms p95=%.4f ms p99=%.4f ms max=%.4f ms"
                            + " wall=%.1f ms cpu=%.1f ms gc=%d/%.0f ms checksum=%d",
                    alloc, (wallMs / ticks), p50Ms, p95Ms, p99Ms, maxMs, wallMs, cpuMs,
                    gcCollections, (double) gcTimeMs, checksum);
        }
    }
}
