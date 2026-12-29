package com.secco.suite.module;

import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.ParticleTickOptimization;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;

/**
 * Particle Optimization Module.
 *
 * Reuses the temporary dead-emitter list in ParticleManager.tick() instead of allocating
 * a new ArrayList (and its backing array) on every tick that has active emitters.
 * Spawn order, particle update order, emitter removal semantics, queue capacity and
 * concurrent-modification behaviour are unchanged. The list is cleared right after
 * removeAll(), so it keeps no references between ticks.
 */
public final class ParticleOptimizationModule implements SeccoModule {
    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("particle", "Secco Particle Optimization", "0.1.0", ModuleKind.OPTIMIZATION)
            .defaultEnabled(true)
            .conflicts("lithium", "modernfix", "ferritecore")
            .build();

    private SuiteContext context;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public synchronized void onEnable(SuiteContext context) {
        this.context = context;
        ParticleTickOptimization.setEnabled(true);
        context.getDiagnostics().event("module_enabled",
                "module=particle change=emitter_scratch_reuse", true);
        context.getLog().info("Particle optimization module enabled: emitter scratch-list reuse.");
    }

    @Override
    public synchronized void onDisable() {
        ParticleTickOptimization.setEnabled(false);
        if (context != null) {
            context.getDiagnostics().event("module_disabled",
                    "module=particle change=emitter_scratch_reuse", true);
        }
    }
}
