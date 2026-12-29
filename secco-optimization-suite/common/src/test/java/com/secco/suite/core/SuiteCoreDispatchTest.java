package com.secco.suite.core;

import com.secco.suite.SuiteEnvironment;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Stage 21 tests for the per-hook dispatch cache in SuiteCore. The cache may only skip
 * modules that use the no-op default hook; every real override must still be called in
 * the same order and with the same values, and module toggles must refresh the cache.
 */
public class SuiteCoreDispatchTest {
    private static final SuiteLog LOG = new SuiteLog() {
        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }

        @Override
        public void error(String message, Throwable error) {
        }
    };

    private SuiteEnvironment environment(Path game) {
        Path configDir = game.resolve("config").resolve("secco-suite");
        return new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.21.11")
                .build();
    }

    @Test
    public void overriddenHooksAreCalledWithSameValuesAndNoOpModulesAreNotNeeded() throws Exception {
        Path game = Files.createTempDirectory("secco-dispatch-hooks");
        SuiteCore core = new SuiteCore();
        core.initialize(environment(game), LOG);

        final AtomicInteger frameCalls = new AtomicInteger();
        final AtomicInteger clientStartCalls = new AtomicInteger();
        final AtomicInteger clientEndCalls = new AtomicInteger();
        final AtomicInteger serverStartCalls = new AtomicInteger();
        final AtomicInteger serverEndCalls = new AtomicInteger();
        final AtomicInteger chunkCalls = new AtomicInteger();
        final long[] lastValues = new long[6];
        final int[] lastDimension = new int[1];

        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("dispatch-full", "Dispatch Full", "0.1.0", ModuleKind.INFRASTRUCTURE)
                        .build();
            }

            @Override
            public void onEnable(SuiteContext context) {
            }

            @Override
            public void onDisable() {
            }

            @Override
            public void onFrame(long nanoTime) {
                frameCalls.incrementAndGet();
                lastValues[0] = nanoTime;
            }

            @Override
            public void onClientTickStart(long nanoTime) {
                clientStartCalls.incrementAndGet();
                lastValues[1] = nanoTime;
            }

            @Override
            public void onClientTickEnd(long nanoTime) {
                clientEndCalls.incrementAndGet();
                lastValues[2] = nanoTime;
            }

            @Override
            public void onServerTickStart(long nanoTime) {
                serverStartCalls.incrementAndGet();
                lastValues[3] = nanoTime;
            }

            @Override
            public void onServerTickEnd(long nanoTime) {
                serverEndCalls.incrementAndGet();
                lastValues[4] = nanoTime;
            }

            @Override
            public void onChunkLoad(long chunkKey, int dimensionId) {
                chunkCalls.incrementAndGet();
                lastValues[5] = chunkKey;
                lastDimension[0] = dimensionId;
            }
        });
        // A module with no hook overrides: the cache must not route calls to it.
        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("dispatch-noop", "Dispatch Noop", "0.1.0", ModuleKind.INFRASTRUCTURE)
                        .build();
            }

            @Override
            public void onEnable(SuiteContext context) {
            }

            @Override
            public void onDisable() {
            }
        });
        // A module that only overrides the legacy no-argument chunk hook must still be called.
        final AtomicInteger legacyChunkCalls = new AtomicInteger();
        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("dispatch-legacy-chunk", "Dispatch Legacy Chunk", "0.1.0",
                        ModuleKind.INFRASTRUCTURE).build();
            }

            @Override
            public void onEnable(SuiteContext context) {
            }

            @Override
            public void onDisable() {
            }

            @Override
            public void onChunkLoad() {
                legacyChunkCalls.incrementAndGet();
            }
        });

        core.start();

        core.onFrame(11L);
        core.onClientTickStart(22L);
        core.onClientTickEnd(33L);
        core.onServerTickStart(44L);
        core.onServerTickEnd(55L);
        core.onChunkLoad(66L, 2);

        assertEquals(1, frameCalls.get());
        assertEquals(22L, lastValues[1]);
        assertEquals(33L, lastValues[2]);
        assertEquals(44L, lastValues[3]);
        assertEquals(55L, lastValues[4]);
        assertEquals(1, serverStartCalls.get());
        assertEquals(1, clientStartCalls.get());
        assertEquals(1, clientEndCalls.get());
        assertEquals(11L, lastValues[0]);
        assertEquals(66L, lastValues[5]);
        assertEquals(2, lastDimension[0]);
        assertTrue(chunkCalls.get() >= 1);
        assertEquals(1, legacyChunkCalls.get());
        core.shutdown();
    }

    @Test
    public void toggleRefreshesHookCache() throws Exception {
        Path game = Files.createTempDirectory("secco-dispatch-toggle");
        SuiteCore core = new SuiteCore();
        core.initialize(environment(game), LOG);
        final AtomicInteger frameCalls = new AtomicInteger();
        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("dispatch-toggle", "Dispatch Toggle", "0.1.0",
                        ModuleKind.INFRASTRUCTURE).build();
            }

            @Override
            public void onEnable(SuiteContext context) {
            }

            @Override
            public void onDisable() {
            }

            @Override
            public void onFrame(long nanoTime) {
                frameCalls.incrementAndGet();
            }
        });
        core.start();

        core.onFrame(1L);
        assertEquals(1, frameCalls.get());
        assertTrue(core.setModuleEnabled("dispatch-toggle", false).contains("disabled"));
        core.onFrame(2L);
        assertEquals(1, frameCalls.get());
        assertTrue(core.setModuleEnabled("dispatch-toggle", true).contains("ENABLED"));
        core.onFrame(3L);
        assertEquals(2, frameCalls.get());
        core.shutdown();
    }

    @Test
    public void failingModuleStillGetsIsolatedByHookCache() throws Exception {
        Path game = Files.createTempDirectory("secco-dispatch-fail");
        SuiteCore core = new SuiteCore();
        core.initialize(environment(game), LOG);
        final AtomicInteger healthyCalls = new AtomicInteger();
        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("dispatch-failing", "Dispatch Failing", "0.1.0",
                        ModuleKind.INFRASTRUCTURE).build();
            }

            @Override
            public void onEnable(SuiteContext context) {
            }

            @Override
            public void onDisable() {
            }

            @Override
            public void onFrame(long nanoTime) {
                throw new IllegalStateException("dispatch failure");
            }
        });
        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("dispatch-healthy", "Dispatch Healthy", "0.1.0",
                        ModuleKind.INFRASTRUCTURE).build();
            }

            @Override
            public void onEnable(SuiteContext context) {
            }

            @Override
            public void onDisable() {
            }

            @Override
            public void onFrame(long nanoTime) {
                healthyCalls.incrementAndGet();
            }
        });
        core.start();

        core.onFrame(1L);
        core.onFrame(2L);
        assertTrue(core.moduleStatesText().contains("dispatch-failing | FAILED"));
        assertEquals(2, healthyCalls.get());
        core.shutdown();
    }
}
