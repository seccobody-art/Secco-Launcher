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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class Stage4ModuleTest {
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
    public void memoryModuleSamplesOnCadence() throws Exception {
        Path game = Files.createTempDirectory("secco-memory-test");
        SuiteContext context = createContext(game);
        MemoryOptimizationModule module = new MemoryOptimizationModule();
        module.onEnable(context);
        ThrottleFlags.reset();

        for (int i = 1; i <= 25; i++) {
            module.onServerTickStart((long) i * 1_000_000L);
        }
        assertTrue(module.getSampleCount() >= 1);
        assertTrue(module.getSampleCount() <= 64);
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void memoryModuleBoundedSamples() throws Exception {
        Path game = Files.createTempDirectory("secco-memory-bounded-test");
        SuiteContext context = createContext(game);
        MemoryOptimizationModule module = new MemoryOptimizationModule();
        module.onEnable(context);

        for (int i = 1; i <= 200; i++) {
            module.onServerTickStart((long) i * 1_000_000L);
        }
        assertTrue(module.getSampleCount() <= 64);
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void entityModuleMeasuresTicks() throws Exception {
        Path game = Files.createTempDirectory("secco-entity-test");
        SuiteContext context = createContext(game);
        EntityOptimizationModule module = new EntityOptimizationModule();
        module.onEnable(context);
        ThrottleFlags.reset();

        module.onServerTickStart(0L);
        module.onServerTickEnd(5_000_000L);
        assertEquals(1L, module.getTickCount());
        assertTrue(module.getMaxTickMs() >= 0L);
        assertFalse(module.isHeavy());

        // heavy tick
        module.onServerTickStart(0L);
        module.onServerTickEnd(25_000_000L);
        assertTrue(module.isHeavy());
        assertEquals(1L, module.getHeavyTickCount());
        assertTrue(ThrottleFlags.isThrottled());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void entityModuleBoundedSamples() throws Exception {
        Path game = Files.createTempDirectory("secco-entity-bounded-test");
        SuiteContext context = createContext(game);
        EntityOptimizationModule module = new EntityOptimizationModule();
        module.onEnable(context);

        for (int i = 0; i < 100; i++) {
            module.onServerTickStart(0L);
            module.onServerTickEnd((long) (i + 1) * 1_000_000L);
        }
        assertEquals(100L, module.getTickCount());
        assertTrue(module.getSampleCount() <= 64);
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void logicModuleMeasuresTicks() throws Exception {
        Path game = Files.createTempDirectory("secco-logic-test");
        SuiteContext context = createContext(game);
        LogicOptimizationModule module = new LogicOptimizationModule();
        module.onEnable(context);
        ThrottleFlags.reset();

        module.onServerTickStart(0L);
        module.onServerTickEnd(5_000_000L);
        assertEquals(1L, module.getTickCount());
        assertFalse(module.isHeavy());

        module.onServerTickStart(0L);
        module.onServerTickEnd(30_000_000L);
        assertTrue(module.isHeavy());
        assertEquals(1L, module.getHeavyTickCount());
        assertTrue(ThrottleFlags.isThrottled());
        module.onDisable();
        ThrottleFlags.reset();
    }

    @Test
    public void logicModuleBoundedSamples() throws Exception {
        Path game = Files.createTempDirectory("secco-logic-bounded-test");
        SuiteContext context = createContext(game);
        LogicOptimizationModule module = new LogicOptimizationModule();
        module.onEnable(context);

        for (int i = 0; i < 100; i++) {
            module.onServerTickStart(0L);
            module.onServerTickEnd((long) (i + 1) * 1_000_000L);
        }
        assertEquals(100L, module.getTickCount());
        assertTrue(module.getSampleCount() <= 64);
        module.onDisable();
        ThrottleFlags.reset();
    }
}