package com.secco.suite.module;

import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.core.ThrottleFlags;

/**
 * Smooth Optimization Module.
 *
 * Tracks frame and client-tick intervals in a bounded ring buffer without allocations on the
 * hot path. It detects hitches and exposes that state so optional diagnostic work can back
 * off. Frame and client-tick measurements are kept separate. Camera input, rendering, VSync
 * and frame pacing are not touched.
 */
public final class SmoothOptimizationModule implements SeccoModule {
    private static final int RING_SIZE = 64;
    private static final long MIN_VALID_INTERVAL_NS = 1000000L;
    private static final long MAX_VALID_INTERVAL_NS = 10000000000L;
    private static final long HITCH_THRESHOLD_NS = 50000000L; // 50 ms

    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("smooth", "Secco Smooth Optimization", "0.1.0", ModuleKind.OPTIMIZATION)
            .defaultEnabled(true)
            .conflicts("lithium", "modernfix", "ferritecore")
            .build();

    private SuiteContext context;
    private final long[] frameDeltas = new long[RING_SIZE];
    private volatile int frameSize;
    private volatile int frameWrite;
    private volatile long frameSum;
    private volatile long frameMax;
    private volatile long lastFrameNs;
    private volatile long hitchCount;
    private volatile boolean hitched;

    private volatile long lastClientTickNs;
    private volatile long clientTickMaxNs;
    private volatile long clientTickCount;
    private volatile long clientTickDropped;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public synchronized void onEnable(SuiteContext context) {
        this.context = context;
        frameSize = 0;
        frameWrite = 0;
        frameSum = 0L;
        frameMax = 0L;
        lastFrameNs = 0L;
        hitchCount = 0L;
        hitched = false;
        lastClientTickNs = 0L;
        clientTickMaxNs = 0L;
        clientTickCount = 0L;
        clientTickDropped = 0L;
        ThrottleFlags.setSmoothHitch(false);
        context.getDiagnostics().event("module_enabled", "module=smooth ring=" + RING_SIZE, true);
        context.getLog().info("Smooth optimization module enabled. Hitch threshold ms=50");
    }

    @Override
    public synchronized void onDisable() {
        if (context != null) {
            context.getDiagnostics().event("module_disabled",
                    "module=smooth hitches=" + hitchCount + " client_ticks=" + clientTickCount, true);
        }
        ThrottleFlags.setSmoothHitch(false);
    }

    @Override
    public synchronized void onFrame(long nanoTime) {
        if (context == null) {
            return;
        }
        if (lastFrameNs != 0L) {
            long delta = nanoTime - lastFrameNs;
            if (delta >= MIN_VALID_INTERVAL_NS && delta <= MAX_VALID_INTERVAL_NS) {
                if (frameSize == RING_SIZE) {
                    frameSum -= frameDeltas[frameWrite];
                }
                frameDeltas[frameWrite] = delta;
                frameWrite = (frameWrite + 1) % RING_SIZE;
                if (frameSize < RING_SIZE) {
                    frameSize++;
                }
                frameSum += delta;
                if (delta > frameMax) {
                    frameMax = delta;
                }
                hitched = delta >= HITCH_THRESHOLD_NS;
                if (hitched) {
                    hitchCount++;
                }
                ThrottleFlags.setSmoothHitch(hitched);
            }
        }
        lastFrameNs = nanoTime;
    }

    @Override
    public synchronized void onClientTickStart(long nanoTime) {
        if (lastClientTickNs != 0L) {
            // Previous tick was not closed; count as dropped rather than overwrite silently.
            clientTickDropped++;
        }
        lastClientTickNs = nanoTime;
    }

    @Override
    public synchronized void onClientTickEnd(long nanoTime) {
        long start = lastClientTickNs;
        if (start > 0L) {
            long delta = nanoTime - start;
            if (delta >= 0L && delta <= MAX_VALID_INTERVAL_NS) {
                clientTickCount++;
                if (delta > clientTickMaxNs) {
                    clientTickMaxNs = delta;
                }
            }
        }
        lastClientTickNs = 0L;
    }

    public long getHitchCount() {
        return hitchCount;
    }

    public boolean isHitched() {
        return hitched;
    }

    public double getAverageFrameMs() {
        int size = frameSize;
        if (size == 0) {
            return 0.0;
        }
        return (frameSum / (double) size) / 1000000.0;
    }

    public long getClientTickMaxMs() {
        return clientTickMaxNs / 1000000L;
    }

    public long getClientTickCount() {
        return clientTickCount;
    }

    public long getClientTickDropped() {
        return clientTickDropped;
    }

    public long getFrameMaxMs() {
        return frameMax / 1000000L;
    }
}