package com.secco.suite.mixin;

import com.secco.suite.profile.ProfilerHooks;
import com.secco.suite.profile.SubsystemProfiler;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.11 hook for World.tickBlockEntities(). */
@Mixin(World.class)
public class MixinWorld {
    @Inject(method = "tickBlockEntities", at = @At("HEAD"))
    private void secco$blockEntityTickStart(CallbackInfo ci) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.BLOCK_ENTITY);
    }

    @Inject(method = "tickBlockEntities", at = @At("RETURN"))
    private void secco$blockEntityTickEnd(CallbackInfo ci) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.BLOCK_ENTITY);
    }
}
