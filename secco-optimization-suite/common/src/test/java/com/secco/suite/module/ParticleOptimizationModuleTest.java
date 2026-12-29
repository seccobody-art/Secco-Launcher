package com.secco.suite.module;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.core.ParticleTickOptimization;
import com.secco.suite.core.SuiteCore;
import com.secco.suite.core.SuiteLog;
import org.junit.After;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Toggle and conflict-gate tests for the Stage 12 Particle Optimization Module. */
public class ParticleOptimizationModuleTest {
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
        ParticleTickOptimization.setEnabled(false);
    }

    private SuiteEnvironment environment(Path game, String... mods) throws Exception {
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment.Builder builder = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.20.1");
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
    public void moduleIsBlockedByConflictGate() throws Exception {
        Path game = Files.createTempDirectory("secco-particle-conflict");
        SuiteCore core = new SuiteCore();
        core.initialize(environment(game, "lithium"), LOG);
        core.start();

        assertTrue(core.moduleStatesText().contains("particle | DISABLED_CONFLICT"));
        assertFalse(ParticleTickOptimization.isEnabled());
        String result = core.setModuleEnabled("particle", true);
        assertTrue(result.contains("blocked"));
        assertFalse(ParticleTickOptimization.isEnabled());
        core.shutdown();
    }

    @Test
    public void conflictGateBlocksAllDeclaredCompatibilityMods() throws Exception {
        for (String mod : new String[]{"lithium", "modernfix", "ferritecore"}) {
            Path game = Files.createTempDirectory("secco-particle-conflict-" + mod);
            SuiteCore core = new SuiteCore();
            core.initialize(environment(game, mod), LOG);
            core.start();

            assertTrue(mod, core.moduleStatesText().contains("particle | DISABLED_CONFLICT"));
            assertFalse(mod, ParticleTickOptimization.isEnabled());
            assertTrue(mod, core.setModuleEnabled("particle", true).contains("blocked"));
            assertFalse(mod, ParticleTickOptimization.isEnabled());
            core.shutdown();
        }
    }

    @Test
    public void moduleEnablesAndDisablesRuntimeFlag() throws Exception {
        Path game = Files.createTempDirectory("secco-particle-toggle");
        SuiteCore core = new SuiteCore();
        core.initialize(environment(game), LOG);
        core.start();

        assertTrue(core.moduleStatesText().contains("particle | ENABLED"));
        assertTrue(ParticleTickOptimization.isEnabled());

        assertTrue(core.setModuleEnabled("particle", false).contains("disabled"));
        assertFalse(ParticleTickOptimization.isEnabled());
        core.shutdown();
        assertFalse(ParticleTickOptimization.isEnabled());
    }
}
