package com.secco.suite.core;

import com.secco.suite.util.AtomicFiles;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Persistent safety latch. Repeated module failures disable optimization modules on the next start.
 * Infrastructure modules (diagnostics, benchmark) stay available so a user can inspect the problem.
 */
public final class SafeModeController {
    public static final int DEFAULT_THRESHOLD = 3;
    private final Path file;
    private final SuiteLog log;
    private final int threshold;
    private boolean active;
    private int failures;
    private String lastModule = "";
    private String lastFailure = "";

    public SafeModeController(Path configDir, SuiteLog log) {
        this(configDir.resolve("safe-mode.properties"), log, DEFAULT_THRESHOLD);
    }

    SafeModeController(Path file, SuiteLog log, int threshold) {
        this.file = file;
        this.log = log;
        this.threshold = Math.max(1, threshold);
        load();
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        Properties p = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(reader);
        } catch (IOException e) {
            log.warn("Could not read safe mode file " + file + ": " + e.getMessage());
            return;
        }
        active = Boolean.parseBoolean(p.getProperty("active", "false"));
        failures = parseInt(p.getProperty("failures", "0"));
        lastModule = p.getProperty("lastModule", "");
        lastFailure = p.getProperty("lastFailure", "");
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public synchronized boolean isActive() {
        return active;
    }

    public synchronized int getFailures() {
        return failures;
    }

    public synchronized String getLastFailure() {
        return lastModule.isEmpty() ? lastFailure : lastModule + ": " + lastFailure;
    }

    public synchronized void recordFailure(String moduleId, Throwable error) {
        failures++;
        lastModule = moduleId == null ? "" : moduleId;
        String message = error == null ? "unknown" : error.getClass().getSimpleName() + ": " + error.getMessage();
        lastFailure = message == null ? "unknown" : message;
        if (lastFailure.length() > 300) {
            lastFailure = lastFailure.substring(0, 300);
        }
        if (failures >= threshold) {
            active = true;
        }
        save();
    }

    public synchronized void reset() {
        active = false;
        failures = 0;
        lastModule = "";
        lastFailure = "";
        save();
    }

    private void save() {
        Properties p = new Properties();
        p.setProperty("active", Boolean.toString(active));
        p.setProperty("failures", Integer.toString(failures));
        p.setProperty("lastModule", lastModule);
        p.setProperty("lastFailure", lastFailure);
        try {
            Files.createDirectories(file.getParent());
            StringWriter out = new StringWriter();
            p.store(out, "Secco Suite safe mode state");
            AtomicFiles.writeString(file, out.toString());
        } catch (IOException e) {
            log.error("Could not save safe mode file " + file, e);
        }
    }
}
