package com.secco.suite.mixin.client;

import com.secco.suite.core.ParticleTickOptimization;
import com.secco.suite.profile.ProfilerHooks;
import com.secco.suite.profile.SubsystemProfiler;
import net.minecraft.client.particle.EmitterParticle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;

/**
 * Minecraft 1.21.11 client hook for ParticleManager.tick().
 *
 * <p>Verified against the 1.21.11 Yarn-named bytecode (1.21.11+build.6). The method has
 * the same shape as before: Queue&lt;EmitterParticle&gt; newEmitterParticles,
 * Lists.newArrayList(), Queue.iterator(), EmitterParticle.tick()/isAlive(),
 * List.add(Object) and Queue.removeAll(Collection). The hook does not change the
 * optimization algorithm; it only reads ParticleTickOptimization.isEnabled().</p>
 */
@Mixin(ParticleManager.class)
public class MixinParticleManager {
    @Unique
    private ArrayList<EmitterParticle> secco$emitterScratch;

    @Unique
    private boolean secco$emitterScratchInUse;

    @Unique
    private int secco$emitterScratchNested;

    @Inject(method = "tick", at = @At("HEAD"))
    private void secco$particleTickStart(CallbackInfo ci) {
        ProfilerHooks.begin(SubsystemProfiler.Subsystem.PARTICLE);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void secco$particleTickEnd(CallbackInfo ci) {
        ProfilerHooks.end(SubsystemProfiler.Subsystem.PARTICLE);
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lcom/google/common/collect/Lists;newArrayList()Ljava/util/ArrayList;"))
    private ArrayList<EmitterParticle> secco$emitterScratchList() {
        // A reentrant tick on the same ParticleManager must not share the outer scratch list.
        if (secco$emitterScratchInUse) {
            ArrayList<EmitterParticle> fallback = new ArrayList<EmitterParticle>();
            secco$emitterScratchNested++;
            return fallback;
        }
        if (!ParticleTickOptimization.isEnabled()) {
            return new ArrayList<EmitterParticle>();
        }
        ArrayList<EmitterParticle> list = secco$emitterScratch;
        if (list == null) {
            list = new ArrayList<EmitterParticle>();
            secco$emitterScratch = list;
        }
        list.clear();
        secco$emitterScratchInUse = true;
        return list;
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/Queue;iterator()Ljava/util/Iterator;"))
    private Iterator<EmitterParticle> secco$emitterIterator(Queue<EmitterParticle> queue) {
        try {
            return queue.iterator();
        } catch (Throwable throwable) {
            secco$clearScratchOnFailure();
            ParticleTickOptimization.rethrowUnchecked(throwable);
            return null;
        }
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/Queue;removeAll(Ljava/util/Collection;)Z"))
    private boolean secco$removeDeadEmitters(Queue<EmitterParticle> queue,
                                             Collection<?> deadEmitters) {
        try {
            return queue.removeAll(deadEmitters);
        } finally {
            ArrayList<EmitterParticle> scratch = secco$emitterScratch;
            if (scratch != null && deadEmitters == scratch) {
                scratch.clear();
                secco$emitterScratchInUse = false;
            } else if (secco$emitterScratchInUse && secco$emitterScratchNested > 0) {
                secco$emitterScratchNested--;
            }
        }
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/Iterator;hasNext()Z"))
    private boolean secco$emitterIteratorHasNext(Iterator<EmitterParticle> iterator) {
        try {
            return iterator.hasNext();
        } catch (Throwable throwable) {
            secco$clearScratchOnFailure();
            ParticleTickOptimization.rethrowUnchecked(throwable);
            return false;
        }
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/Iterator;next()Ljava/lang/Object;"))
    private Object secco$emitterIteratorNext(Iterator<EmitterParticle> iterator) {
        try {
            return iterator.next();
        } catch (Throwable throwable) {
            secco$clearScratchOnFailure();
            ParticleTickOptimization.rethrowUnchecked(throwable);
            return null;
        }
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/EmitterParticle;tick()V"))
    private void secco$tickEmitter(EmitterParticle emitter) {
        try {
            emitter.tick();
        } catch (Throwable throwable) {
            secco$clearScratchOnFailure();
            ParticleTickOptimization.rethrowUnchecked(throwable);
        }
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/EmitterParticle;isAlive()Z"))
    private boolean secco$isEmitterAlive(EmitterParticle emitter) {
        try {
            return emitter.isAlive();
        } catch (Throwable throwable) {
            secco$clearScratchOnFailure();
            ParticleTickOptimization.rethrowUnchecked(throwable);
            return false;
        }
    }

    @Redirect(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
    private boolean secco$addDeadEmitter(List<EmitterParticle> list, Object emitter) {
        try {
            return list.add((EmitterParticle) emitter);
        } catch (Throwable throwable) {
            secco$clearScratchOnFailure();
            ParticleTickOptimization.rethrowUnchecked(throwable);
            return false;
        }
    }

    @Unique
    private void secco$clearScratchOnFailure() {
        if (secco$emitterScratchNested > 0) {
            secco$emitterScratchNested--;
            return;
        }
        ArrayList<EmitterParticle> scratch = secco$emitterScratch;
        if (scratch != null) {
            scratch.clear();
        }
        secco$emitterScratchInUse = false;
    }
}
