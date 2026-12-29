package com.secco.suite.mixin.client;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import net.minecraft.util.math.Direction;

import java.util.EnumSet;

/**
 * Per-thread scratch containers for {@code ChunkOcclusionDataBuilder.getOpenFaces(int)}.
 *
 * <p>One instance per builder thread. Both containers are cleared before every breadth-first
 * walk, so no direction or voxel position survives from one walk to the next. Voice queue
 * backing storage is bounded by the 16x16x16 section size (at most 4096 voxels).</p>
 */
public final class ChunkOcclusionScratch {
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private ChunkOcclusionScratch() {
    }

    public static EnumSet<Direction> faces() {
        Scratch scratch = SCRATCH.get();
        scratch.faces.clear();
        return scratch.faces;
    }

    public static IntArrayFIFOQueue queue() {
        Scratch scratch = SCRATCH.get();
        scratch.queue.clear();
        return scratch.queue;
    }

    private static final class Scratch {
        final EnumSet<Direction> faces = EnumSet.noneOf(Direction.class);
        final IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
    }
}
