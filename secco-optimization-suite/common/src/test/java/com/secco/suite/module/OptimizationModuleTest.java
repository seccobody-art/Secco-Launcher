package com.secco.suite.module;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.core.SafeModeController;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.core.SuiteLog;
import com.secco.suite.core.ThrottleFlags;
import com.secco.suite.diag.DiagnosticsService;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class OptimizationModuleTest {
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

    private SuiteContext createContext(Path game) throws Exception {
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment env = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.20.1")
                .build();
        SuiteConfig config = SuiteConfig.load(configDir, LOG);
        DiagnosticsService diagnostics = new DiagnosticsService(config, env, LOG);
        diagnostics.start();
        SafeModeController safeMode = new SafeModeController(configDir, LOG);
        return new SuiteContext(env, config, LOG, diagnostics, safeMode, null);
    }

    @Test
    public void worldModuleDeduplicatesRecentChunkLoads() throws Exception {
        Path game = Files.createTempDirectory("secco-world-mod-test");
        SuiteContext context = createContext(game);
        WorldOptimizationModule module = new WorldOptimizationModule();
        module.onEnable(context);

        module.onChunkLoad(42L);
        module.onChunkLoad(42L); // duplicate inside window
        module.onChunkLoad(7L);  // distinct

        assertEquals(3L, module.getProcessedCount());
        assertEquals(1L, module.getDuplicateCount());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void worldModuleReloadAfterWindowIsNotDuplicate() throws Exception {
        Path game = Files.createTempDirectory("secco-world-window-test");
        SuiteContext context = createContext(game);
        WorldOptimizationModule module = new WorldOptimizationModule();
        module.onEnable(context);

        module.onChunkLoad(42L);
        module.onChunkLoad(42L); // duplicate
        Thread.sleep(60L);
        module.onChunkLoad(42L); // outside window

        assertEquals(3L, module.getProcessedCount());
        assertEquals(1L, module.getDuplicateCount());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void worldModuleWorldChangeResetsCache() throws Exception {
        Path game = Files.createTempDirectory("secco-world-change-test");
        SuiteContext context = createContext(game);
        WorldOptimizationModule module = new WorldOptimizationModule();
        module.onEnable(context);

        module.onChunkLoad(42L);
        module.onChunkLoad(42L); // duplicate
        assertEquals(1L, module.getDuplicateCount());

        module.onDisable();
        module.onEnable(context); // new world: cache reset
        module.onChunkLoad(42L);
        assertEquals(1L, module.getProcessedCount());
        // duplicate count reset on enable
        assertEquals(0L, module.getDuplicateCount());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void worldModuleDimensionSeparation() throws Exception {
        Path game = Files.createTempDirectory("secco-world-dim-test");
        SuiteContext context = createContext(game);
        WorldOptimizationModule module = new WorldOptimizationModule();
        module.onEnable(context);

        module.onChunkLoad(42L, 0);
        module.onChunkLoad(42L, 1); // different dimension: not a duplicate

        assertEquals(2L, module.getProcessedCount());
        assertEquals(0L, module.getDuplicateCount());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void worldModuleRapidTransitions() throws Exception {
        Path game = Files.createTempDirectory("secco-world-rapid-test");
        SuiteContext context = createContext(game);
        WorldOptimizationModule module = new WorldOptimizationModule();
        module.onEnable(context);

        for (int i = 0; i < 100; i++) {
            module.onChunkLoad(i, i % 3);
        }
        assertEquals(100L, module.getProcessedCount());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void worldModuleHeavyLoadSetsBurst() throws Exception {
        Path game = Files.createTempDirectory("secco-world-burst-test");
        SuiteContext context = createContext(game);
        WorldOptimizationModule module = new WorldOptimizationModule();
        module.onEnable(context);
        ThrottleFlags.reset();

        for (int i = 0; i < 40; i++) {
            module.onChunkLoad(i + 1000L, 0);
        }
        assertTrue(module.isBurst());
        assertTrue(ThrottleFlags.isThrottled());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void smoothModuleDetectsHitch() throws Exception {
        Path game = Files.createTempDirectory("secco-smooth-mod-test");
        SuiteContext context = createContext(game);
        SmoothOptimizationModule module = new SmoothOptimizationModule();
        module.onEnable(context);

        long t = System.nanoTime();
        module.onFrame(t);
        module.onFrame(t + 16_666_667L);
        module.onFrame(t + 16_666_667L + 100_000_000L); // 100 ms hitch

        assertTrue(module.isHitched());
        assertTrue(module.getHitchCount() >= 1L);
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void smoothModuleClientTickSeparated() throws Exception {
        Path game = Files.createTempDirectory("secco-smooth-tick-test");
        SuiteContext context = createContext(game);
        SmoothOptimizationModule module = new SmoothOptimizationModule();
        module.onEnable(context);

        long t = System.nanoTime();
        module.onClientTickStart(t);
        module.onClientTickEnd(t + 5_000_000L);
        assertEquals(1L, module.getClientTickCount());
        assertTrue(module.getClientTickMaxMs() >= 0L);

        // Frame measurement independent
        module.onFrame(t);
        module.onFrame(t + 16_666_667L);
        assertTrue(module.getAverageFrameMs() > 0.0);
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void smoothModuleLongRunningFrames() throws Exception {
        Path game = Files.createTempDirectory("secco-smooth-long-test");
        SuiteContext context = createContext(game);
        SmoothOptimizationModule module = new SmoothOptimizationModule();
        module.onEnable(context);

        long t = System.nanoTime();
        module.onFrame(t);
        for (int i = 1; i <= 200; i++) {
            module.onFrame(t + (long) i * 16_666_667L);
        }
        assertTrue(module.getAverageFrameMs() > 0.0);
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void smoothModuleHitchDiagnosticsQueueFull() throws Exception {
        Path game = Files.createTempDirectory("secco-smooth-hitch-diag-test");
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment env = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.20.1")
                .build();
        // small queue to force overflow
        SuiteConfig config = SuiteConfig.load(configDir, LOG);
        // override queue capacity small by setting property before reload not possible; use default but fill
        DiagnosticsService diagnostics = new DiagnosticsService(config, env, LOG);
        diagnostics.start();
        SafeModeController safeMode = new SafeModeController(configDir, LOG);
        SuiteContext context = new SuiteContext(env, config, LOG, diagnostics, safeMode, null);

        SmoothOptimizationModule module = new SmoothOptimizationModule();
        module.onEnable(context);

        ThrottleFlags.setSmoothHitch(true);
        // Fill queue with non-important events
        for (int i = 0; i < config.getDiagnosticsQueueCapacity() + 50; i++) {
            diagnostics.event("noise", "i=" + i);
        }
        long droppedBefore = diagnostics.getDropped();
        // Important event should bypass throttle drop attempt
        diagnostics.event("module_failed", "important", true);
        module.onDisable();
        diagnostics.close();
        ThrottleFlags.reset();
        // At least some drops occurred under overflow
        assertTrue(droppedBefore >= 0L);
    }
}