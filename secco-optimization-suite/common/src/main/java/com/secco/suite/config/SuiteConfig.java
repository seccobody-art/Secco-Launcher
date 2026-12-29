package com.secco.suite.config;

import com.secco.suite.core.SuiteLog;
import com.secco.suite.util.AtomicFiles;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Small, deterministic properties configuration.
 * It deliberately avoids a JSON dependency so the core can run on Java 8 and low-memory devices.
 */
public final class SuiteConfig {
    private static final String KEY_DIAG_ENABLED = "diagnostics.enabled";
    private static final String KEY_DIAG_MAX_BYTES = "diagnostics.maxLogBytes";
    private static final String KEY_DIAG_QUEUE = "diagnostics.queueCapacity";
    private static final String KEY_BENCH_ENABLED = "benchmark.enabled";
    private static final String KEY_SNAPSHOT_SECONDS = "benchmark.snapshotIntervalSeconds";
    private static final String KEY_HITCH_MS = "benchmark.hitchThresholdMs";
    private static final String KEY_AUTO_REPORT_SECONDS = "benchmark.autoReportSeconds";
    private static final String KEY_PROFILING_ENABLED = "profiling.enabled";
    private static final String MODULE_PREFIX = "module.";
    private static final String MODULE_SUFFIX = ".enabled";

    private final Path configDir;
    private final Path file;
    private final Properties properties = new Properties();
    private final SuiteLog log;

    private SuiteConfig(Path configDir, Path file, Properties properties, SuiteLog log) {
        this.configDir = configDir;
        this.file = file;
        this.log = log;
        this.properties.putAll(properties);
    }

    public static SuiteConfig load(Path configDir, SuiteLog log) {
        Path file = configDir.resolve("config.properties");
        Properties loaded = new Properties();
        boolean changed = false;
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                loaded.load(reader);
            } catch (IOException e) {
                log.warn("Could not read config " + file + ": " + e.getMessage());
            }
        } else {
            changed = true;
        }
        changed |= putDefault(loaded, KEY_DIAG_ENABLED, "true");
        changed |= putDefault(loaded, KEY_DIAG_MAX_BYTES, String.valueOf(2 * 1024 * 1024));
        changed |= putDefault(loaded, KEY_DIAG_QUEUE, "512");
        changed |= putDefault(loaded, KEY_BENCH_ENABLED, "true");
        changed |= putDefault(loaded, KEY_SNAPSHOT_SECONDS, "5");
        changed |= putDefault(loaded, KEY_HITCH_MS, "50");
        changed |= putDefault(loaded, KEY_AUTO_REPORT_SECONDS, "0");
        changed |= putDefault(loaded, KEY_PROFILING_ENABLED, "false");

        SuiteConfig config = new SuiteConfig(configDir, file, loaded, log);
        if (changed) {
            config.save();
        }
        return config;
    }

    private static boolean putDefault(Properties p, String key, String value) {
        if (p.getProperty(key) == null) {
            p.setProperty(key, value);
            return true;
        }
        return false;
    }

    public Path getConfigDir() {
        return configDir;
    }

    public Path getFile() {
        return file;
    }

    public synchronized boolean getBoolean(String key, boolean def) {
        String raw = properties.getProperty(key);
        if (raw == null) {
            return def;
        }
        return "true".equalsIgnoreCase(raw.trim()) || "1".equals(raw.trim());
    }

    public synchronized int getInt(String key, int def, int min, int max) {
        String raw = properties.getProperty(key);
        int value = def;
        if (raw != null) {
            try {
                value = Integer.parseInt(raw.trim());
            } catch (NumberFormatException ignored) {
                value = def;
            }
        }
        return Math.max(min, Math.min(max, value));
    }

    public synchronized String getString(String key, String def) {
        String raw = properties.getProperty(key);
        return raw == null ? def : raw;
    }

    public synchronized void set(String key, String value) {
        properties.setProperty(key, value);
    }

    public boolean isDiagnosticsEnabled() {
        return getBoolean(KEY_DIAG_ENABLED, true);
    }

    public long getDiagnosticsMaxLogBytes() {
        return getInt(KEY_DIAG_MAX_BYTES, 2 * 1024 * 1024, 128 * 1024, 64 * 1024 * 1024);
    }

    public int getDiagnosticsQueueCapacity() {
        return getInt(KEY_DIAG_QUEUE, 512, 64, 4096);
    }

    public boolean isBenchmarkEnabled() {
        return getBoolean(KEY_BENCH_ENABLED, true);
    }

    public int getSnapshotIntervalSeconds() {
        return getInt(KEY_SNAPSHOT_SECONDS, 5, 1, 3600);
    }

    public int getHitchThresholdMs() {
        return getInt(KEY_HITCH_MS, 50, 10, 1000);
    }

    public int getAutoReportSeconds() {
        return getInt(KEY_AUTO_REPORT_SECONDS, 0, 0, 3600);
    }

    public boolean isProfilingEnabled() {
        return getBoolean(KEY_PROFILING_ENABLED, false);
    }

    public synchronized boolean getModuleEnabled(String moduleId, boolean defaultEnabled) {
        return getBoolean(MODULE_PREFIX + moduleId + MODULE_SUFFIX, defaultEnabled);
    }

    public synchronized boolean setModuleEnabled(String moduleId, boolean enabled) {
        String key = MODULE_PREFIX + moduleId + MODULE_SUFFIX;
        String old = properties.getProperty(key);
        properties.setProperty(key, Boolean.toString(enabled));
        if (!save()) {
            if (old == null) {
                properties.remove(key);
            } else {
                properties.setProperty(key, old);
            }
            return false;
        }
        return true;
    }

    public synchronized boolean save() {
        try {
            Files.createDirectories(configDir);
            StringWriter out = new StringWriter();
            properties.store(out, "Secco Optimization Suite configuration");
            AtomicFiles.writeString(file, out.toString());
            return true;
        } catch (IOException e) {
            log.error("Could not save config " + file, e);
            return false;
        }
    }
}
