import com.secco.suite.core.ChunkOptimization;
import com.secco.suite.mixin.client.ChunkOcclusionScratch;
import com.sun.management.ThreadMXBean;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.ints.IntPriorityQueue;
import net.minecraft.client.render.chunk.ChunkOcclusionData;
import net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

/**
 * Stage 23 JVM harness.
 *
 * <p>"before" uses the real Minecraft 1.21.11 {@link ChunkOcclusionDataBuilder} class from the
 * Minecraft jar. "after" is a line-for-line copy of the same class whose two allocation sites
 * call the same per-thread scratch holder used by MixinChunkOcclusionDataBuilder. The Suite
 * ON path calls the real {@link ChunkOcclusionScratch} and reads the real
 * {@link ChunkOptimization} flag. This is a desktop JVM micro-benchmark, not a Minecraft
 * client frame-time or FPS measurement and not Android evidence.</p>
 */
public final class ChunkOcclusionBenchmark {
    private static final Direction[] DIRECTIONS = Direction.values();

    private ChunkOcclusionBenchmark() {
    }

    private interface Shape {
        boolean closed(int x, int y, int z);
    }

    private static final String[] SHAPE_NAMES = {
            "lower_half", "rough_surface", "caves", "shell", "sparse", "empty", "full", "checkerboard",
            "random_30pct", "random_50pct", "random_70pct"
    };

    private static Shape shape(int index) {
        switch (index) {
            case 0:
                return (x, y, z) -> y < 8;
            case 1:
                return (x, y, z) -> y < 8 + ((x * 7 + z * 13 + y * 3) & 3);
            case 2:
                return (x, y, z) -> y < 8 && ((x * x + z * z + y * y) % 7 != 0);
            case 3:
                return (x, y, z) -> y == 0 || y == 15 || x == 0 || x == 15 || z == 0 || z == 15;
            case 4:
                return (x, y, z) -> ((x * 31 + y * 17 + z * 7) & 15) < 3;
            case 5:
                return (x, y, z) -> false;
            case 6:
                return (x, y, z) -> true;
            case 7:
                return (x, y, z) -> ((x + y + z) & 1) == 0;
            case 8:
                return randomShape(0x5ECC0001L, 30);
            case 9:
                return randomShape(0x5ECC0002L, 50);
            case 10:
                return randomShape(0x5ECC0003L, 70);
            default:
                throw new IllegalArgumentException("shape " + index);
        }
    }

    private static Shape randomShape(long seed, int percent) {
        final boolean[] mask = new boolean[4096];
        Random random = new Random(seed);
        for (int i = 0; i < mask.length; i++) {
            mask[i] = random.nextInt(100) < percent;
        }
        return (x, y, z) -> mask[(y << 8) | (z << 4) | x];
    }

