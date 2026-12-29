package com.secco.suite.core;

/**
 * Runtime switch for the ParticleManager.tick emitter scratch-list optimization.
 * Disabled by default so a blocked or disabled module leaves vanilla allocation behaviour.
 */
public final class ParticleTickOptimization {
    private static volatile boolean reuseEmitterScratch = false;

    private ParticleTickOptimization() {
    }

    public static boolean isEnabled() {
        return reuseEmitterScratch;
    }

    public static void setEnabled(boolean enabled) {
        reuseEmitterScratch = enabled;
    }

    /**
     * Rethrows the same throwable without changing its type, message or stack trace.
     * Used by the exception cleanup guard so vanilla exception propagation is preserved.
     */
    public static void rethrowUnchecked(Throwable throwable) {
        ParticleTickOptimization.<RuntimeException>throwUnchecked(throwable);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void throwUnchecked(Throwable throwable) throws T {
        throw (T) throwable;
    }
}
