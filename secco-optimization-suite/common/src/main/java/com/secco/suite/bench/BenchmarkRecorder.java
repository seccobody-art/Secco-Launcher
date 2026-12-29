package com.secco.suite.bench;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.core.SuiteLog;
import com.secco.suite.diag.DiagnosticsService;
import com.secco.suite.diag.MemorySampler;
import com.secco.suite.util.AtomicFiles;
import com.secco.suite.util.Json;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Real frametime and tick measurement. No Minecraft classes are used here so the same engine
 * runs on every version adapter, a dedicated server and unit tests.
 */
public final class BenchmarkRecorder {
    private static final int FRAME_CAP = 8192;
    private static final int TICK_CAP = 2048;
    private static final int CHUNK_REBUILD_CAP = 2048;
    private static final long MIN_VALID_INTERVAL_NS = 1000000L;          // 1 ms
    private static final long MAX_VALID_INTERVAL_NS = 10000000000L;     // 10 s
    private static final long HITCH_50_NS = 50000000L;
    private static final long HITCH_100_NS = 100000000L;
    private static final long ONE_SECOND_NS = 1000000000L;
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter
            .ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT).withZone(ZoneOffset.UTC);

    private final Object lock = new Object();
    private final SuiteEnvironment env;
    private final SuiteConfig config;
    private final DiagnosticsService diagnostics;
    private final SuiteLog log;

    private volatile boolean enabled = true;
    private volatile Supplier<String> moduleStateSupplier = new Supplier<String>() {
        @Override
        public String get() {
            return "{}";
        }
    };

    private final long[] frameNs = new long[FRAME_CAP];
    private int frameCount;
    private int frameWrite;
    private final long[] serverNs = new long[TICK_CAP];
    private int serverCount;
    private int serverWrite;
    private final long[] clientNs = new long[TICK_CAP];
    private int clientCount;
    private int clientWrite;
    private final long[] chunkRebuildNs = new long[CHUNK_REBUILD_CAP];
    private int chunkRebuildCount;
    private int chunkRebuildWrite;

    private boolean active;
    private long sessionStartNs;
    private long lastFrameNs;
    private long lastServerTickStartNs;
    private long lastClientTickStartNs;
    private long lastHitchLogNs;
    private long lastMaintenanceNs;
    private long lastSnapshotNs;

    private long sessionFrames;
    private long sessionSlow50;
    private long sessionSlow100;
    private long sessionServerTicks;
    private long sessionClientTicks;
    private long sessionChunkLoads;
    private long sessionChunkRebuilds;
    private long sessionChunkRebuildSumNs;
    private long sessionFrameSumNs;
    private long sessionServerSumNs;
    private long sessionClientSumNs;
    private long maxFrameNs;
    private long maxServerTickNs;
    private long maxClientTickNs;
    private long maxChunkRebuildNs;
    private MemorySampler.Snapshot gcBaseline;

    public BenchmarkRecorder(SuiteEnvironment env, SuiteConfig config, DiagnosticsService diagnostics, SuiteLog log) {
        this.env = env;
        this.config = config;
        this.diagnostics = diagnostics;
        this.log = log;
    }

    public void setEnabled(boolean value) {
        synchronized (lock) {
            enabled = value;
            if (!value) {
                ChunkRebuildTiming.detach(this);
            } else if (active) {
                ChunkRebuildTiming.attach(this);
            }
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setModuleStateSupplier(Supplier<String> supplier) {
        if (supplier != null) {
            this.moduleStateSupplier = supplier;
        }
    }

    public boolean isActive() {
        synchronized (lock) {
            return active;
        }
    }

    public boolean hasSessionData() {
        synchronized (lock) {
            return active && (sessionFrames > 0L || sessionServerTicks > 0L || sessionClientTicks > 0L);
        }
    }

    public String startSession(String reason) {
        synchronized (lock) {
            if (!enabled) {
                return "benchmark is disabled in config";
            }
            long now = System.nanoTime();
            active = true;
            resetCountersLocked(now);
            gcBaseline = MemorySampler.capture();
            ChunkRebuildTiming.attach(this);
            diagnostics.event("benchmark_start", "reason=" + reason);
            return "benchmark session started (" + reason + ")";
        }
    }

    public String ensureSession(String reason) {
        synchronized (lock) {
            if (!enabled) {
                return "benchmark is disabled in config";
            }
            if (active) {
                return "benchmark session already active";
            }
            long now = System.nanoTime();
            active = true;
            resetCountersLocked(now);
            gcBaseline = MemorySampler.capture();
            ChunkRebuildTiming.attach(this);
            diagnostics.event("benchmark_start", "reason=" + reason);
            return "benchmark session started (" + reason + ")";
        }
    }

    private void resetCountersLocked(long now) {
        sessionStartNs = now;
        lastFrameNs = now;
        lastServerTickStartNs = 0L;
        lastClientTickStartNs = 0L;
        lastHitchLogNs = 0L;
        lastMaintenanceNs = now;
        lastSnapshotNs = now;
        frameCount = 0;
        frameWrite = 0;
        serverCount = 0;
        serverWrite = 0;
        clientCount = 0;
        clientWrite = 0;
        chunkRebuildCount = 0;
        chunkRebuildWrite = 0;
        sessionFrames = 0L;
        sessionSlow50 = 0L;
        sessionSlow100 = 0L;
        sessionServerTicks = 0L;
        sessionClientTicks = 0L;
        sessionChunkLoads = 0L;
        sessionChunkRebuilds = 0L;
        sessionChunkRebuildSumNs = 0L;
        sessionFrameSumNs = 0L;
        sessionServerSumNs = 0L;
        sessionClientSumNs = 0L;
        maxFrameNs = 0L;
        maxServerTickNs = 0L;
        maxClientTickNs = 0L;
        maxChunkRebuildNs = 0L;
    }

    private void resetSessionLocked(long now, String reason) {
        resetCountersLocked(now);
        gcBaseline = MemorySampler.capture();
        diagnostics.event("benchmark_session_reset", "reason=" + reason);
    }

    public void recordFrame(long nowNs) {
        synchronized (lock) {
            if (!enabled) {
                maintenanceLocked(nowNs);
                return;
            }
            if (!active) {
                lastFrameNs = nowNs;
                maintenanceLocked(nowNs);
                return;
            }
            long delta = nowNs - lastFrameNs;
            lastFrameNs = nowNs;
            if (delta >= MIN_VALID_INTERVAL_NS && delta <= MAX_VALID_INTERVAL_NS) {
                if (frameCount < FRAME_CAP) {
                    frameNs[frameCount++] = delta;
                } else {
                    frameNs[frameWrite] = delta;
                    frameWrite = (frameWrite + 1) % FRAME_CAP;
                }
                sessionFrames++;
                sessionFrameSumNs += delta;
                if (delta > maxFrameNs) {
                    maxFrameNs = delta;
                }
                if (delta >= HITCH_50_NS) {
                    sessionSlow50++;
                }
                if (delta >= HITCH_100_NS) {
                    sessionSlow100++;
                }
                long thresholdNs = config.getHitchThresholdMs() * 1000000L;
                if (delta >= thresholdNs && nowNs - lastHitchLogNs >= ONE_SECOND_NS) {
                    lastHitchLogNs = nowNs;
                    diagnostics.event("hitch", String.format(Locale.ROOT, "frame_ms=%.2f", delta / 1000000.0));
                }
            }
            maintenanceLocked(nowNs);
        }
    }

    public void recordServerTickStart(long nowNs) {
        synchronized (lock) {
            lastServerTickStartNs = nowNs;
        }
    }

    public void recordServerTickEnd(long nowNs) {
        synchronized (lock) {
            long start = lastServerTickStartNs;
            lastServerTickStartNs = 0L;
            if (enabled && active && start > 0L) {
                long delta = nowNs - start;
                if (delta >= 0L && delta <= MAX_VALID_INTERVAL_NS) {
                    if (serverCount < TICK_CAP) {
                        serverNs[serverCount++] = delta;
                    } else {
                        serverNs[serverWrite] = delta;
                        serverWrite = (serverWrite + 1) % TICK_CAP;
                    }
                    sessionServerTicks++;
                    sessionServerSumNs += delta;
                    if (delta > maxServerTickNs) {
                        maxServerTickNs = delta;
                    }
                }
            }
            maintenanceLocked(nowNs);
        }
    }

    public void recordClientTickStart(long nowNs) {
        synchronized (lock) {
            lastClientTickStartNs = nowNs;
        }
    }

    public void recordClientTickEnd(long nowNs) {
        synchronized (lock) {
            long start = lastClientTickStartNs;
            lastClientTickStartNs = 0L;
            if (enabled && active && start > 0L) {
                long delta = nowNs - start;
                if (delta >= 0L && delta <= MAX_VALID_INTERVAL_NS) {
                    if (clientCount < TICK_CAP) {
                        clientNs[clientCount++] = delta;
                    } else {
                        clientNs[clientWrite] = delta;
                        clientWrite = (clientWrite + 1) % TICK_CAP;
                    }
                    sessionClientTicks++;
                    sessionClientSumNs += delta;
                    if (delta > maxClientTickNs) {
                        maxClientTickNs = delta;
                    }
                }
            }
            maintenanceLocked(nowNs);
        }
    }

    public void recordChunkLoad() {
        synchronized (lock) {
            if (enabled && active) {
                sessionChunkLoads++;
            }
        }
    }

    /** Stage 24: records one client section rebuild duration measured by MixinSectionBuilder. */
    public void recordChunkRebuild(long durationNs) {
        synchronized (lock) {
            if (!enabled || !active || durationNs < 0L) {
                return;
            }
            if (chunkRebuildCount < CHUNK_REBUILD_CAP) {
                chunkRebuildNs[chunkRebuildCount++] = durationNs;
            } else {
                chunkRebuildNs[chunkRebuildWrite] = durationNs;
                chunkRebuildWrite = (chunkRebuildWrite + 1) % CHUNK_REBUILD_CAP;
            }
            sessionChunkRebuilds++;
            sessionChunkRebuildSumNs += durationNs;
            if (durationNs > maxChunkRebuildNs) {
                maxChunkRebuildNs = durationNs;
            }
        }
    }

    private void maintenanceLocked(long nowNs) {
        if (lastMaintenanceNs == 0L) {
            lastMaintenanceNs = nowNs;
            lastSnapshotNs = nowNs;
            return;
        }
        if (nowNs - lastMaintenanceNs < ONE_SECOND_NS) {
            return;
        }
        lastMaintenanceNs = nowNs;
        long snapshotInterval = config.getSnapshotIntervalSeconds() * ONE_SECOND_NS;
        if (config.isDiagnosticsEnabled() && nowNs - lastSnapshotNs >= snapshotInterval) {
            lastSnapshotNs = nowNs;
            diagnostics.snapshot("periodic", snapshotExtraLocked(nowNs));
        }
        if (enabled && active) {
            int autoSeconds = config.getAutoReportSeconds();
            if (autoSeconds > 0 && nowNs - sessionStartNs >= autoSeconds * ONE_SECOND_NS) {
                ReportData data = captureLocked("auto", nowNs);
                writeReportFile(data);
                resetSessionLocked(nowNs, "auto_continue");
            }
        }
    }

    private String snapshotExtraLocked(long nowNs) {
        long elapsed = active ? Math.max(1L, nowNs - sessionStartNs) : 1L;
        double avgFps = active && sessionFrames > 0L ? (sessionFrames * 1.0e9) / elapsed : 0.0;
        double avgFrameMs = active && sessionFrames > 0L
                ? (sessionFrameSumNs / (double) sessionFrames) / 1000000.0 : 0.0;
        double avgServerMs = active && sessionServerTicks > 0L
                ? (sessionServerSumNs / (double) sessionServerTicks) / 1000000.0 : 0.0;
        double avgClientMs = active && sessionClientTicks > 0L
                ? (sessionClientSumNs / (double) sessionClientTicks) / 1000000.0 : 0.0;
        StringBuilder out = new StringBuilder(256);
        out.append("\"benchmark_active\":").append(active);
        out.append(",\"session_frames\":").append(active ? sessionFrames : 0L);
        out.append(",\"session_ms\":").append(active ? elapsed / 1000000L : 0L);
        out.append(",\"avg_fps\":").append(fmt(avgFps));
        out.append(",\"avg_frame_ms\":").append(fmt(avgFrameMs));
        out.append(",\"slow50\":").append(active ? sessionSlow50 : 0L);
        out.append(",\"slow100\":").append(active ? sessionSlow100 : 0L);
        out.append(",\"server_ticks\":").append(active ? sessionServerTicks : 0L);
        out.append(",\"avg_server_tick_ms\":").append(fmt(avgServerMs));
        out.append(",\"client_ticks\":").append(active ? sessionClientTicks : 0L);
        out.append(",\"avg_client_tick_ms\":").append(fmt(avgClientMs));
        out.append(",\"chunk_loads\":").append(active ? sessionChunkLoads : 0L);
        out.append(",\"chunk_rebuilds\":").append(active ? sessionChunkRebuilds : 0L);
        out.append(",\"avg_chunk_rebuild_ms\":").append(fmt(active && sessionChunkRebuilds > 0L
                ? (sessionChunkRebuildSumNs / (double) sessionChunkRebuilds) / 1000000.0 : 0.0));
        return out.toString();
    }

    public String statusText() {
        synchronized (lock) {
            long now = System.nanoTime();
            long elapsed = active ? Math.max(1L, now - sessionStartNs) : 1L;
            double avgFps = active && sessionFrames > 0L ? (sessionFrames * 1.0e9) / elapsed : 0.0;
            double avgFrameMs = active && sessionFrames > 0L
                    ? (sessionFrameSumNs / (double) sessionFrames) / 1000000.0 : 0.0;
            return String.format(Locale.ROOT,
                    "active=%s frames=%d elapsed=%.1fs avg_fps=%.1f avg_frame_ms=%.2f slow50=%d slow100=%d server_ticks=%d client_ticks=%d chunk_loads=%d chunk_rebuilds=%d",
                    active, active ? sessionFrames : 0L, active ? elapsed / 1.0e9 : 0.0, avgFps, avgFrameMs,
                    active ? sessionSlow50 : 0L, active ? sessionSlow100 : 0L,
                    active ? sessionServerTicks : 0L, active ? sessionClientTicks : 0L,
                    active ? sessionChunkLoads : 0L, active ? sessionChunkRebuilds : 0L);
        }
    }

    public String writeReport(String reason) {
        ReportData data;
        synchronized (lock) {
            if (!active) {
                return "no active benchmark session";
            }
            data = captureLocked(reason, System.nanoTime());
        }
        return writeReportFile(data);
    }

    public String stopAndReport(String reason) {
        ReportData data;
        synchronized (lock) {
            if (!active) {
                return "no active benchmark session";
            }
            long now = System.nanoTime();
            data = captureLocked(reason, now);
            active = false;
            ChunkRebuildTiming.detach(this);
            resetCountersLocked(now);
            gcBaseline = null;
        }
        String path = writeReportFile(data);
        diagnostics.event("benchmark_stop", "reason=" + reason + " file=" + path);
        return "benchmark stopped; report=" + path;
    }

    private ReportData captureLocked(String reason, long nowNs) {
        long durationNs = Math.max(1L, nowNs - sessionStartNs);
        int fCount = frameCount;
        long[] frames = copyOf(frameNs, fCount);
        Arrays.sort(frames);
        int srvCount = serverCount;
        long[] server = copyOf(serverNs, srvCount);
        Arrays.sort(server);
        int cliCount = clientCount;
        long[] client = copyOf(clientNs, cliCount);
        Arrays.sort(client);
        int rebuildCount = chunkRebuildCount;
        long[] rebuilds = copyOf(chunkRebuildNs, rebuildCount);
        Arrays.sort(rebuilds);
        MemorySampler.Snapshot mem = MemorySampler.capture();
        long gcDeltaCount = -1L;
        long gcDeltaTime = -1L;
        if (gcBaseline != null && mem.getGcCount() >= 0L && gcBaseline.getGcCount() >= 0L) {
            gcDeltaCount = mem.getGcCount() - gcBaseline.getGcCount();
        }
        if (gcBaseline != null && mem.getGcTimeMs() >= 0L && gcBaseline.getGcTimeMs() >= 0L) {
            gcDeltaTime = mem.getGcTimeMs() - gcBaseline.getGcTimeMs();
        }
        String modules;
        try {
            modules = moduleStateSupplier.get();
            if (modules == null || modules.isEmpty()) {
                modules = "{}";
            }
        } catch (Throwable t) {
            modules = "{}";
        }
        return new ReportData(
                Instant.now().toString(), reason, env.toJson("  "), modules,
                durationNs / 1.0e9, sessionFrames,
                sessionFrames > 0L ? (sessionFrames * 1.0e9) / durationNs : 0.0,
                low1Fps(frames, fCount),
                sessionFrames > 0L ? (sessionFrameSumNs / (double) sessionFrames) / 1000000.0 : 0.0,
                percentileMs(frames, fCount, 0.50),
                percentileMs(frames, fCount, 0.95),
                percentileMs(frames, fCount, 0.99),
                maxFrameNs / 1000000.0,
                sessionSlow50, sessionSlow100,
                sessionServerTicks,
                sessionServerTicks > 0L ? (sessionServerSumNs / (double) sessionServerTicks) / 1000000.0 : 0.0,
                percentileMs(server, srvCount, 0.50),
                percentileMs(server, srvCount, 0.95),
                percentileMs(server, srvCount, 0.99),
                maxServerTickNs / 1000000.0,
                sessionClientTicks,
                sessionClientTicks > 0L ? (sessionClientSumNs / (double) sessionClientTicks) / 1000000.0 : 0.0,
                percentileMs(client, cliCount, 0.50),
                percentileMs(client, cliCount, 0.95),
                percentileMs(client, cliCount, 0.99),
                maxClientTickNs / 1000000.0,
                sessionChunkLoads,
                sessionChunkRebuilds,
                sessionChunkRebuilds > 0L ? (sessionChunkRebuildSumNs / (double) sessionChunkRebuilds) / 1000000.0 : 0.0,
                percentileMs(rebuilds, rebuildCount, 0.50),
                percentileMs(rebuilds, rebuildCount, 0.95),
                percentileMs(rebuilds, rebuildCount, 0.99),
                maxChunkRebuildNs / 1000000.0,
                mem, gcDeltaCount, gcDeltaTime
        );
    }

    private static long[] copyOf(long[] source, int count) {
        long[] copy = new long[count];
        System.arraycopy(source, 0, copy, 0, count);
        return copy;
    }

    private static double percentileMs(long[] sortedAscending, int count, double percentile) {
        if (count <= 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(percentile * count) - 1;
        if (index < 0) {
            index = 0;
        }
        if (index >= count) {
            index = count - 1;
        }
        return sortedAscending[index] / 1000000.0;
    }

    /** Mean framerate of the slowest 1% of frame intervals. */
    private static double low1Fps(long[] sortedAscending, int count) {
        if (count <= 0) {
            return 0.0;
        }
        int take = Math.max(1, count / 100);
        long sum = 0L;
        for (int i = count - take; i < count; i++) {
            sum += sortedAscending[i];
        }
        double avgNs = sum / (double) take;
        return avgNs > 0.0 ? 1.0e9 / avgNs : 0.0;
    }

    private String writeReportFile(ReportData d) {
        String json = buildReportJson(d);
        String fileName = "report-" + FILE_TIME.format(Instant.now()) + ".json";
        Path path = env.getBenchmarkDir().resolve(fileName);
        try {
            AtomicFiles.writeString(path, json);
            diagnostics.event("benchmark_report", "reason=" + d.reason + " file=" + fileName);
            return path.toString();
        } catch (IOException e) {
            log.error("Could not write benchmark report " + path, e);
            diagnostics.event("benchmark_report_error", "reason=" + d.reason + " error=" + e.getMessage());
            return "error: " + e.getMessage();
        }
    }

    private static String buildReportJson(ReportData d) {
        StringBuilder out = new StringBuilder(4096);
        out.append("{\n");
        out.append("  \"schema\": \"secco-benchmark-v1\",\n");
        out.append("  \"suite_version\": \"0.1.0\",\n");
        out.append("  \"timestamp\": ").append(Json.quote(d.timestamp)).append(",\n");
        out.append("  \"reason\": ").append(Json.quote(d.reason)).append(",\n");
        out.append("  \"environment\": ").append(d.environmentJson).append(",\n");
        out.append("  \"session\": {\n");
        out.append("    \"duration_seconds\": ").append(fmt(d.durationSeconds)).append(",\n");
        out.append("    \"frames\": ").append(d.frames).append(",\n");
        out.append("    \"avg_fps\": ").append(fmt(d.avgFps)).append(",\n");
        out.append("    \"low_1_percent_fps\": ").append(fmt(d.low1Fps)).append(",\n");
        out.append("    \"frametime_ms\": {\"avg\": ").append(fmt(d.frameAvgMs))
                .append(", \"p50\": ").append(fmt(d.frameP50))
                .append(", \"p95\": ").append(fmt(d.frameP95))
                .append(", \"p99\": ").append(fmt(d.frameP99))
                .append(", \"max\": ").append(fmt(d.frameMaxMs)).append("},\n");
        out.append("    \"hitch\": {\"gt50ms\": ").append(d.slow50)
                .append(", \"gt100ms\": ").append(d.slow100).append("},\n");
        out.append("    \"server_ticks\": {\"count\": ").append(d.serverTicks)
                .append(", \"avg_ms\": ").append(fmt(d.serverAvgMs))
                .append(", \"p50_ms\": ").append(fmt(d.serverP50Ms))
                .append(", \"p95_ms\": ").append(fmt(d.serverP95Ms))
                .append(", \"p99_ms\": ").append(fmt(d.serverP99Ms))
                .append(", \"max_ms\": ").append(fmt(d.serverMaxMs)).append("},\n");
        out.append("    \"client_ticks\": {\"count\": ").append(d.clientTicks)
                .append(", \"avg_ms\": ").append(fmt(d.clientAvgMs))
                .append(", \"p50_ms\": ").append(fmt(d.clientP50Ms))
                .append(", \"p95_ms\": ").append(fmt(d.clientP95Ms))
                .append(", \"p99_ms\": ").append(fmt(d.clientP99Ms))
                .append(", \"max_ms\": ").append(fmt(d.clientMaxMs)).append("},\n");
        out.append("    \"chunk_loads\": ").append(d.chunkLoads).append(",\n");
        out.append("    \"chunk_rebuild\": {\"count\": ").append(d.chunkRebuilds)
                .append(", \"avg_ms\": ").append(fmt(d.chunkRebuildAvgMs))
                .append(", \"p50_ms\": ").append(fmt(d.chunkRebuildP50Ms))
                .append(", \"p95_ms\": ").append(fmt(d.chunkRebuildP95Ms))
                .append(", \"p99_ms\": ").append(fmt(d.chunkRebuildP99Ms))
                .append(", \"max_ms\": ").append(fmt(d.chunkRebuildMaxMs)).append("},\n");
        out.append("    \"gc\": {\"count_delta\": ").append(d.gcDeltaCount)
                .append(", \"time_ms_delta\": ").append(d.gcDeltaTime)
                .append(", \"total_count\": ").append(d.mem.getGcCount())
                .append(", \"total_time_ms\": ").append(d.mem.getGcTimeMs()).append("},\n");
        out.append("    \"memory\": {\"heap_used_kb\": ").append(d.mem.getHeapUsed() / 1024L)
                .append(", \"heap_committed_kb\": ").append(d.mem.getHeapCommitted() / 1024L)
                .append(", \"heap_max_kb\": ").append(d.mem.getHeapMax() / 1024L)
                .append(", \"rss_kb\": ").append(d.mem.getRssKb())
                .append(", \"hwm_kb\": ").append(d.mem.getHwmKb())
                .append(", \"threads\": ").append(d.mem.getThreads()).append("}\n");
        out.append("  },\n");
        out.append("  \"modules\": ").append(d.modulesJson).append("\n");
        out.append("}\n");
        return out.toString();
    }

    private static String fmt(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "0.0";
        }
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static final class ReportData {
        final String timestamp;
        final String reason;
        final String environmentJson;
        final String modulesJson;
        final double durationSeconds;
        final long frames;
        final double avgFps;
        final double low1Fps;
        final double frameAvgMs;
        final double frameP50;
        final double frameP95;
        final double frameP99;
        final double frameMaxMs;
        final long slow50;
        final long slow100;
        final long serverTicks;
        final double serverAvgMs;
        final double serverP50Ms;
        final double serverP95Ms;
        final double serverP99Ms;
        final double serverMaxMs;
        final long clientTicks;
        final double clientAvgMs;
        final double clientP50Ms;
        final double clientP95Ms;
        final double clientP99Ms;
        final double clientMaxMs;
        final long chunkLoads;
        final long chunkRebuilds;
        final double chunkRebuildAvgMs;
        final double chunkRebuildP50Ms;
        final double chunkRebuildP95Ms;
        final double chunkRebuildP99Ms;
        final double chunkRebuildMaxMs;
        final MemorySampler.Snapshot mem;
        final long gcDeltaCount;
        final long gcDeltaTime;

        ReportData(String timestamp, String reason, String environmentJson, String modulesJson,
                   double durationSeconds, long frames, double avgFps, double low1Fps,
                   double frameAvgMs, double frameP50, double frameP95, double frameP99, double frameMaxMs,
                   long slow50, long slow100,
                   long serverTicks, double serverAvgMs, double serverP50Ms, double serverP95Ms, double serverP99Ms, double serverMaxMs,
                   long clientTicks, double clientAvgMs, double clientP50Ms, double clientP95Ms, double clientP99Ms, double clientMaxMs,
                   long chunkLoads, long chunkRebuilds, double chunkRebuildAvgMs,
                   double chunkRebuildP50Ms, double chunkRebuildP95Ms, double chunkRebuildP99Ms,
                   double chunkRebuildMaxMs, MemorySampler.Snapshot mem, long gcDeltaCount, long gcDeltaTime) {
            this.timestamp = timestamp;
            this.reason = reason;
            this.environmentJson = environmentJson;
            this.modulesJson = modulesJson;
            this.durationSeconds = durationSeconds;
            this.frames = frames;
            this.avgFps = avgFps;
            this.low1Fps = low1Fps;
            this.frameAvgMs = frameAvgMs;
            this.frameP50 = frameP50;
            this.frameP95 = frameP95;
            this.frameP99 = frameP99;
            this.frameMaxMs = frameMaxMs;
            this.slow50 = slow50;
            this.slow100 = slow100;
            this.serverTicks = serverTicks;
            this.serverAvgMs = serverAvgMs;
            this.serverP50Ms = serverP50Ms;
            this.serverP95Ms = serverP95Ms;
            this.serverP99Ms = serverP99Ms;
            this.serverMaxMs = serverMaxMs;
            this.clientTicks = clientTicks;
            this.clientAvgMs = clientAvgMs;
            this.clientP50Ms = clientP50Ms;
            this.clientP95Ms = clientP95Ms;
            this.clientP99Ms = clientP99Ms;
            this.clientMaxMs = clientMaxMs;
            this.chunkLoads = chunkLoads;
            this.chunkRebuilds = chunkRebuilds;
            this.chunkRebuildAvgMs = chunkRebuildAvgMs;
            this.chunkRebuildP50Ms = chunkRebuildP50Ms;
            this.chunkRebuildP95Ms = chunkRebuildP95Ms;
            this.chunkRebuildP99Ms = chunkRebuildP99Ms;
            this.chunkRebuildMaxMs = chunkRebuildMaxMs;
            this.mem = mem;
            this.gcDeltaCount = gcDeltaCount;
            this.gcDeltaTime = gcDeltaTime;
        }
    }
}
