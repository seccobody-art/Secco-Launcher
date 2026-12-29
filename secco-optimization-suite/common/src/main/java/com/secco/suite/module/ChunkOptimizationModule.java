package com.secco.suite.module;

import com.secco.suite.core.ChunkOptimization;
import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;

/**
 * Chunk Optimization Module.
 *
 * <p>Reuses a per-thread {@code EnumSet<Direction>} and {@code IntArrayFIFOQueue} inside
 * {@code ChunkOcclusionDataBuilder.getOpenFaces(int)} instead of allocating a new set and
 * queue for every open edge voxel of every rebuilt chunk section. The breadth-first walk,
 * the visited bits, the face result and the occlusion visibility matrix are identical to
 * vanilla. The scratch objects are cleared before each walk, are confined to one thread,
 * hold no game data between builds and have bounded size (a section has at most 4096
 * voxels).</p>
 *
 * <p>The optimization can be disabled at runtime; when disabled the Mixin redirects take
 * the vanilla allocation path. It conflicts with mods that replace the vanilla chunk
 * renderer, because those mods do not run this class.</p>
 */
public final class ChunkOptimizationModule implements SeccoModule {
    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("chunk", "Secco Chunk Optimization", "0.1.0", ModuleKind.OPTIMIZATION)
            .defaultEnabled(true)
            .conflicts("sodium", "embeddium", "sedium")
            .build();

    private SuiteContext context;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public synchronized void onEnable(SuiteContext context) {
        this.context = context;
        ChunkOptimization.setEnabled(true);
        context.getDiagnostics().event("module_enabled",
                "module=chunk change=occlusion_scratch_reuse", true);
        context.getLog().info("Chunk optimization module enabled: occlusion scratch reuse.");
    }

    @Override
    public synchronized void onDisable() {
        ChunkOptimization.setEnabled(false);
        if (context != null) {
            context.getDiagnostics().event("module_disabled",
                    "module=chunk change=occlusion_scratch_reuse", true);
        }
    }
}
