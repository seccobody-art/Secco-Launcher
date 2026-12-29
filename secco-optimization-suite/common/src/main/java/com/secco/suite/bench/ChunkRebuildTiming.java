package com.secco.suite.bench;

/**
 * Stage 24 measurement-only helper. It times one client section rebuild on the calling
 * thread while a benchmark session is active. When no session is active it does one
 * volatile read and returns. It never changes render output or chunk data.
 */
public final class ChunkRebuildTiming {
    private static volatile BenchmarkRecorder recorder;
    private static final ThreadLocal<long[]> START = new ThreadLocal<long[]>() {
        @Override
        protected long[] initialValue() {
            return new long[2];
        }
    };

    private ChunkRebuildTiming() {
    }

    public static boolean isActive() {
        return recorder != null;
    }

    public static void attach(BenchmarkRecorder activeRecorder) {
        if (activeRecorder != null) {
            recorder = activeRecorder;
        }
    }

    public static void detach(BenchmarkRecorder activeRecorder) {
        if (recorder == activeRecorder) {
            recorder = null;
        }
    }

    public static void begin() {
        if (recorder == null) {
            return;
        }
        long[] slot = START.get();
        slot[0] = System.nanoTime();
        slot[1] = 1L;
    }

    public static void end() {
        BenchmarkRecorder activeRecorder = recorder;
        if (activeRecorder == null) {
            return;
        }
        long[] slot = START.get();
        if (slot[1] == 0L) {
            return;
        }
        slot[1] = 0L;
        long durationNs = System.nanoTime() - slot[0];
        if (durationNs >= 0L) {
            activeRecorder.recordChunkRebuild(durationNs);
        }
    }
}
