package com.secco.suite.core;

/**
 * Runtime switch for the Stage 23 chunk occlusion scratch reuse optimization.
 * Disabled by default so a blocked or disabled module leaves vanilla allocation behaviour.
 */
public final class ChunkOptimization {
    private static volatile boolean reuseOcclusionScratch = false;

    private ChunkOptimization() {
    }

    public static boolean isEnabled() {
        return reuseOcclusionScratch;
    }

    public static void setEnabled(boolean enabled) {
        reuseOcclusionScratch = enabled;
    }
}
