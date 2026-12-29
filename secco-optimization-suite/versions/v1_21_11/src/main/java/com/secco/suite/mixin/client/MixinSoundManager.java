package com.secco.suite.mixin.client;

import com.secco.suite.profile.ProfilerHooks;
import com.secco.suite.profile.SubsystemProfiler;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.11 client hook for SoundManager.tick(boolean). */
@Mixin(SoundManager.class)
public class MixinSoundManager {
    @Inject(method = "tick", at = @At("HEAD"))
    private void secco$soundTickStart(boolean paused, CallbackInfo ci) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.SOUND);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void secco$soundTickEnd(boolean paused, CallbackInfo ci) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.SOUND);
    }
}
