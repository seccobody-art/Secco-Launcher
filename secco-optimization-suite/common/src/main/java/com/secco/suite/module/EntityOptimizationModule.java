package com.secco.suite.module;

import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.core.ThrottleFlags;

/**
 * Entity Optimization Module.
 *
 * Measures server-tick cost on a bounded ring and detects heavy ticks so diagnostics can back
 * off. Entity AI, movement, collision and game mechanics are not changed. No Lithium entity
 * optimizations are reimplemented. Bounded buffers only.
 */
public final class EntityOptimizationModule implements SeccoModule {
    private static final int SAMPLE_SIZE = 64;
    private static final long HEAVY_TICK_NS = 20000000L; // 20 ms

    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("entity", "Secco Entity Optimization", "0.1.0", ModuleKind.OPTIMIZATION)
            .defaultEnabled(true)
            .conflicts("lithium", "modernfix")
            .build();

    private SuiteContext context;
    private final long[] tickDeltas = new long[SAMPLE_SIZE];
    private int sampleCount;
    private int sampleWrite;
    private long lastTickNs;
    private boolean tickInProgress;
    private volatile long heavyTickCount;
    private volatile long tickCount;
    private volatile boolean heavy;
    private volatile long maxTickNs;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public synchronized void onEnable(SuiteContext context) {
        this.context = context;
        sampleCount = 0;
        sampleWrite = 0;
        lastTickNs = 0L;
        tickInProgress = false;
        heavyTickCount = 0L;
        tickCount = 0L;
        heavy = false;
        maxTickNs = 0L;
        for (int i = 0; i < SAMPLE_SIZE; i++) {
            tickDeltas[i] = 0L;
        }
        ThrottleFlags.reset();
        context.getDiagnostics().event("module_enabled",
                "module=entity heavy_tick_ms=20", true);
        context.getLog().info("Entity optimization module enabled.");
    }

    @Override
    public synchronized void onDisable() {
        if (context != null) {
            context.getDiagnostics().event("module_disabled",
                    "module=entity ticks=" + tickCount + " heavy=" + heavyTickCount, true);
        }
        ThrottleFlags.setEntityHeavy(false);
    }

    @Override
    public synchronized void onServerTickStart(long nanoTime) {
        lastTickNs = nanoTime;
        tickInProgress = true;
    }

    @Override
    public synchronized void onServerTickEnd(long nanoTime) {
        if (context == null || !tickInProgress) {
            return;
        }
        long delta = nanoTime - lastTickNs;
        if (delta < 0L || delta > 10000000000L) {
            lastTickNs = 0L;
            tickInProgress = false;
            return;
        }
        tickCount++;
        tickDeltas[sampleWrite] = delta;
        sampleWrite = (sampleWrite + 1) % SAMPLE_SIZE;
        if (sampleCount < SAMPLE_SIZE) {
            sampleCount++;
        }
        if (delta > maxTickNs) {
            maxTickNs = delta;
        }
        heavy = delta >= HEAVY_TICK_NS;
        if (heavy) {
            heavyTickCount++;
        }
        // Back off diagnostics only on heavy ticks.
        ThrottleFlags.setEntityHeavy(heavy);
        lastTickNs = 0L;
        tickInProgress = false;
    }

    public long getTickCount() {
        return tickCount;
    }

    public long getHeavyTickCount() {
        return heavyTickCount;
    }

    public boolean isHeavy() {
        return heavy;
    }

    public long getMaxTickMs() {
        return maxTickNs / 1000000L;
    }

    public int getSampleCount() {
        return sampleCount;
    }
}