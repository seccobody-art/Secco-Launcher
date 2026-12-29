package com.secco.suite.module;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.core.ChunkOptimization;
import com.secco.suite.core.SuiteCore;
import com.secco.suite.core.SuiteLog;
import org.junit.After;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Toggle and conflict-gate tests for the Stage 23 Chunk Optimization Module. */
public class ChunkOptimizationModuleTest {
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

    @After
    public void resetFlag() {
        ChunkOptimization.setEnabled(false);
    }

    private SuiteEnvironment environment(Path game, String... mods) throws Exception {
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment.Builder builder = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.21.11");
        if (mods.length > 0) {
            java.util.Map<String, String> detected = new java.util.HashMap<String, String>();
            for (String mod : mods) {
                detected.put(mod, "1.0.0");
            }
            builder.detectedMods(detected);
        }
        return builder.build();
    }

    @Test
    public void moduleEnablesAndDisablesRuntimeFlag() throws Exception {
        Path game = Files.createTempDirectory("secco-chunk-toggle");
        SuiteCore core = new SuiteCore();
        core.initialize(environment(game), LOG);
        core.start();

        assertTrue(core.moduleStatesText().contains("chunk | ENABLED"));
        assertTrue(ChunkOptimization.isEnabled());

        assertTrue(core.setModuleEnabled("chunk", false).contains("disabled"));
        assertFalse(ChunkOptimization.isEnabled());
        core.shutdown();
        assertFalse(ChunkOptimization.isEnabled());
    }

    @Test
    public void moduleIsBlockedByConflictGate() throws Exception {
        for (String mod : new String[]{"sodium", "embeddium", "sedium"}) {
            Path game = Files.createTempDirectory("secco-chunk-conflict-" + mod);
            SuiteCore core = new SuiteCore();
            core.initialize(environment(game, mod), LOG);
            core.start();

            assertTrue(mod, core.moduleStatesText().contains("chunk | DISABLED_CONFLICT"));
            assertFalse(mod, ChunkOptimization.isEnabled());
            assertTrue(mod, core.setModuleEnabled("chunk", true).contains("blocked"));
            assertFalse(mod, ChunkOptimization.isEnabled());
            core.shutdown();
        }
    }
}
