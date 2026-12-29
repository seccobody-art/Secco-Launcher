import com.secco.suite.profile.ProfilerHooks;
import com.secco.suite.profile.SubsystemProfiler;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/**
 * Stage 22 harness: measures the cost of one Mixin timing hook pair (HEAD + RETURN) as it
 * runs on the game hot path (ServerWorld.tickEntity / tickChunk / tick, World.tickBlockEntities,
 * PathNodeNavigator.findPathToAny, ParticleManager.tick, SoundManager.tick).
 *
 * "before" copies the pre-Stage-22 Mixin callback body: a ThreadLocal&lt;Long&gt; read and
 * remove on every call even when profiling is disabled.
 * "after" calls the real ProfilerHooks.begin/end used by the Stage 22 Mixins.
 *
 * This is a desktop JVM harness for the Suite's own injected hook overhead. It is not
 * Minecraft, not Android, and not an FPS measurement.
 */
public final class ProfilerHookBenchmark {
    public static void main(String[] args) {
        int warmup = args.length > 0 ? Integer.parseInt(args[0]) : 300_000;
        int measured = args.length > 1 ? Integer.parseInt(args[1]) : 1_000_000;
        int rounds = args.length > 2 ? Integer.parseInt(args[2]) : 5;

        System.out.println(String.format(Locale.ROOT,
                "java=%s os=%s arch=%s warmup=%d measured=%d rounds=%d",
                System.getProperty("java.version"), System.getProperty("os.name"),
                System.getProperty("os.arch"), warmup, measured, rounds));

        SubsystemProfiler.Subsystem[] subsystems = SubsystemProfiler.Subsystem.values();
        for (SubsystemProfiler.Subsystem subsystem : subsystems) {
            Result disabledBefore = measure(new BaselineHook(subsystem), subsystem, false, warmup, measured, rounds);
            Result disabledAfter = measure(new AfterHook(subsystem), subsystem, false, warmup, measured, rounds);
            Result enabledBefore = measure(new BaselineHook(subsystem), subsystem, true, warmup, measured, rounds);
            Result enabledAfter = measure(new AfterHook(subsystem), subsystem, true, warmup, measured, rounds);
            print(subsystem, "profiling_off", disabledBefore, disabledAfter);
            print(subsystem, "profiling_on", enabledBefore, enabledAfter);
        }
        SubsystemProfiler.get().setEnabled(false);
        SubsystemProfiler.get().reset();
    }

    private static void print(SubsystemProfiler.Subsystem subsystem, String mode, Result before, Result after) {
        double change = before.nsPerOp > 0.0 ? ((after.nsPerOp - before.nsPerOp) / before.nsPerOp) * 100.0 : 0.0;
        System.out.println(String.format(Locale.ROOT,
                "%s | %s | before_ns_pair=%.2f | after_ns_pair=%.2f | change_pct=%.1f | before_alloc_b_pair=%.2f | after_alloc_b_pair=%.2f",
                subsystem.name(), mode, before.nsPerOp, after.nsPerOp, change,
                before.bytesPerOp, after.bytesPerOp));
    }

    private interface HookPair {
        void head();

        void tail();
    }

    private static final class AfterHook implements HookPair {
        private final SubsystemProfiler.Subsystem subsystem;

        AfterHook(SubsystemProfiler.Subsystem subsystem) {
            this.subsystem = subsystem;
        }

        @Override
        public void head() {
            ProfilerHooks.begin(subsystem);
        }

        @Override
        public void tail() {
            ProfilerHooks.end(subsystem);
        }
    }

    /** Exact copy of the pre-Stage-22 Mixin callback bodies, one instance per subsystem. */
    private static final class BaselineHook implements HookPair {
        private final SubsystemProfiler.Subsystem subsystem;
        private final ThreadLocal<Long> start = new ThreadLocal<Long>();

        BaselineHook(SubsystemProfiler.Subsystem subsystem) {
            this.subsystem = subsystem;
        }

        @Override
        public void head() {
            if (SubsystemProfiler.get().isEnabled()) {
                start.set(System.nanoTime());
            }
        }

        @Override
        public void tail() {
            Long value = start.get();
            if (value != null && SubsystemProfiler.get().isEnabled()) {
                SubsystemProfiler.get().record(subsystem, System.nanoTime() - value);
            }
            start.remove();
        }
    }

    private static Result measure(HookPair hook, SubsystemProfiler.Subsystem subsystem,
                                  boolean profilingOn, int warmup, int measured, int rounds) {
        SubsystemProfiler.get().setEnabled(profilingOn);
        if (profilingOn) {
            SubsystemProfiler.get().reset();
        }
        run(hook, warmup);
        long[] roundNs = new long[rounds];
        long allocBytes = 0L;
        for (int round = 0; round < rounds; round++) {
            if (profilingOn) {
                SubsystemProfiler.get().reset();
            }
            long allocBefore = threadAllocatedBytes();
            long start = System.nanoTime();
            long checksum = run(hook, measured);
            long elapsed = System.nanoTime() - start;
            long allocAfter = threadAllocatedBytes();
            if (checksum == Long.MIN_VALUE) {
                System.out.println("impossible");
            }
            if (allocBefore >= 0L && allocAfter >= allocBefore) {
                allocBytes += allocAfter - allocBefore;
            }
            roundNs[round] = elapsed;
        }
        Arrays.sort(roundNs);
        long median = roundNs[rounds / 2];
        return new Result(median / (double) measured, allocBytes / (double) (measured * rounds));
    }

    private static long run(HookPair hook, int count) {
        long checksum = 0L;
        for (int i = 0; i < count; i++) {
            hook.head();
            checksum += i;
            hook.tail();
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
        final double nsPerOp;
        final double bytesPerOp;

        Result(double nsPerOp, double bytesPerOp) {
            this.nsPerOp = nsPerOp;
            this.bytesPerOp = bytesPerOp;
        }
    }
}
