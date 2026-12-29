package com.secco.suite.core;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.bench.BenchmarkRecorder;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.diag.DiagnosticsService;

/** Shared services passed to enabled modules. */
public final class SuiteContext {
    private final SuiteEnvironment environment;
    private final SuiteConfig config;
    private final SuiteLog log;
    private final DiagnosticsService diagnostics;
    private final SafeModeController safeMode;
    private final BenchmarkRecorder benchmark;

    public SuiteContext(SuiteEnvironment environment, SuiteConfig config, SuiteLog log,
                        DiagnosticsService diagnostics, SafeModeController safeMode, BenchmarkRecorder benchmark) {
        this.environment = environment;
        this.config = config;
        this.log = log;
        this.diagnostics = diagnostics;
        this.safeMode = safeMode;
        this.benchmark = benchmark;
    }

    public SuiteEnvironment getEnvironment() {
        return environment;
    }

    public SuiteConfig getConfig() {
        return config;
    }

    public SuiteLog getLog() {
        return log;
    }

    public DiagnosticsService getDiagnostics() {
        return diagnostics;
    }

    public SafeModeController getSafeMode() {
        return safeMode;
    }

    public BenchmarkRecorder getBenchmark() {
        return benchmark;
    }
}
