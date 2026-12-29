package com.secco.suite.fabric;

import com.secco.suite.core.SuiteCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder;
import net.minecraft.client.render.chunk.SectionBuilder;
import net.minecraft.client.sound.SoundManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Independent client entrypoint for Minecraft 1.21.11.
 *
 * <p>Only attaches timing callbacks. The particle hooks live in the 1.21.11 client
 * mixin config (MixinParticleManager / MixinSoundManager).</p>
 */
public final class SeccoSuiteClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("SeccoSuite");
    private static volatile boolean mixinCheckLogged;

    @Override
    public void onInitializeClient() {
        final SuiteCore core = SeccoSuiteFabricMod.getCore();
        if (core == null) {
            return;
        }
        LOGGER.info("[SeccoSuite] client entrypoint initialized: adapter=mc1.21.11");
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            core.onClientTickStart(System.nanoTime());
            if (!mixinCheckLogged && client.world != null) {
                mixinCheckLogged = true;
                logClientMixinCheck();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> core.onClientTickEnd(System.nanoTime()));
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> core.onClientStarted());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> core.onClientStopping());
        HudRenderCallback.EVENT.register((context, tickDelta) -> core.onFrame(System.nanoTime()));
    }

    /**
     * Stage 20 client runtime check: Mixin merges the secco$ members into the target
     * classes. Reflection on the loaded target classes shows whether the client mixin
     * config was applied. This does not change any particle behavior.
     */
    private static void logClientMixinCheck() {
        boolean particle = hasSeccoMember(ParticleManager.class);
        boolean sound = hasSeccoMember(SoundManager.class);
        LOGGER.info("[SeccoSuite] client mixin check: ParticleManager={} SoundManager={}",
                particle ? "APPLIED" : "MISSING", sound ? "APPLIED" : "MISSING");
        boolean chunkOcclusion = hasSeccoMember(ChunkOcclusionDataBuilder.class);
        LOGGER.info("[SeccoSuite] chunk mixin check: ChunkOcclusionDataBuilder={}",
                chunkOcclusion ? "APPLIED" : "MISSING");
        boolean sectionBuilder = hasSeccoMember(SectionBuilder.class);
        LOGGER.info("[SeccoSuite] chunk measurement mixin check: SectionBuilder={}",
                sectionBuilder ? "APPLIED" : "MISSING");
    }

    private static boolean hasSeccoMember(Class<?> type) {
        try {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().startsWith("secco$")) {
                    return true;
                }
            }
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().startsWith("secco$")) {
                    return true;
                }
            }
        } catch (Throwable throwable) {
            LOGGER.warn("[SeccoSuite] client mixin check failed for {}: {}",
                    type.getName(), throwable.toString());
        }
        return false;
    }
}
