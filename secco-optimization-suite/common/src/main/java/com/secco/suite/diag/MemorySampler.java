package com.secco.suite.diag;

import java.io.BufferedReader;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/** Reads JVM heap, GC counters and Linux/Android process RSS without allocating on hot paths. */
public final class MemorySampler {
    private static final Path PROC_STATUS = Paths.get("/proc/self/status");

    private MemorySampler() {
    }

    public static Snapshot capture() {
        Runtime runtime = Runtime.getRuntime();
        long heapUsed = runtime.totalMemory() - runtime.freeMemory();
        long heapCommitted = runtime.totalMemory();
        long heapMax = runtime.maxMemory();
        long gcCount = 0L;
        long gcTime = 0L;
        try {
            List<GarbageCollectorMXBean> beans = ManagementFactory.getGarbageCollectorMXBeans();
            for (GarbageCollectorMXBean bean : beans) {
                long count = bean.getCollectionCount();
                long time = bean.getCollectionTime();
                if (count > 0) {
                    gcCount += count;
                }
                if (time > 0) {
                    gcTime += time;
                }
            }
        } catch (Throwable ignored) {
            gcCount = -1L;
            gcTime = -1L;
        }
        long rssKb = -1L;
        long hwmKb = -1L;
        int threads = -1;
        if (Files.isRegularFile(PROC_STATUS)) {
            try (BufferedReader reader = Files.newBufferedReader(PROC_STATUS, StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("VmRSS:")) {
                        rssKb = parseKb(line);
                    } else if (line.startsWith("VmHWM:")) {
                        hwmKb = parseKb(line);
                    } else if (line.startsWith("Threads:")) {
                        threads = (int) parseKb(line);
                    }
                    if (rssKb >= 0 && hwmKb >= 0 && threads >= 0) {
                        break;
                    }
                }
            } catch (Throwable ignored) {
                // /proc is optional. Keep the -1 sentinel on other platforms.
            }
        }
        return new Snapshot(heapUsed, heapCommitted, heapMax, gcCount, gcTime, rssKb, hwmKb, threads);
    }

    private static long parseKb(String line) {
        int colon = line.indexOf(':');
        if (colon < 0) {
            return -1L;
        }
        String rest = line.substring(colon + 1).trim();
        int space = rest.indexOf(' ');
        if (space >= 0) {
            rest = rest.substring(0, space);
        }
        try {
            return Long.parseLong(rest);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    public static final class Snapshot {
        private final long heapUsed;
        private final long heapCommitted;
        private final long heapMax;
        private final long gcCount;
        private final long gcTimeMs;
        private final long rssKb;
        private final long hwmKb;
        private final int threads;

        Snapshot(long heapUsed, long heapCommitted, long heapMax, long gcCount, long gcTimeMs, long rssKb, long hwmKb, int threads) {
            this.heapUsed = heapUsed;
            this.heapCommitted = heapCommitted;
            this.heapMax = heapMax;
            this.gcCount = gcCount;
            this.gcTimeMs = gcTimeMs;
            this.rssKb = rssKb;
            this.hwmKb = hwmKb;
            this.threads = threads;
        }

        public long getHeapUsed() {
            return heapUsed;
        }

        public long getHeapCommitted() {
            return heapCommitted;
        }

        public long getHeapMax() {
            return heapMax;
        }

        public long getGcCount() {
            return gcCount;
        }

        public long getGcTimeMs() {
            return gcTimeMs;
        }

        public long getRssKb() {
            return rssKb;
        }

        public long getHwmKb() {
            return hwmKb;
        }

        public int getThreads() {
            return threads;
        }
    }
}
