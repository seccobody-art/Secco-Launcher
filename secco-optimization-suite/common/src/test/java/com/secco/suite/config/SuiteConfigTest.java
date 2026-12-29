package com.secco.suite.config;

import com.secco.suite.core.SuiteLog;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SuiteConfigTest {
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
    public void defaultsAreWrittenAndModuleTogglePersists() throws Exception {
        Path dir = Files.createTempDirectory("secco-config-test");
        SuiteConfig config = SuiteConfig.load(dir, LOG);
        assertTrue(Files.isRegularFile(dir.resolve("config.properties")));
        assertTrue(config.isDiagnosticsEnabled());
        assertTrue(config.isBenchmarkEnabled());
        assertEquals(5, config.getSnapshotIntervalSeconds());
        assertEquals(50, config.getHitchThresholdMs());
        assertEquals(0, config.getAutoReportSeconds());

        assertTrue(config.setModuleEnabled("redstone", false));
        SuiteConfig reloaded = SuiteConfig.load(dir, LOG);
        assertFalse(reloaded.getModuleEnabled("redstone", true));
    }

    @Test
    public void invalidNumbersAreClamped() throws Exception {
        Path dir = Files.createTempDirectory("secco-config-clamp");
        SuiteConfig config = SuiteConfig.load(dir, LOG);
        config.set("diagnostics.maxLogBytes", "1");
        config.set("benchmark.hitchThresholdMs", "99999");
        assertTrue(config.save());
        SuiteConfig reloaded = SuiteConfig.load(dir, LOG);
        assertEquals(128 * 1024, reloaded.getDiagnosticsMaxLogBytes());
        assertEquals(1000, reloaded.getHitchThresholdMs());
    }
}
