package com.secco.suite.module;

import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.core.ThrottleFlags;

/**
 * Memory Optimization Module.
 *
 * Samples heap usage on a coarse, fixed cadence without allocating on the hot path and detects
 * memory pressure so diagnostics can back off. It does not change JVM heap settings, GC tuning,
 * chunk data or game mechanics. Bounded, fixed-size buffers only.
 */
public final class MemoryOptimizationModule implements SeccoModule {
    private static final int SAMPLE_SIZE = 64;
    private static final long SAMPLE_INTERVAL_TICKS = 20L; // ~1 s at 20 TPS
    private static final double PRESSURE_THRESHOLD = 0.85D;

    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("memory", "Secco Memory Optimization", "0.1.0", ModuleKind.OPTIMIZATION)
            .defaultEnabled(true)
            .conflicts("modernfix", "ferritecore")
            .build();

    private SuiteContext context;
    private final long[] heapUsedSamples = new long[SAMPLE_SIZE];
    private int sampleCount;
    private int sampleWrite;
    private long tickCount;
    private long lastSampleTick;
    private volatile long lastHeapUsed;
    private volatile long lastHeapMax;
    private volatile long pressureCount;
    private volatile boolean pressure;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public synchronized void onEnable(SuiteContext context) {
        this.context = context;
        sampleCount = 0;
        sampleWrite = 0;
        tickCount = 0L;
        lastSampleTick = 0L;
        pressureCount = 0L;
        pressure = false;
        for (int i = 0; i < SAMPLE_SIZE; i++) {
            heapUsedSamples[i] = 0L;
        }
        ThrottleFlags.reset();
        context.getDiagnostics().event("module_enabled",
                "module=memory sample_interval_ticks=" + SAMPLE_INTERVAL_TICKS, true);
        context.getLog().info("Memory optimization module enabled.");
    }

    @Override
    public synchronized void onDisable() {
        if (context != null) {
            context.getDiagnostics().event("module_disabled",
                    "module=memory pressure_events=" + pressureCount, true);
        }
        ThrottleFlags.setMemoryPressure(false);
    }

    @Override
    public synchronized void onServerTickStart(long nanoTime) {
        if (context == null) {
            return;
        }
        tickCount++;
        if (tickCount - lastSampleTick < SAMPLE_INTERVAL_TICKS) {
            return;
        }
        lastSampleTick = tickCount;
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        long max = rt.maxMemory();
        lastHeapUsed = used;
        lastHeapMax = max;
        // bounded ring write, no allocation
        heapUsedSamples[sampleWrite] = used;
        sampleWrite = (sampleWrite + 1) % SAMPLE_SIZE;
        if (sampleCount < SAMPLE_SIZE) {
            sampleCount++;
        }
        boolean nowPressure = max > 0L && ((double) used / (double) max) >= PRESSURE_THRESHOLD;
        if (nowPressure && !pressure) {
            pressureCount++;
        }
        pressure = nowPressure;
        ThrottleFlags.setMemoryPressure(pressure);
    }

    public long getLastHeapUsed() {
        return lastHeapUsed;
    }

    public long getLastHeapMax() {
        return lastHeapMax;
    }

    public long getPressureCount() {
        return pressureCount;
    }

    public boolean isPressure() {
        return pressure;
    }

    public int getSampleCount() {
        return sampleCount;
    }
}