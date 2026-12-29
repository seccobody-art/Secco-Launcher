package com.secco.suite.mixin;

import com.secco.suite.profile.ProfilerHooks;
import com.secco.suite.profile.SubsystemProfiler;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathNodeNavigator;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.ChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/** 1.21.11 hook for PathNodeNavigator.findPathToAny(ChunkCache, MobEntity, Set, float, int, float). */
@Mixin(PathNodeNavigator.class)
public class MixinPathNodeNavigator {
    @Inject(method = "findPathToAny", at = @At("HEAD"))
    private void secco$pathStart(ChunkCache chunkCache, MobEntity entity, Set<BlockPos> targetPositions,
                                 float followRange, int distance, float rangeMultiplier,
                                 CallbackInfoReturnable<Path> cir) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.PATHFINDING);
    }

    @Inject(method = "findPathToAny", at = @At("RETURN"))
    private void secco$pathEnd(ChunkCache chunkCache, MobEntity entity, Set<BlockPos> targetPositions,
                               float followRange, int distance, float rangeMultiplier,
                               CallbackInfoReturnable<Path> cir) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.PATHFINDING);
    }
}
