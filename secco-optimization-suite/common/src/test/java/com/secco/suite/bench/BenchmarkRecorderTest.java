package com.secco.suite.bench;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.core.SuiteLog;
import com.secco.suite.diag.DiagnosticsService;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class BenchmarkRecorderTest {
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
    public void recordsFramesTicksHitchesAndWritesReport() throws Exception {
        Path game = Files.createTempDirectory("secco-bench-test");
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment env = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.20.1")
                .detectedMod("sodium", "0.5.8")
                .build();
        SuiteConfig config = SuiteConfig.load(configDir, LOG);
        DiagnosticsService diagnostics = new DiagnosticsService(config, env, LOG);
        diagnostics.start();
        BenchmarkRecorder recorder = new BenchmarkRecorder(env, config, diagnostics, LOG);
        recorder.setEnabled(true);
        recorder.startSession("test");
        // Warm the lazy MXBean/GC capture, then restart the session so the synthetic frame
        // times start from a fresh baseline instead of measuring test harness setup time.
        recorder.startSession("test");

        long t0 = System.nanoTime();
        long t = t0;
        for (int i = 1; i <= 300; i++) {
            t += 16666667L;
            if (i == 150) {
                t += 120000000L;
            }
            recorder.recordFrame(t);
        }
        for (int i = 0; i < 20; i++) {
            long start = t + i * 50000000L;
            recorder.recordServerTickStart(start);
            recorder.recordServerTickEnd(start + 12000000L);
            recorder.recordClientTickStart(start);
            recorder.recordClientTickEnd(start + 5000000L);
        }
        recorder.recordChunkLoad();
        recorder.recordChunkLoad();
        recorder.recordChunkRebuild(2000000L);
        recorder.recordChunkRebuild(4000000L);
        recorder.recordChunkRebuild(10000000L);

        String path = recorder.writeReport("test");
        assertTrue(path.endsWith(".json"));
        String json = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"schema\": \"secco-benchmark-v1\""));
        assertTrue(json.contains("\"gt100ms\": 1"));
        assertTrue(json.contains("\"chunk_loads\": 2"));
        assertTrue(json.contains("\"chunk_rebuild\": {\"count\": 3"));
        assertTrue(json.contains("\"avg_ms\": 5.333"));
        assertTrue(json.contains("\"p95_ms\": 10.000"));
        assertTrue(json.contains("\"max_ms\": 10.000"));
        assertTrue(json.contains("\"frames\": 300"));
        assertTrue(json.contains("\"server_ticks\""));
        assertTrue(json.contains("\"avg_fps\""));
        assertTrue(json.contains("\"sodium\""));

        assertTrue(recorder.statusText().contains("chunk_rebuilds=3"));
        String stop = recorder.stopAndReport("test_stop");
        assertTrue(stop.contains("report="));
        String status = recorder.statusText();
        assertNotNull(status);
        assertTrue(status.contains("active=false"));

        diagnostics.close();
        assertTrue(Files.isRegularFile(diagnostics.getFile()));
        String logText = new String(Files.readAllBytes(diagnostics.getFile()), StandardCharsets.UTF_8);
        assertTrue(logText.contains("\"type\":\"SNAPSHOT\"") || logText.contains("\"type\":\"EVENT\""));
        assertTrue(logText.contains("benchmark_start"));
    }

    @Test
    public void chunkRebuildTimingRecordsOnlyWhileSessionIsAttached() throws Exception {
        Path game = Files.createTempDirectory("secco-chunk-rebuild-timing");
        Path configDir = game.resolve("config").resolve("secco-suite");
        SuiteEnvironment env = new SuiteEnvironment.Builder(game, configDir)
                .logDir(game.resolve("logs").resolve("secco-suite"))
                .benchmarkDir(configDir.resolve("benchmark"))
                .minecraftVersion("1.21.11")
                .build();
        SuiteConfig config = SuiteConfig.load(configDir, LOG);
        DiagnosticsService diagnostics = new DiagnosticsService(config, env, LOG);
        diagnostics.start();
        BenchmarkRecorder recorder = new BenchmarkRecorder(env, config, diagnostics, LOG);
        recorder.setEnabled(true);

        ChunkRebuildTiming.begin();
        ChunkRebuildTiming.end();
        recorder.startSession("timing_test");
        String path = recorder.writeReport("timing_test");
        String json = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
        assertTrue("no rebuilds before a real build: " + json,
                json.contains("\"chunk_rebuild\": {\"count\": 0"));

        ChunkRebuildTiming.begin();
        long spinUntil = System.nanoTime() + 100000L;
        while (System.nanoTime() < spinUntil) {
            Thread.yield();
        }
        ChunkRebuildTiming.end();
        ChunkRebuildTiming.end();
        String path2 = recorder.writeReport("timing_test_2");
        String json2 = new String(Files.readAllBytes(Paths.get(path2)), StandardCharsets.UTF_8);
        assertTrue("one timed build expected: " + json2,
                json2.contains("\"chunk_rebuild\": {\"count\": 1"));

        String stop = recorder.stopAndReport("timing_test_stop");
        assertTrue(stop.contains("report="));
        ChunkRebuildTiming.begin();
        ChunkRebuildTiming.end();
        assertTrue(!recorder.isActive());
        diagnostics.close();
    }
}
