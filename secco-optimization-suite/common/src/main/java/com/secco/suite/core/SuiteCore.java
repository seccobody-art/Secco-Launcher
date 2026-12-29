package com.secco.suite.core;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.bench.BenchmarkRecorder;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.diag.DiagnosticsService;
import com.secco.suite.module.BenchmarkModule;
import com.secco.suite.module.ChunkOptimizationModule;
import com.secco.suite.module.DiagnosticsModule;
import com.secco.suite.module.EntityOptimizationModule;
import com.secco.suite.module.LogicOptimizationModule;
import com.secco.suite.module.MemoryOptimizationModule;
import com.secco.suite.module.ParticleOptimizationModule;
import com.secco.suite.module.SmoothOptimizationModule;
import com.secco.suite.module.WorldOptimizationModule;
import com.secco.suite.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Module registry, conflict gate, safe mode and the single place that dispatches game hooks.
 * Stage 2 registers only infrastructure modules; optimization modules will register here later.
 */
public final class SuiteCore {
    public enum State {
        READY,
        ENABLED,
        DISABLED_CONFIG,
        DISABLED_SAFE_MODE,
        DISABLED_CONFLICT,
        DISABLED_MISSING_DEP,
        FAILED,
        STOPPED
    }

    private final List<ModuleEntry> entries = new ArrayList<ModuleEntry>();
    // Stage 21: per-hook dispatch snapshots. Only modules that actually override a hook are
    // included, so per-frame / per-tick dispatch skips no-op default methods. Rebuilt together
    // with the enabled snapshot whenever a module state changes.
    private volatile ModuleEntry[] frameSnapshot = new ModuleEntry[0];
    private volatile ModuleEntry[] clientTickStartSnapshot = new ModuleEntry[0];
    private volatile ModuleEntry[] clientTickEndSnapshot = new ModuleEntry[0];
    private volatile ModuleEntry[] serverTickStartSnapshot = new ModuleEntry[0];
    private volatile ModuleEntry[] serverTickEndSnapshot = new ModuleEntry[0];
    private volatile ModuleEntry[] chunkLoadSnapshot = new ModuleEntry[0];
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final AtomicBoolean shutDown = new AtomicBoolean(false);

    private SuiteEnvironment environment;
    private SuiteLog log;
    private SuiteConfig config;
    private DiagnosticsService diagnostics;
    private SafeModeController safeMode;
    private BenchmarkRecorder recorder;
    private SuiteContext context;

    public void initialize(SuiteEnvironment env, SuiteLog suiteLog) {
        if (this.context != null) {
            throw new IllegalStateException("SuiteCore already initialized");
        }
        this.environment = env;
        this.log = suiteLog;
        this.config = SuiteConfig.load(env.getConfigDir(), suiteLog);
        this.diagnostics = new DiagnosticsService(config, env, suiteLog);
        this.diagnostics.start();
        this.safeMode = new SafeModeController(env.getConfigDir(), suiteLog);
        this.recorder = new BenchmarkRecorder(env, config, diagnostics, suiteLog);
        this.context = new SuiteContext(env, config, suiteLog, diagnostics, safeMode, recorder);
        this.recorder.setModuleStateSupplier(new java.util.function.Supplier<String>() {
            @Override
            public String get() {
                return moduleStatesJsonInline();
            }
        });
        register(new DiagnosticsModule());
        register(new BenchmarkModule());
        register(new WorldOptimizationModule());
        register(new SmoothOptimizationModule());
        register(new MemoryOptimizationModule());
        register(new EntityOptimizationModule());
        register(new LogicOptimizationModule());
        register(new ParticleOptimizationModule());
        register(new ChunkOptimizationModule());
        diagnostics.event("core_init", "suite=" + com.secco.suite.SeccoSuite.VERSION + " config=" + config.getFile());
        log.info("Secco Suite core initialized: " + env.summary());
    }

