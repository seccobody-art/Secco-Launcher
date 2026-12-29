package com.secco.suite.fabric;

import com.secco.suite.core.SuiteCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/** Client entrypoint for 1.21.1: frame timing and client tick timing. */
public final class SeccoSuiteClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        final SuiteCore core = SeccoSuiteFabricMod.getCore();
        if (core == null) {
            return;
        }
        ClientTickEvents.START_CLIENT_TICK.register(client -> core.onClientTickStart(System.nanoTime()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> core.onClientTickEnd(System.nanoTime()));
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> core.onClientStarted());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> core.onClientStopping());
        HudRenderCallback.EVENT.register((context, tickDelta) -> core.onFrame(System.nanoTime()));
    }
}
