package com.secco.suite.module;

import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.core.ThrottleFlags;

/**
 * World Optimization Module.
 *
 * Tracks chunk-load events for diagnostics and burst detection. Every chunk-load event is
 * counted; no real chunk lifecycle event is skipped or dropped. A bounded, fixed-size ring
 * buffer only records whether the same (chunk, dimension) was seen again inside a short
 * window, for diagnostic reporting. Vanilla chunk data, saving and game mechanics are not
 * changed. Cache state is reset on world/server lifecycle boundaries to avoid stale matches
 * across worlds.
 */
public final class WorldOptimizationModule implements SeccoModule {
    private static final int CACHE_SIZE = 256;
    private static final long DEDUP_WINDOW_NS = 50000000L;   // 50 ms
    private static final long BURST_WINDOW_NS = 1000000000L; // 1 s
    private static final int BURST_THRESHOLD = 32;

    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("world", "Secco World Optimization", "0.1.0", ModuleKind.OPTIMIZATION)
            .defaultEnabled(true)
            .conflicts("lithium", "ferritecore", "modernfix", "c2me", "krypton")
            .build();

    private SuiteContext context;
    private final long[] keys = new long[CACHE_SIZE];
    private final int[] dims = new int[CACHE_SIZE];
    private final long[] times = new long[CACHE_SIZE];
    private int size;
    private int writeIndex;
    private volatile long processedCount;
    private volatile long duplicateCount;
    private int recentLoadCount;
    private long burstWindowStartNs;
    private volatile boolean burst;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public synchronized void onEnable(SuiteContext context) {
        this.context = context;
        resetCache();
        processedCount = 0L;
        duplicateCount = 0L;
        recentLoadCount = 0;
        burstWindowStartNs = 0L;
        burst = false;
        ThrottleFlags.setWorldBurst(false);
        context.getDiagnostics().event("module_enabled",
                "module=world cache=" + CACHE_SIZE + " dedup_window_ms=50", true);
        context.getLog().info("World optimization module enabled. Chunk dedup cache size=" + CACHE_SIZE);
    }

    @Override
    public synchronized void onDisable() {
        if (context != null) {
            context.getDiagnostics().event("module_disabled",
                    "module=world processed=" + processedCount + " duplicates=" + duplicateCount, true);
        }
        ThrottleFlags.setWorldBurst(false);
    }

    @Override
    public synchronized void onServerStarted() {
        resetCache();
    }

    @Override
    public synchronized void onServerStopping() {
        resetCache();
    }

    @Override
    public void onChunkLoad(long chunkKey) {
        onChunkLoad(chunkKey, 0);
    }

    @Override
    public synchronized void onChunkLoad(long chunkKey, int dimensionId) {
        if (context == null) {
            return;
        }
        long now = System.nanoTime();
        // Informational only: never skip processing or burst tracking.
        if (isRecentDuplicate(chunkKey, dimensionId, now)) {
            duplicateCount++;
        }
        insert(chunkKey, dimensionId, now);
        processedCount++;
        updateBurst(now);
        ThrottleFlags.setWorldBurst(burst);
    }

    private void resetCache() {
        size = 0;
        writeIndex = 0;
        burstWindowStartNs = 0L;
        recentLoadCount = 0;
        burst = false;
        for (int i = 0; i < CACHE_SIZE; i++) {
            keys[i] = 0L;
            dims[i] = 0;
            times[i] = 0L;
        }
    }

    private boolean isRecentDuplicate(long key, int dimensionId, long now) {
        for (int i = 0; i < size; i++) {
            int slot = (writeIndex - 1 - i + CACHE_SIZE) % CACHE_SIZE;
            if (keys[slot] == key && dims[slot] == dimensionId
                    && (now - times[slot]) <= DEDUP_WINDOW_NS) {
                return true;
            }
        }
        return false;
    }

    private void insert(long key, int dimensionId, long now) {
        keys[writeIndex] = key;
        dims[writeIndex] = dimensionId;
        times[writeIndex] = now;
        writeIndex = (writeIndex + 1) % CACHE_SIZE;
        if (size < CACHE_SIZE) {
            size++;
        }
    }

    private void updateBurst(long now) {
        if (burstWindowStartNs == 0L || now - burstWindowStartNs > BURST_WINDOW_NS) {
            burstWindowStartNs = now;
            recentLoadCount = 0;
        }
        recentLoadCount++;
        burst = recentLoadCount > BURST_THRESHOLD;
    }

    public long getProcessedCount() {
        return processedCount;
    }

    public long getDuplicateCount() {
        return duplicateCount;
    }

    public boolean isBurst() {
        return burst;
    }
}