package com.secco.suite.diag;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.config.SuiteConfig;
import com.secco.suite.core.SuiteLog;
import com.secco.suite.core.ThrottleFlags;
import com.secco.suite.util.Json;

import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounded, asynchronous JSONL diagnostics writer.
 * Hot game threads only offer one short String; one daemon writer thread flushes and rotates.
 */
public final class DiagnosticsService {
    private final SuiteConfig config;
    private final SuiteEnvironment env;
    private final SuiteLog log;
    private final Path file;
    private final Path oldFile;
    private final long maxBytes;
    private final ArrayBlockingQueue<String> queue;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong dropped = new AtomicLong();
    private Thread writerThread;

    public DiagnosticsService(SuiteConfig config, SuiteEnvironment env, SuiteLog log) {
        this.config = config;
        this.env = env;
        this.log = log;
        this.file = env.getLogDir().resolve("secco-suite.log");
        this.oldFile = env.getLogDir().resolve("secco-suite.log.old");
        this.maxBytes = config.getDiagnosticsMaxLogBytes();
        this.queue = new ArrayBlockingQueue<String>(config.getDiagnosticsQueueCapacity());
    }

    public Path getFile() {
        return file;
    }

    public long getDropped() {
        return dropped.get();
    }

    public boolean isEnabled() {
        return config.isDiagnosticsEnabled();
    }

    public void start() {
        if (!config.isDiagnosticsEnabled()) {
            return;
        }
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            if (Files.isRegularFile(file) && Files.size(file) >= maxBytes) {
                rotate();
            }
        } catch (IOException e) {
            log.warn("Could not prepare diagnostics directory: " + e.getMessage());
        }
        writerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                writerLoop();
            }
        }, "SeccoSuite-Diag");
        writerThread.setDaemon(true);
        writerThread.start();
    }

    private void rotate() {
        try {
            Files.deleteIfExists(oldFile);
            if (Files.isRegularFile(file)) {
                Files.move(file, oldFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.warn("Could not rotate diagnostics log: " + e.getMessage());
        }
    }

    private void writerLoop() {
        BufferedWriter writer = null;
        long written = 0L;
        long lastFlush = System.currentTimeMillis();
        int pending = 0;
        try {
            writer = openWriter();
            while (running.get() || !queue.isEmpty()) {
                String line;
                try {
                    line = queue.poll(250L, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    line = null;
                }
                if (line != null) {
                    writer.write(line);
                    writer.newLine();
                    written += line.length() + 1L;
                    pending++;
                }
                long now = System.currentTimeMillis();
                if (pending > 0 && (pending >= 32 || now - lastFlush >= 1000L || line == null)) {
                    writer.flush();
                    pending = 0;
                    lastFlush = now;
                    if (written >= maxBytes) {
                        writer.close();
                        rotate();
                        writer = openWriter();
                        written = 0L;
                    }
                }
            }
            if (pending > 0) {
                writer.flush();
            }
        } catch (IOException e) {
            log.error("Diagnostics writer failed: " + e.getMessage(), e);
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private BufferedWriter openWriter() throws IOException {
        Files.createDirectories(file.getParent());
        return new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(file.toFile(), true), StandardCharsets.UTF_8));
    }

    public void event(String event, String message) {
        event(event, message, false);
    }

    /** Important events bypass throttle backoff so lifecycle/failure signals are not dropped. */
    public void event(String event, String message, boolean important) {
        if (!running.get() || !config.isDiagnosticsEnabled()) {
            return;
        }
        String line = baseJson("EVENT")
                + ",\"event\":" + Json.quote(event)
                + ",\"msg\":" + Json.quote(message) + "}";
        enqueue(line, important);
    }

    public void snapshot(String reason, String extraJsonFields) {
        if (!running.get() || !config.isDiagnosticsEnabled()) {
            return;
        }
        MemorySampler.Snapshot s = MemorySampler.capture();
        StringBuilder out = new StringBuilder(384);
        out.append(baseJson("SNAPSHOT"));
        out.append(",\"reason\":").append(Json.quote(reason));
        out.append(",\"heap_used_kb\":").append(s.getHeapUsed() / 1024L);
        out.append(",\"heap_committed_kb\":").append(s.getHeapCommitted() / 1024L);
        out.append(",\"heap_max_kb\":").append(s.getHeapMax() / 1024L);
        out.append(",\"gc_count\":").append(s.getGcCount());
        out.append(",\"gc_time_ms\":").append(s.getGcTimeMs());
        out.append(",\"rss_kb\":").append(s.getRssKb());
        out.append(",\"hwm_kb\":").append(s.getHwmKb());
        out.append(",\"threads\":").append(s.getThreads());
        out.append(",\"diag_dropped\":").append(dropped.get());
        if (extraJsonFields != null && !extraJsonFields.isEmpty()) {
            out.append(',').append(extraJsonFields);
        }
        out.append('}');
        enqueue(out.toString(), false);
    }

    private String baseJson(String type) {
        return "{\"ts\":" + Json.quote(Instant.now().toString())
                + ",\"mono_ms\":" + (System.nanoTime() / 1000000L)
                + ",\"type\":" + Json.quote(type);
    }

    private void enqueue(String line, boolean important) {
        if (!important && ThrottleFlags.isThrottled()
                && queue.remainingCapacity() < (config.getDiagnosticsQueueCapacity() / 4)) {
            dropped.incrementAndGet();
            return;
        }
        if (!queue.offer(line)) {
            dropped.incrementAndGet();
        }
    }

    public void close() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        Thread t = writerThread;
        if (t != null) {
            try {
                t.join(2500L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (t.isAlive()) {
                t.interrupt();
            }
        }
    }
}
