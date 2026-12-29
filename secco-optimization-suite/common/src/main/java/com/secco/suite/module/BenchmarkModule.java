package com.secco.suite.module;

import com.secco.suite.bench.BenchmarkRecorder;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.diag.DiagnosticsService;

/** Infrastructure module: connects game ticks and frames to the version-independent recorder. */
public final class BenchmarkModule implements SeccoModule {
    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("benchmark", "Secco Benchmark", "0.1.0", ModuleKind.INFRASTRUCTURE)
            .defaultEnabled(true)
            .build();

    private BenchmarkRecorder recorder;
    private DiagnosticsService diagnostics;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public void onEnable(SuiteContext context) {
        this.recorder = context.getBenchmark();
        this.diagnostics = context.getDiagnostics();
        SuiteConfig config = context.getConfig();
        recorder.setEnabled(config.isBenchmarkEnabled());
        diagnostics.event("module_enabled", "module=benchmark recording=" + config.isBenchmarkEnabled());
        context.getLog().info("Benchmark module enabled. Recording: " + config.isBenchmarkEnabled());
    }

    @Override
    public void onDisable() {
        if (recorder != null) {
            recorder.setEnabled(false);
        }
        if (diagnostics != null) {
            diagnostics.event("module_disabled", "module=benchmark");
        }
    }

    @Override
    public void onServerTickStart(long nanoTime) {
        if (recorder != null) {
            recorder.recordServerTickStart(nanoTime);
        }
    }

    @Override
    public void onServerTickEnd(long nanoTime) {
        if (recorder != null) {
            recorder.recordServerTickEnd(nanoTime);
        }
    }

    @Override
    public void onClientTickStart(long nanoTime) {
        if (recorder != null) {
            recorder.recordClientTickStart(nanoTime);
        }
    }

    @Override
    public void onClientTickEnd(long nanoTime) {
        if (recorder != null) {
            recorder.recordClientTickEnd(nanoTime);
        }
    }

    @Override
    public void onFrame(long nanoTime) {
        if (recorder != null) {
            recorder.recordFrame(nanoTime);
        }
    }

    @Override
    public void onServerStarted() {
        if (recorder != null) {
            recorder.ensureSession("server_started");
        }
    }

    @Override
    public void onServerStopping() {
        stopIfActive("server_stop");
    }

    @Override
    public void onClientStarted() {
        if (recorder != null) {
            recorder.ensureSession("client_started");
        }
    }

    @Override
    public void onClientStopping() {
        stopIfActive("client_stop");
    }

    @Override
    public void onChunkLoad() {
        if (recorder != null) {
            recorder.recordChunkLoad();
        }
    }

    private void stopIfActive(String reason) {
        if (recorder != null && recorder.hasSessionData()) {
            String result = recorder.stopAndReport(reason);
            if (diagnostics != null) {
                diagnostics.event("benchmark_auto_stop", "reason=" + reason + " result=" + result);
            }
        }
    }
}
