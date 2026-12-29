package com.secco.suite.mixin;

import com.secco.suite.profile.ProfilerHooks;
import com.secco.suite.profile.SubsystemProfiler;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** 1.21.11 hooks for ServerWorld.tick(BooleanSupplier), tickEntity(Entity) and tickChunk(WorldChunk, int). */
@Mixin(ServerWorld.class)
public class MixinServerWorld {
    @Inject(method = "tick", at = @At("HEAD"))
    private void secco$worldTickStart(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.WORLD);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void secco$worldTickEnd(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.WORLD);
    }

    @Inject(method = "tickEntity", at = @At("HEAD"))
    private void secco$entityTickStart(Entity entity, CallbackInfo ci) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.ENTITY);
    }

    @Inject(method = "tickEntity", at = @At("RETURN"))
    private void secco$entityTickEnd(Entity entity, CallbackInfo ci) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.ENTITY);
    }

    @Inject(method = "tickChunk", at = @At("HEAD"))
    private void secco$chunkTickStart(WorldChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.CHUNK);
    }

    @Inject(method = "tickChunk", at = @At("RETURN"))
    private void secco$chunkTickEnd(WorldChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.CHUNK);
    }
}
