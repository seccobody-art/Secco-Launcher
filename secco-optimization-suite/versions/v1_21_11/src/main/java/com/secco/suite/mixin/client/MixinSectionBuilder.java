package com.secco.suite.mixin.client;

import com.mojang.blaze3d.systems.VertexSorter;
import com.secco.suite.bench.ChunkRebuildTiming;
import net.minecraft.client.render.chunk.BlockBufferAllocatorStorage;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.client.render.chunk.SectionBuilder;
import net.minecraft.util.math.ChunkSectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stage 24 measurement hook for Minecraft 1.21.11. It times SectionBuilder.build on the
 * calling worker thread while a benchmark session is active. It does not change the build
 * logic, render data or chunk data; when no session is active the hook does one volatile
 * read in begin and returns immediately in end.
 */
@Mixin(SectionBuilder.class)
public class MixinSectionBuilder {
    @Inject(method = "build", at = @At("HEAD"))
    private void secco$chunkRebuildStart(ChunkSectionPos sectionPos, ChunkRendererRegion renderRegion,
                                         VertexSorter vertexSorter, BlockBufferAllocatorStorage allocatorStorage,
                                         CallbackInfoReturnable<SectionBuilder.RenderData> cir) {
        ChunkRebuildTiming.begin();
    }

    @Inject(method = "build", at = @At("RETURN"))
    private void secco$chunkRebuildEnd(ChunkSectionPos sectionPos, ChunkRendererRegion renderRegion,
                                       VertexSorter vertexSorter, BlockBufferAllocatorStorage allocatorStorage,
                                       CallbackInfoReturnable<SectionBuilder.RenderData> cir) {
        ChunkRebuildTiming.end();
    }
}
