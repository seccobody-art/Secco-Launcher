package com.secco.suite.profile;

/**
 * Fast guard and per-thread start storage for the Mixin timing hooks.
 *
 * <p>When profiling is disabled (the default) {@link #begin} and {@link #end} do one
 * volatile read and return. They do not touch ThreadLocal storage, do not allocate and do
 * not call System.nanoTime(). When profiling is enabled, each thread keeps a small long[]
 * with a start slot and a started flag per subsystem, so no Long boxing happens per
 * entity/chunk/particle tick.</p>
 *
 * <p>Nested calls for the same subsystem keep the old single-slot semantics: the inner
 * end records the inner interval and clears the slot, the outer end finds no start and
 * records nothing.</p>
 */
public final class ProfilerHooks {
    private static final int SLOT_STRIDE = 2;
    private static final int SLOT_COUNT = SubsystemProfiler.Subsystem.values().length * SLOT_STRIDE;

    private static final ThreadLocal<long[]> STARTS = new ThreadLocal<long[]>() {
        @Override
        protected long[] initialValue() {
            return new long[SLOT_COUNT];
        }
    };

    private ProfilerHooks() {
    }

    public static void begin(SubsystemProfiler.Subsystem subsystem) {
        if (!SubsystemProfiler.isActive() || subsystem == null) {
            return;
        }
        int slot = subsystem.ordinal() * SLOT_STRIDE;
        long[] starts = STARTS.get();
        starts[slot] = System.nanoTime();
        starts[slot + 1] = 1L;
    }

    public static void end(SubsystemProfiler.Subsystem subsystem) {
        if (!SubsystemProfiler.isActive() || subsystem == null) {
            return;
        }
        int slot = subsystem.ordinal() * SLOT_STRIDE;
        long[] starts = STARTS.get();
        boolean started = starts[slot + 1] != 0L;
        long start = starts[slot];
        starts[slot] = 0L;
        starts[slot + 1] = 0L;
        if (started) {
            SubsystemProfiler.get().record(subsystem, System.nanoTime() - start);
        }
    }
}