    public void register(SeccoModule module) {
        if (context == null) {
            throw new IllegalStateException("initialize() must be called before register()");
        }
        if (module == null || module.descriptor() == null) {
            throw new IllegalArgumentException("module and descriptor are required");
        }
        ModuleDescriptor d = module.descriptor();
        if (d.getId() == null || d.getId().trim().isEmpty()) {
            throw new IllegalArgumentException("module id is required");
        }
        ConflictResult result = ConflictResult.analyze(d, environment.getDetectedMods());
        State state;
        if (!config.getModuleEnabled(d.getId(), d.isDefaultEnabled())) {
            state = State.DISABLED_CONFIG;
        } else if (d.isOptimization() && safeMode.isActive()) {
            state = State.DISABLED_SAFE_MODE;
        } else if (!result.isAllowed()) {
            state = d.isOptimization() ? State.DISABLED_CONFLICT : State.DISABLED_MISSING_DEP;
        } else {
            state = State.READY;
        }
        ModuleEntry entry = new ModuleEntry(module, result, state);
        synchronized (entries) {
            for (ModuleEntry existing : entries) {
                if (existing.descriptor.getId().equals(d.getId())) {
                    throw new IllegalArgumentException("duplicate module id: " + d.getId());
                }
            }
            entries.add(entry);
        }
        diagnostics.event("conflict_analysis", String.format(Locale.ROOT,
                "module=%s kind=%s allowed=%s conflicts=%s missing=%s reason=%s state=%s",
                d.getId(), d.getKind(), result.isAllowed(), result.getConflicts(),
                result.getMissingRequired(), result.getReason(), state));
        rebuildEnabledSnapshot();
    }

