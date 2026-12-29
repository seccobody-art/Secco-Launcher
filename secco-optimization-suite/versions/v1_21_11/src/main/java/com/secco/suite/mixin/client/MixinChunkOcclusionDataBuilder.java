package com.secco.suite.mixin.client;

import com.secco.suite.core.ChunkOptimization;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.EnumSet;

/**
 * Minecraft 1.21.11 client hook for ChunkOcclusionDataBuilder.getOpenFaces(int).
 *
 * <p>Verified against the 1.21.11 Yarn-named bytecode (1.21.11+build.6). The private method
 * calls {@code EnumSet.noneOf(Direction.class)} once and {@code new IntArrayFIFOQueue()}
 * once per open edge voxel. When the chunk module is enabled, both come from a per-thread
 * scratch holder that is cleared before each walk. The BFS logic itself stays vanilla and
 * runs unchanged. When the module is disabled, both redirects return fresh objects exactly
 * as vanilla does.</p>
 */
@Mixin(ChunkOcclusionDataBuilder.class)
public class MixinChunkOcclusionDataBuilder {
    @Redirect(method = "getOpenFaces",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/EnumSet;noneOf(Ljava/lang/Class;)Ljava/util/EnumSet;"))
    private EnumSet<Direction> secco$openFaces(Class<Direction> elementType) {
        if (!ChunkOptimization.isEnabled()) {
            return EnumSet.noneOf(elementType);
        }
        return ChunkOcclusionScratch.faces();
    }

    @Redirect(method = "getOpenFaces",
            at = @At(value = "NEW",
                    target = "()Lit/unimi/dsi/fastutil/ints/IntArrayFIFOQueue;"))
    private IntArrayFIFOQueue secco$queue() {
        if (!ChunkOptimization.isEnabled()) {
            return new IntArrayFIFOQueue();
        }
        return ChunkOcclusionScratch.queue();
    }
}
