package com.secco.suite.core;

import com.secco.suite.SuiteEnvironment;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SuiteCoreTest {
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

    @Test
    public void optimizationModuleIsBlockedWhenConflictIsInstalled() throws Exception {
        Path game = Files.createTempDirectory("secco-core-test");
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment env = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.20.1")
                .loaderVersion("0.20.1")
                .fabricApiVersion("0.92.13+1.20.1")
                .detectedMods(Collections.singletonMap("lithium", "0.27.0"))
                .build();
        SuiteCore core = new SuiteCore();
        core.initialize(env, LOG);
        final AtomicInteger enabled = new AtomicInteger();
        core.register(new SeccoModule() {
            @Override
            public ModuleDescriptor descriptor() {
                return ModuleDescriptor.builder("redstone-test", "Test Redstone", "0.1.0", ModuleKind.OPTIMIZATION)
                        .conflicts("lithium")
                        .build();
            }

            @Override
            public void onEnable(SuiteContext context) {
                enabled.incrementAndGet();
            }

            @Override
            public void onDisable() {
            }
        });
        core.start();

        String states = core.moduleStatesText();
        assertTrue(states.contains("diagnostics | ENABLED"));
        assertTrue(states.contains("benchmark | ENABLED"));
        assertTrue(states.contains("redstone-test | DISABLED_CONFLICT"));
        assertEquals(0, enabled.get());

        String blocked = core.setModuleEnabled("redstone-test", true);
        assertTrue(blocked.contains("blocked"));
        assertEquals(0, enabled.get());

        assertTrue(core.reportBenchmark().contains("no active benchmark session"));
        core.shutdown();
        assertTrue(Files.isRegularFile(configDir.resolve("config.properties")));
    }

    @Test
    public void safeModeLatchesAfterRepeatedFailures() throws Exception {
        Path dir = Files.createTempDirectory("secco-safe-test");
        SafeModeController safe = new SafeModeController(dir.resolve("safe-mode.properties"), LOG, 3);
        assertFalse(safe.isActive());
        safe.recordFailure("test", new IllegalStateException("boom"));
        safe.recordFailure("test", new IllegalStateException("boom"));
        assertFalse(safe.isActive());
        safe.recordFailure("test", new IllegalStateException("boom"));
        assertTrue(safe.isActive());

        SafeModeController reloaded = new SafeModeController(dir.resolve("safe-mode.properties"), LOG, 3);
        assertTrue(reloaded.isActive());
        assertEquals(3, reloaded.getFailures());
        reloaded.reset();
        assertFalse(new SafeModeController(dir.resolve("safe-mode.properties"), LOG, 3).isActive());
    }
}