    private static void fillVanilla(ChunkOcclusionDataBuilder builder, Shape shape) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (shape.closed(x, y, z)) {
                        builder.markClosed(pos.set(x, y, z));
                    }
                }
            }
        }
    }

    private static void fillAfter(AfterBuilder builder, Shape shape) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (shape.closed(x, y, z)) {
                        builder.markClosed(pos.set(x, y, z));
                    }
                }
            }
        }
    }

    private static String visibilityMatrix(ChunkOcclusionData data) {
        StringBuilder out = new StringBuilder(36);
        for (Direction from : DIRECTIONS) {
            for (Direction to : DIRECTIONS) {
                out.append(data.isVisibleThrough(from, to) ? '1' : '0');
            }
        }
        return out.toString();
    }

    private static String vanillaMatrix(Shape shape) {
        ChunkOcclusionDataBuilder builder = new ChunkOcclusionDataBuilder();
        fillVanilla(builder, shape);
        return visibilityMatrix(builder.build());
    }

    private static String afterMatrix(Shape shape, boolean enabled) {
        ChunkOptimization.setEnabled(enabled);
        AfterBuilder builder = new AfterBuilder();
        fillAfter(builder, shape);
        return visibilityMatrix(builder.build());
    }

    private static int verifyEquivalence() {
        int checked = 0;
        for (int i = 0; i < SHAPE_NAMES.length; i++) {
            Shape shape = shape(i);
            String vanilla = vanillaMatrix(shape);
            String on = afterMatrix(shape, true);
            String off = afterMatrix(shape, false);
            if (!vanilla.equals(on) || !vanilla.equals(off)) {
                throw new IllegalStateException("visibility mismatch for " + SHAPE_NAMES[i]
                        + " vanilla=" + vanilla + " on=" + on + " off=" + off);
            }
            checked++;
        }
        // Deterministic random masks also exercise components that share edges and corners.
        for (int seed = 0; seed < 96; seed++) {
            Shape shape = randomShape(1000L + seed, 5 + (seed * 7) % 91);
            String vanilla = vanillaMatrix(shape);
            if (!vanilla.equals(afterMatrix(shape, true))) {
                throw new IllegalStateException("visibility mismatch for random mask seed=" + (1000 + seed));
            }
            checked++;
        }
        // One scratch holder is reused across different sections in sequence on the same thread.
        for (int i = 0; i < 24; i++) {
            Shape shape = shape(i % SHAPE_NAMES.length);
            ChunkOptimization.setEnabled(true);
            AfterBuilder builder = new AfterBuilder();
            fillAfter(builder, shape);
            String seq = visibilityMatrix(builder.build());
            String vanilla = vanillaMatrix(shape);
            if (!seq.equals(vanilla)) {
                throw new IllegalStateException("visibility mismatch in reuse sequence at " + i);
            }
            checked++;
        }
        ChunkOptimization.setEnabled(false);
        return checked;
    }

    private static final class Measure {
        final double us;
        final double kb;

        Measure(double us, double kb) {
            this.us = us;
            this.kb = kb;
        }
    }

    private interface Runner {
        long run(Shape shape, int iterations);
    }

    private static long runVanilla(Shape shape, int iterations) {
        long sink = 0L;
        for (int i = 0; i < iterations; i++) {
            ChunkOcclusionDataBuilder builder = new ChunkOcclusionDataBuilder();
            fillVanilla(builder, shape);
            sink += builder.build().hashCode();
        }
        return sink;
    }

    private static long runAfter(Shape shape, int iterations, boolean enabled) {
        ChunkOptimization.setEnabled(enabled);
        long sink = 0L;
        for (int i = 0; i < iterations; i++) {
            AfterBuilder builder = new AfterBuilder();
            fillAfter(builder, shape);
            sink += builder.build().hashCode();
        }
        return sink;
    }

    private static Measure measure(Runner runner, Shape shape, ThreadMXBean mx, int warmup, int iterations, int rounds) {
        for (int i = 0; i < warmup; i++) {
            runner.run(shape, 20);
        }
        double[] times = new double[rounds];
        double[] bytes = new double[rounds];
        long sink = 0L;
        for (int r = 0; r < rounds; r++) {
            long t0 = System.nanoTime();
            long a0 = mx.getCurrentThreadAllocatedBytes();
            sink += runner.run(shape, iterations);
            long a1 = mx.getCurrentThreadAllocatedBytes();
            long t1 = System.nanoTime();
            times[r] = (t1 - t0) / 1000.0 / iterations;
            bytes[r] = (a1 - a0) / 1024.0 / iterations;
        }
        if (sink == Long.MIN_VALUE) {
            System.out.print("");
        }
        Arrays.sort(times);
        Arrays.sort(bytes);
        return new Measure(times[rounds / 2], bytes[rounds / 2]);
    }

    public static void main(String[] args) {
        int warmup = args.length > 0 ? Integer.parseInt(args[0]) : 200;
        int iterations = args.length > 1 ? Integer.parseInt(args[1]) : 1200;
        int rounds = args.length > 2 ? Integer.parseInt(args[2]) : 5;

        int checked = verifyEquivalence();
        System.out.println("equivalence: PASS (" + checked + " visibility matrices identical)");
        System.out.println("jdk: " + System.getProperty("java.version") + " os: "
                + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        System.out.println("warmup=" + warmup + " iterations=" + iterations + " rounds=" + rounds
                + " (median of rounds; allocations via ThreadMXBean current thread)");
        System.out.println("shape | vanilla_us | off_us | on_us | vanilla_kb | off_kb | on_kb | bfs_walks | speedup_time | saved_kb");
        ThreadMXBean mx = (ThreadMXBean) ManagementFactory.getThreadMXBean();

        double totalVanillaTime = 0.0;
        double totalOnTime = 0.0;
        double totalVanillaKb = 0.0;
        double totalOnKb = 0.0;
        double worstKbSaved = 0.0;
        double bestSpeedup = 0.0;

        for (int i = 0; i < SHAPE_NAMES.length; i++) {
            Shape shape = shape(i);
            long walks = 0L;
            ChunkOptimization.setEnabled(true);
            AfterBuilder probe = new AfterBuilder();
            fillAfter(probe, shape);
            probe.build();
            walks = probe.walks;

            Measure vanilla = measure((sh, it) -> runVanilla(sh, it), shape, mx, warmup, iterations, rounds);
            Measure off = measure((sh, it) -> runAfter(sh, it, false), shape, mx, warmup, iterations, rounds);
            Measure on = measure((sh, it) -> runAfter(sh, it, true), shape, mx, warmup, iterations, rounds);

            double speedup = vanilla.us / on.us;
            double savedKb = vanilla.kb - on.kb;
            totalVanillaTime += vanilla.us;
            totalOnTime += on.us;
            totalVanillaKb += vanilla.kb;
            totalOnKb += on.kb;
            worstKbSaved = Math.max(worstKbSaved, savedKb);
            bestSpeedup = Math.max(bestSpeedup, speedup);

            System.out.printf("%s | %.2f | %.2f | %.2f | %.3f | %.3f | %.3f | %d | %.3fx | %.3f%n",
                    SHAPE_NAMES[i], vanilla.us, off.us, on.us,
                    vanilla.kb, off.kb, on.kb, walks, speedup, savedKb);
        }
        System.out.printf("TOTAL | %.2f | - | %.2f | %.3f | - | %.3f | - | %.3fx | %.3f%n",
                totalVanillaTime, totalOnTime, totalVanillaKb, totalOnKb,
                totalVanillaTime / totalOnTime, totalVanillaKb - totalOnKb);
        System.out.printf("summary: best_time_speedup=%.3fx worst_saved_kb=%.3f%n", bestSpeedup, worstKbSaved);
        ChunkOptimization.setEnabled(false);
    }

    /**
     * Line-for-line copy of the 1.21.11 ChunkOcclusionDataBuilder. Both allocation sites in
     * getOpenFaces() match the two @Redirect handlers of MixinChunkOcclusionDataBuilder:
     * EnumSet.noneOf(Direction.class) becomes ChunkOcclusionScratch.faces() and
     * new IntArrayFIFOQueue() becomes ChunkOcclusionScratch.queue() when the module is on.
     */
    private static final class AfterBuilder {
        private static final int STEP_X = (int) Math.pow(16.0, 0.0);
        private static final int STEP_Z = (int) Math.pow(16.0, 1.0);
        private static final int STEP_Y = (int) Math.pow(16.0, 2.0);
        private static final int[] EDGE_POINTS = (int[]) Util.make(new int[1352], edgePoints -> {
            int i = 0;
            for (int l = 0; l < 16; l++) {
                for (int m = 0; m < 16; m++) {
                    for (int n = 0; n < 16; n++) {
                        if (l == 0 || l == 15 || m == 0 || m == 15 || n == 0 || n == 15) {
                            edgePoints[i++] = pack(l, m, n);
                        }
                    }
                }
            }
        });
        private final java.util.BitSet closed = new java.util.BitSet(4096);
        private int openCount = 4096;
        long walks;

        void markClosed(BlockPos pos) {
            this.closed.set(pack(pos), true);
            this.openCount--;
        }

        private static int pack(BlockPos pos) {
            return pack(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        }

        private static int pack(int x, int y, int z) {
            return x << 0 | y << 8 | z << 4;
        }

        ChunkOcclusionData build() {
            ChunkOcclusionData data = new ChunkOcclusionData();
            if (4096 - this.openCount < 256) {
                data.fill(true);
            } else if (this.openCount == 0) {
                data.fill(false);
            } else {
                for (int i : EDGE_POINTS) {
                    if (!this.closed.get(i)) {
                        data.addOpenEdgeFaces(this.getOpenFaces(i));
                    }
                }
            }
            return data;
        }

        private Set<Direction> getOpenFaces(int pos) {
            this.walks++;
            EnumSet<Direction> faces;
            IntArrayFIFOQueue queue;
            if (ChunkOptimization.isEnabled()) {
                faces = ChunkOcclusionScratch.faces();
                queue = ChunkOcclusionScratch.queue();
            } else {
                faces = EnumSet.noneOf(Direction.class);
                queue = new IntArrayFIFOQueue();
            }
            Set<Direction> set = faces;
            IntPriorityQueue intPriorityQueue = queue;
            intPriorityQueue.enqueue(pos);
            this.closed.set(pos, true);
            while (!intPriorityQueue.isEmpty()) {
                int i = intPriorityQueue.dequeueInt();
                this.addEdgeFaces(i, set);
                for (Direction direction : DIRECTIONS) {
                    int j = this.offset(i, direction);
                    if (j >= 0 && !this.closed.get(j)) {
                        this.closed.set(j, true);
                        intPriorityQueue.enqueue(j);
                    }
                }
            }
            return set;
        }

        private void addEdgeFaces(int pos, Set<Direction> openFaces) {
            int i = pos >> 0 & 15;
            if (i == 0) {
                openFaces.add(Direction.WEST);
            } else if (i == 15) {
                openFaces.add(Direction.EAST);
            }
            int j = pos >> 8 & 15;
            if (j == 0) {
                openFaces.add(Direction.DOWN);
            } else if (j == 15) {
                openFaces.add(Direction.UP);
            }
            int k = pos >> 4 & 15;
            if (k == 0) {
                openFaces.add(Direction.NORTH);
            } else if (k == 15) {
                openFaces.add(Direction.SOUTH);
            }
        }

        private int offset(int pos, Direction direction) {
            switch (direction) {
                case DOWN:
                    if ((pos >> 8 & 15) == 0) {
                        return -1;
                    }
                    return pos - STEP_Y;
                case UP:
                    if ((pos >> 8 & 15) == 15) {
                        return -1;
                    }
                    return pos + STEP_Y;
                case NORTH:
                    if ((pos >> 4 & 15) == 0) {
                        return -1;
                    }
                    return pos - STEP_Z;
                case SOUTH:
                    if ((pos >> 4 & 15) == 15) {
                        return -1;
                    }
                    return pos + STEP_Z;
                case WEST:
                    if ((pos >> 0 & 15) == 0) {
                        return -1;
                    }
                    return pos - STEP_X;
                case EAST:
                    if ((pos >> 0 & 15) == 15) {
                        return -1;
                    }
                    return pos + STEP_X;
                default:
                    return -1;
            }
        }
    }
}