    public void start() {
        if (context == null) {
            throw new IllegalStateException("initialize() must be called before start()");
        }
        if (!started.compareAndSet(false, true)) {
            return;
        }
        diagnostics.event("core_start", "environment=" + environment.summary()
                + " safe_mode=" + safeMode.isActive());
        if (safeMode.isActive()) {
            log.warn("Safe mode is active: optimization modules are disabled. Last failure: " + safeMode.getLastFailure());
            diagnostics.event("safe_mode_active", "last_failure=" + safeMode.getLastFailure());
        }
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    shutdown();
                }
            }, "SeccoSuite-Shutdown"));
        } catch (IllegalStateException ignored) {
            // JVM is already shutting down.
        }
        synchronized (entries) {
            for (ModuleEntry entry : entries) {
                if (entry.state == State.READY) {
                    enableEntryLocked(entry);
                }
            }
        }
        rebuildEnabledSnapshot();
        log.info("Secco Suite core started. Modules: " + moduleStatesText());
    }

    private void enableEntryLocked(ModuleEntry entry) {
        try {
            entry.module.onEnable(context);
            entry.state = State.ENABLED;
            diagnostics.event("module_state", "module=" + entry.descriptor.getId() + " state=ENABLED");
        } catch (Throwable t) {
            failEntryLocked(entry, t);
        }
    }

    private void failEntryLocked(ModuleEntry entry, Throwable error) {
        entry.state = State.FAILED;
        safeMode.recordFailure(entry.descriptor.getId(), error);
        diagnostics.event("module_failed", "module=" + entry.descriptor.getId()
                + " error=" + error.getClass().getSimpleName() + ": " + error.getMessage()
                + " safe_mode=" + safeMode.isActive(), true);
        log.error("Module failed and was disabled: " + entry.descriptor.getId(), error);
        try {
            entry.module.onDisable();
        } catch (Throwable ignored) {
        }
        rebuildEnabledSnapshot();
    }

    public void shutdown() {
        if (!shutDown.compareAndSet(false, true)) {
            return;
        }
        if (diagnostics != null) {
            diagnostics.event("core_shutdown", "suite=" + com.secco.suite.SeccoSuite.VERSION);
        }
        synchronized (entries) {
            for (ModuleEntry entry : entries) {
                if (entry.state == State.ENABLED) {
                    try {
                        entry.module.onDisable();
                    } catch (Throwable t) {
                        log.warn("Error while disabling module " + entry.descriptor.getId() + ": " + t.getMessage());
                    }
                    entry.state = State.STOPPED;
                }
            }
        }
        rebuildEnabledSnapshot();
        if (diagnostics != null) {
            diagnostics.close();
        }
    }

    public void onServerTickStart(long nanoTime) {
        for (ModuleEntry entry : serverTickStartSnapshot) {
            if (entry.state != State.ENABLED) {
                continue;
            }
            try {
                entry.module.onServerTickStart(nanoTime);
            } catch (Throwable t) {
                failEntryLocked(entry, t);
            }
        }
    }

    public void onServerTickEnd(long nanoTime) {
        for (ModuleEntry entry : serverTickEndSnapshot) {
            if (entry.state != State.ENABLED) {
                continue;
            }
            try {
                entry.module.onServerTickEnd(nanoTime);
            } catch (Throwable t) {
                failEntryLocked(entry, t);
            }
        }
    }

    public void onClientTickStart(long nanoTime) {
        for (ModuleEntry entry : clientTickStartSnapshot) {
            if (entry.state != State.ENABLED) {
                continue;
            }
            try {
                entry.module.onClientTickStart(nanoTime);
            } catch (Throwable t) {
                failEntryLocked(entry, t);
            }
        }
    }

    public void onClientTickEnd(long nanoTime) {
        for (ModuleEntry entry : clientTickEndSnapshot) {
            if (entry.state != State.ENABLED) {
                continue;
            }
            try {
                entry.module.onClientTickEnd(nanoTime);
            } catch (Throwable t) {
                failEntryLocked(entry, t);
            }
        }
    }

    public void onFrame(long nanoTime) {
        for (ModuleEntry entry : frameSnapshot) {
            if (entry.state != State.ENABLED) {
                continue;
            }
            try {
                entry.module.onFrame(nanoTime);
            } catch (Throwable t) {
                failEntryLocked(entry, t);
            }
        }
    }

    public void onServerStarted() {
        dispatchLifecycle(0);
    }

    public void onServerStopping() {
        dispatchLifecycle(1);
    }

    public void onClientStarted() {
        dispatchLifecycle(2);
    }

    public void onClientStopping() {
        dispatchLifecycle(3);
    }

    public void onChunkLoad() {
        onChunkLoad(0L);
    }

    public void onChunkLoad(long chunkKey) {
        onChunkLoad(chunkKey, 0);
    }

    public void onChunkLoad(long chunkKey, int dimensionId) {
        for (ModuleEntry entry : chunkLoadSnapshot) {
            if (entry.state != State.ENABLED) {
                continue;
            }
            try {
                entry.module.onChunkLoad(chunkKey, dimensionId);
            } catch (Throwable t) {
                failEntryLocked(entry, t);
            }
        }
    }

    private void dispatchLifecycle(int hook) {
        synchronized (entries) {
            for (ModuleEntry entry : entries) {
                if (entry.state == State.ENABLED) {
                    try {
                        switch (hook) {
                            case 0:
                                entry.module.onServerStarted();
                                break;
                            case 1:
                                entry.module.onServerStopping();
                                break;
                            case 2:
                                entry.module.onClientStarted();
                                break;
                            default:
                                entry.module.onClientStopping();
                                break;
                        }
                    } catch (Throwable t) {
                        failEntryLocked(entry, t);
                    }
                }
            }
        }
    }

    public String startBenchmark() {
        return recorder.startSession("command");
    }

    public String stopBenchmark() {
        return recorder.stopAndReport("command");
    }

    public String reportBenchmark() {
        return recorder.writeReport("command");
    }

    public String benchmarkStatus() {
        return recorder.statusText();
    }

    public boolean isProfilingEnabled() {
        return config != null && config.isProfilingEnabled();
    }

    public String resetSafeMode() {
        safeMode.reset();
        diagnostics.event("safe_mode_reset", "by=command");
        return "safe mode reset; reload world or re-enable modules to apply";
    }

    public String setModuleEnabled(String moduleId, boolean enabled) {
        synchronized (entries) {
            ModuleEntry entry = findEntry(moduleId);
            if (entry == null) {
                return "unknown module: " + moduleId;
            }
            ModuleDescriptor d = entry.descriptor;
            if (!enabled) {
                if (!config.setModuleEnabled(d.getId(), false)) {
                    return "could not save config for " + d.getId();
                }
                if (entry.state == State.ENABLED) {
                    try {
                        entry.module.onDisable();
                    } catch (Throwable t) {
                        log.warn("Error disabling " + d.getId() + ": " + t.getMessage());
                    }
                }
                entry.state = State.DISABLED_CONFIG;
                diagnostics.event("module_state", "module=" + d.getId() + " state=DISABLED_CONFIG");
                rebuildEnabledSnapshot();
                return d.getId() + " disabled";
            }
            ConflictResult result = ConflictResult.analyze(d, environment.getDetectedMods());
            if (d.isOptimization() && safeMode.isActive()) {
                entry.state = State.DISABLED_SAFE_MODE;
                rebuildEnabledSnapshot();
                return d.getId() + " blocked: safe mode is active";
            }
            if (!result.isAllowed()) {
                entry.state = d.isOptimization() ? State.DISABLED_CONFLICT : State.DISABLED_MISSING_DEP;
                rebuildEnabledSnapshot();
                return d.getId() + " blocked: " + result.getReason() + " conflicts=" + result.getConflicts()
                        + " missing=" + result.getMissingRequired();
            }
            if (!config.setModuleEnabled(d.getId(), true)) {
                return "could not save config for " + d.getId();
            }
            if (!started.get()) {
                entry.state = State.READY;
                rebuildEnabledSnapshot();
                return d.getId() + " enabled in config; core not started yet";
            }
            if (entry.state == State.ENABLED) {
                return d.getId() + " already enabled";
            }
            entry.state = State.READY;
            enableEntryLocked(entry);
            rebuildEnabledSnapshot();
            return d.getId() + " state=" + entry.state;
        }
    }

    private void rebuildEnabledSnapshot() {
        java.util.ArrayList<ModuleEntry> frame = new java.util.ArrayList<ModuleEntry>();
        java.util.ArrayList<ModuleEntry> clientStart = new java.util.ArrayList<ModuleEntry>();
        java.util.ArrayList<ModuleEntry> clientEnd = new java.util.ArrayList<ModuleEntry>();
        java.util.ArrayList<ModuleEntry> serverStart = new java.util.ArrayList<ModuleEntry>();
        java.util.ArrayList<ModuleEntry> serverEnd = new java.util.ArrayList<ModuleEntry>();
        java.util.ArrayList<ModuleEntry> chunkLoad = new java.util.ArrayList<ModuleEntry>();
        synchronized (entries) {
            for (ModuleEntry e : entries) {
                if (e.state != State.ENABLED) {
                    continue;
                }
                if (e.hooksFrame) {
                    frame.add(e);
                }
                if (e.hooksClientTickStart) {
                    clientStart.add(e);
                }
                if (e.hooksClientTickEnd) {
                    clientEnd.add(e);
                }
                if (e.hooksServerTickStart) {
                    serverStart.add(e);
                }
                if (e.hooksServerTickEnd) {
                    serverEnd.add(e);
                }
                if (e.hooksChunkLoad) {
                    chunkLoad.add(e);
                }
            }
        }
        frameSnapshot = frame.toArray(new ModuleEntry[0]);
        clientTickStartSnapshot = clientStart.toArray(new ModuleEntry[0]);
        clientTickEndSnapshot = clientEnd.toArray(new ModuleEntry[0]);
        serverTickStartSnapshot = serverStart.toArray(new ModuleEntry[0]);
        serverTickEndSnapshot = serverEnd.toArray(new ModuleEntry[0]);
        chunkLoadSnapshot = chunkLoad.toArray(new ModuleEntry[0]);
    }

    private ModuleEntry findEntry(String id) {
        for (ModuleEntry entry : entries) {
            if (entry.descriptor.getId().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    public String moduleStatesText() {
        StringBuilder out = new StringBuilder();
        synchronized (entries) {
            for (ModuleEntry entry : entries) {
                if (out.length() > 0) {
                    out.append('\n');
                }
                out.append(entry.descriptor.getId()).append(" | ").append(entry.state)
                        .append(" | ").append(entry.descriptor.getKind())
                        .append(" | conflicts=").append(entry.conflictResult.getConflicts())
                        .append(" | reason=").append(entry.conflictResult.getReason());
            }
        }
        return out.toString();
    }

    public String moduleStatesJsonInline() {
        StringBuilder out = new StringBuilder("{");
        synchronized (entries) {
            boolean first = true;
            for (ModuleEntry entry : entries) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                out.append(Json.quote(entry.descriptor.getId())).append(":{");
                out.append("\"state\":").append(Json.quote(entry.state.name()));
                out.append(",\"kind\":").append(Json.quote(entry.descriptor.getKind().name()));
                out.append(",\"version\":").append(Json.quote(entry.descriptor.getVersion()));
                out.append(",\"conflicts\":[");
                boolean firstConflict = true;
                for (String conflict : entry.conflictResult.getConflicts()) {
                    if (!firstConflict) {
                        out.append(',');
                    }
                    firstConflict = false;
                    out.append(Json.quote(conflict));
                }
                out.append("]}");
            }
        }
        return out.append('}').toString();
    }

    public SuiteContext getContext() {
        return context;
    }

    public SuiteEnvironment getEnvironment() {
        return environment;
    }

    public SuiteConfig getConfig() {
        return config;
    }

    public DiagnosticsService getDiagnostics() {
        return diagnostics;
    }

    public BenchmarkRecorder getBenchmark() {
        return recorder;
    }

    public SafeModeController getSafeMode() {
        return safeMode;
    }

    /**
     * Checks once, at registration time, whether a module really overrides a hook. The
     * SeccoModule defaults are no-ops, so modules without an override never need a call.
     * Any reflection problem is treated as "overrides" so the module is never skipped.
     */
    private static boolean overrides(SeccoModule module, String name, Class<?>... params) {
        try {
            return module.getClass().getMethod(name, params).getDeclaringClass() != SeccoModule.class;
        } catch (Throwable t) {
            return true;
        }
    }

    private static final class ModuleEntry {
        final SeccoModule module;
        final ModuleDescriptor descriptor;
        final ConflictResult conflictResult;
        final boolean hooksFrame;
        final boolean hooksClientTickStart;
        final boolean hooksClientTickEnd;
        final boolean hooksServerTickStart;
        final boolean hooksServerTickEnd;
        final boolean hooksChunkLoad;
        State state;

        ModuleEntry(SeccoModule module, ConflictResult conflictResult, State state) {
            this.module = module;
            this.descriptor = module.descriptor();
            this.conflictResult = conflictResult;
            this.state = state;
            this.hooksFrame = overrides(module, "onFrame", long.class);
            this.hooksClientTickStart = overrides(module, "onClientTickStart", long.class);
            this.hooksClientTickEnd = overrides(module, "onClientTickEnd", long.class);
            this.hooksServerTickStart = overrides(module, "onServerTickStart", long.class);
            this.hooksServerTickEnd = overrides(module, "onServerTickEnd", long.class);
            this.hooksChunkLoad = overrides(module, "onChunkLoad")
                    || overrides(module, "onChunkLoad", long.class)
                    || overrides(module, "onChunkLoad", long.class, int.class);
        }
    }
}
