package com.secco.suite.module;

import com.secco.suite.core.ModuleDescriptor;
import com.secco.suite.core.ModuleKind;
import com.secco.suite.core.SeccoModule;
import com.secco.suite.core.SuiteContext;
import com.secco.suite.diag.DiagnosticsService;

/** Infrastructure module: records environment and lifecycle events, never changes game behavior. */
public final class DiagnosticsModule implements SeccoModule {
    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor
            .builder("diagnostics", "Secco Diagnostics", "0.1.0", ModuleKind.INFRASTRUCTURE)
            .defaultEnabled(true)
            .build();

    private DiagnosticsService diagnostics;

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public void onEnable(SuiteContext context) {
        this.diagnostics = context.getDiagnostics();
        diagnostics.event("module_enabled", "module=diagnostics log=" + diagnostics.getFile());
        diagnostics.event("environment", context.getEnvironment().summary());
        diagnostics.event("environment_details", context.getEnvironment().toJson(""));
        diagnostics.event("detected_mods", context.getEnvironment().modsJson());
        context.getLog().info("Diagnostics module enabled. Log: " + diagnostics.getFile());
    }

    @Override
    public void onDisable() {
        if (diagnostics != null) {
            diagnostics.event("module_disabled", "module=diagnostics");
        }
    }

    @Override
    public void onServerStarted() {
        if (diagnostics != null) {
            diagnostics.event("lifecycle", "event=server_started");
        }
    }

    @Override
    public void onServerStopping() {
        if (diagnostics != null) {
            diagnostics.event("lifecycle", "event=server_stopping");
        }
    }

    @Override
    public void onClientStarted() {
        if (diagnostics != null) {
            diagnostics.event("lifecycle", "event=client_started");
        }
    }

    @Override
    public void onClientStopping() {
        if (diagnostics != null) {
            diagnostics.event("lifecycle", "event=client_stopping");
        }
    }
}
