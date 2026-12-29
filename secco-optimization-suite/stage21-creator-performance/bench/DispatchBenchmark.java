import com.secco.suite.SuiteEnvironment;
import com.secco.suite.core.SuiteCore;
import com.secco.suite.core.SuiteLog;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Stage 21 harness: measures the real SuiteCore hot-path hooks with the default module set
 * (same modules as the Stage 20 Particle ON/OFF profiles: diagnostics, benchmark, world,
 * smooth, memory, entity, logic, particle all enabled). No Minecraft classes are needed.
 *
 * It measures the cost of the Suite's own per-frame / per-tick dispatch and hook work.
 * It does NOT measure Minecraft frametime, Android or a performance change on a device.
 */
public final class DispatchBenchmark {
    private static final SuiteLog LOG = new SuiteLog() {
        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }

        @Override
        public void error(String message, Throwable error) {
        }
    };

    public static void main(String[] args) throws Exception {
        long warmup = args.length > 0 ? Long.parseLong(args[0]) : 300_000L;
        long measured = args.length > 1 ? Long.parseLong(args[1]) : 1_500_000L;
        int rounds = args.length > 2 ? Integer.parseInt(args[2]) : 5;

        Path game = Files.createTempDirectory("secco-stage21-bench");
        Path configDir = game.resolve("config").resolve("secco-suite");
        Files.createDirectories(configDir);
        // Keep diagnostics log writes out of the timing loop; modules stay enabled.
        Files.write(configDir.resolve("config.properties"),
                "diagnostics.enabled=false\n".getBytes(StandardCharsets.UTF_8));

        SuiteEnvironment env = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.21.11")
                .loaderVersion("0.20.1")
                .fabricApiVersion("0.141.7+1.21.11")
                .android(false)
                .build();

        SuiteCore core = new SuiteCore();
        core.initialize(env, LOG);
        core.start();
        int enabledModules = countLines(core.moduleStatesText(), "ENABLED");
        String header = String.format(Locale.ROOT,
                "java=%s os=%s arch=%s enabled_modules=%d warmup=%d measured=%d rounds=%d",
                System.getProperty("java.version"), System.getProperty("os.name"),
                System.getProperty("os.arch"), enabledModules, warmup, measured, rounds);
        System.out.println(header);

        String[] names = {"frame", "clientTickStart", "clientTickEnd", "serverTickStart", "serverTickEnd", "chunkLoad"};
        for (String name : names) {
            Result r = measure(core, name, warmup, measured, rounds);
            System.out.println(String.format(Locale.ROOT,
                    "%s | ns_per_op=%.1f | alloc_bytes_per_op=%.2f | rounds_ns=%s",
                    r.name, r.nsPerOp, r.bytesPerOp, r.roundsNs));
        }
        core.shutdown();
    }

    private static int countLines(String text, String token) {
        int count = 0;
        for (String line : text.split("\n")) {
            if (line.contains(token)) {
                count++;
            }
        }
        return count;
    }

    private static Result measure(SuiteCore core, String hook, long warmup, long measured, int rounds)
            throws Exception {
        // Warm up all hooks (JIT) before the per-hook measurement.
        run(core, hook, System.nanoTime(), warmup);
        long[] roundResults = new long[rounds];
        long allocBytes = 0L;
        for (int round = 0; round < rounds; round++) {
            long start = System.nanoTime();
            long allocBefore = threadAllocatedBytes();
            long checksum = run(core, hook, start, measured);
            long allocAfter = threadAllocatedBytes();
            long elapsed = System.nanoTime() - start;
            if (allocBefore >= 0L && allocAfter >= allocBefore) {
                allocBytes += allocAfter - allocBefore;
            }
            // Keep the checksum live so the JIT cannot remove hook work.
            if (checksum == Long.MIN_VALUE) {
                System.out.println("impossible");
            }
            roundResults[round] = elapsed;
        }
        long[] sorted = roundResults.clone();
        java.util.Arrays.sort(sorted);
        long median = sorted[rounds / 2];
        List<Long> list = new ArrayList<Long>();
        for (long value : sorted) {
            list.add(value);
        }
        StringBuilder roundsText = new StringBuilder();
        for (Long value : list) {
            if (roundsText.length() > 0) {
                roundsText.append(',');
            }
            roundsText.append(String.format(Locale.ROOT, "%.1f", value / 1.0e6));
        }
        double nsPerOp = median / (double) measured;
        double bytesPerOp = allocBytes == 0L ? 0.0 : allocBytes / (double) (measured * rounds);
        return new Result(hook, nsPerOp, bytesPerOp, roundsText.toString());
    }

    private static long run(SuiteCore core, String hook, long base, long count) {
        long checksum = 0L;
        if ("frame".equals(hook)) {
            long step = 16_666_667L;
            for (long i = 0L; i < count; i++) {
                core.onFrame(base + i * step);
            }
        } else if ("clientTickStart".equals(hook)) {
            long step = 50_000_000L;
            for (long i = 0L; i < count; i++) {
                core.onClientTickStart(base + i * step);
            }
        } else if ("clientTickEnd".equals(hook)) {
            long step = 50_000_000L;
            for (long i = 0L; i < count; i++) {
                core.onClientTickEnd(base + i * step);
            }
        } else if ("serverTickStart".equals(hook)) {
            long step = 50_000_000L;
            for (long i = 0L; i < count; i++) {
                core.onServerTickStart(base + i * step);
                checksum += i;
            }
        } else if ("serverTickEnd".equals(hook)) {
            long step = 50_000_000L;
            for (long i = 0L; i < count; i++) {
                core.onServerTickEnd(base + i * step);
            }
        } else if ("chunkLoad".equals(hook)) {
            for (long i = 0L; i < count; i++) {
                core.onChunkLoad(i, 0);
            }
        }
        return checksum;
    }

    private static long threadAllocatedBytes() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (bean instanceof com.sun.management.ThreadMXBean) {
            com.sun.management.ThreadMXBean sun = (com.sun.management.ThreadMXBean) bean;
            if (sun.isThreadAllocatedMemorySupported()) {
                return sun.getThreadAllocatedBytes(Thread.currentThread().getId());
            }
        }
        return -1L;
    }

    private static final class Result {
        final String name;
        final double nsPerOp;
        final double bytesPerOp;
        final String roundsNs;

        Result(String name, double nsPerOp, double bytesPerOp, String roundsNs) {
            this.name = name;
            this.nsPerOp = nsPerOp;
            this.bytesPerOp = bytesPerOp;
            this.roundsNs = roundsNs;
        }
    }
}
