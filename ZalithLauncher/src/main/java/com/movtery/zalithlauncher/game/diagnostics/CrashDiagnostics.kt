/*
 * Secco Launcher
 * Derived from Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.diagnostics

import android.os.Build
import android.os.Process
import com.movtery.zalithlauncher.bridge.LoggerBridge
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Game crash diagnostics for the in-process Minecraft JVM.
 *
 * A session writes into `<external files>/diagnostics/<timestamp>_<version>/`:
 * - session.log          timestamped events, renderer/GL stages, watcher notes
 * - stdout.log           complete Minecraft JVM stdout (session IDs redacted)
 * - stderr.log           complete Minecraft JVM stderr (session IDs redacted)
 * - last_2000_lines.log  rolling pre-crash buffer, last 2000 lines
 * - oom.log              OutOfMemoryError records
 * - jvm_crash.log        JVM fatal crash / signal / hs_err records
 * - android_crash.log    Android-side crash information (best effort)
 * - exit_info.log        Java process exit status and exit code
 *
 * The stdout/stderr files are written by the native logger thread without fsync,
 * so the cost per line stays low. A background watcher tails those files to keep
 * the ring buffer, detect error patterns, and log renderer/OpenGL lines.
 */
object CrashDiagnostics {
    private const val TAG = "CrashDiagnostics"
    private const val RING_MAX_LINES = 2000
    private const val POLL_INTERVAL_MS = 500L
    private const val RING_WRITE_INTERVAL_MS = 1000L
    private const val MAX_GL_TRACE_LINES = 400
    private const val MAX_SPECIAL_HITS = 200
    private const val MAX_PARTIAL_BYTES = 64 * 1024
    private const val MAX_READ_PER_POLL = 1024 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val timeFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US) }

    private val ring = ArrayDeque<String>()
    private var ringDirty = false
    private var lastRingWrite = 0L
    private var glTraceCount = 0
    private var oomHits = 0
    private var jvmCrashHits = 0
    private var lastOomLine = ""
    private var lastJvmCrashLine = ""
    private var lastOomAt = 0L
    private var lastJvmCrashAt = 0L

    private class StreamState {
        var offset = 0L
        val pending = ByteArrayOutputStream()
    }

    private val outState = StreamState()
    private val errState = StreamState()

    @Volatile
    private var sessionDir: File? = null

    @Volatile
    private var sessionGameDir: File? = null

    @Volatile
    private var sessionActive = false

    @Volatile
    private var sessionStartTime = 0L

    @Volatile
    private var exitRecorded = false

    private var watcherJob: Job? = null
    private var finished = false

    private val oomPattern = Regex(
        "OutOfMemoryError|Java heap space|GC overhead limit exceeded|native memory allocation .*failed|Unable to create new native thread",
        RegexOption.IGNORE_CASE
    )
    private val jvmCrashPattern = Regex(
        "A fatal error has been detected by the Java Runtime Environment|SIGSEGV|SIGABRT|SIGBUS|SIGILL|SIGFPE|EXCEPTION_ACCESS_VIOLATION|hs_err_pid",
        RegexOption.IGNORE_CASE
    )
    private val glPattern = Regex(
        "OpenGL|GLFW|EGL|GLES|LWJGL|Mesa|Zink|Vulkan|GL context|eglInitialize",
        RegexOption.IGNORE_CASE
    )

    private fun now(): String = timeFormat.get()?.format(Date()) ?: ""

    /**
     * Start a new diagnostics session. Old session state is finalized first.
     */
    fun startSession(versionName: String, gameDir: File?): File? {
        synchronized(lock) {
            if (sessionActive) {
                finishSessionLocked(null, false, "new session started")
            }

            val base = PathManager.DIR_DIAGNOSTICS
            if (!base.exists() && !base.mkdirs()) {
                Logger.warning(TAG, "Unable to create diagnostics directory: ${base.absolutePath}")
                return null
            }
            recoverPreviousSession(base)

            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val safeName = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifEmpty { "game" }
            var dir = File(base, "${stamp}_$safeName")
            var index = 1
            while (dir.exists()) {
                dir = File(base, "${stamp}_${safeName}_${index++}")
            }
            if (!dir.mkdirs()) {
                Logger.warning(TAG, "Unable to create diagnostics session directory: ${dir.absolutePath}")
                return null
            }

            ring.clear()
            ringDirty = false
            lastRingWrite = 0L
            glTraceCount = 0
            oomHits = 0
            jvmCrashHits = 0
            lastOomLine = ""
            lastJvmCrashLine = ""
            lastOomAt = 0L
            lastJvmCrashAt = 0L
            outState.offset = 0L
            outState.pending.reset()
            errState.offset = 0L
            errState.pending.reset()

            sessionDir = dir
            sessionGameDir = gameDir
            sessionStartTime = System.currentTimeMillis()
            exitRecorded = false
            finished = false
            sessionActive = true

            appendSession(
                dir,
                "[${now()}] EVENT SESSION_START version=$versionName gameDir=${gameDir?.absolutePath ?: "unknown"} " +
                    "pid=${Process.myPid()} android=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER} ${Build.MODEL}"
            )

            val stdout = File(dir, "stdout.log")
            val stderr = File(dir, "stderr.log")
            runCatching {
                stdout.createNewFile()
                stderr.createNewFile()
                LoggerBridge.startDiagnosticCapture(stdout.absolutePath, stderr.absolutePath)
            }.onFailure { e ->
                appendFile(
                    File(dir, "android_crash.log"),
                    "[${now()}] ERROR native stdout/stderr capture unavailable: ${e.javaClass.name}: ${e.message}"
                )
            }

            writeMarker(base, dir, gameDir)
            watcherJob = scope.launch { watchLoop(dir) }
            return dir
        }
    }

    /**
     * Record a timestamped startup stage (renderer, OpenGL, JVM start/exit, ...).
     */
    fun stage(name: String, detail: String = "") {
        val dir = sessionDir ?: return
        synchronized(lock) {
            if (!sessionActive) return
            val line = "[${now()}] STAGE $name" + if (detail.isNotBlank()) " | $detail" else ""
            appendSession(dir, line)
            addRingLocked(line)
        }
    }

    /**
     * Record the Java process exit status and exit code. Idempotent per session.
     */
    fun onJvmExit(exitCode: Int, isSignal: Boolean) {
        synchronized(lock) {
            val dir = sessionDir ?: return
            if (!sessionActive || exitRecorded) return
            exitRecorded = true
            val clean = exitCode == 0 && !isSignal
            appendSession(
                dir,
                "[${now()}] EVENT JVM_PROCESS_EXIT exitCode=$exitCode isSignal=$isSignal clean=$clean " +
                    "process=in-process JVM (JLI_Launch inside launcher process)"
            )
            appendFile(
                File(dir, "exit_info.log"),
                buildString {
                    appendLine("time=${now()}")
                    appendLine("process=in-process JVM (JLI_Launch inside launcher process)")
                    appendLine("exitCode=$exitCode")
                    appendLine("isSignal=$isSignal")
                    appendLine("clean=$clean")
                    appendLine("pid=${Process.myPid()}")
                }
            )
            if (!clean) {
                jvmCrashHits++
                appendFile(
                    File(dir, "jvm_crash.log"),
                    "[${now()}] JVM_PROCESS_EXIT exitCode=$exitCode isSignal=$isSignal\n--- context (last 60 lines) ---\n${ringTailLocked(60)}\n---"
                )
            }
        }
    }

    /**
     * Best-effort Android-side crash capture from the default uncaught exception handler.
     */
    fun onAndroidUncaught(throwable: Throwable) {
        val dir = sessionDir ?: return
        synchronized(lock) {
            if (!sessionActive) return
            runCatching {
                pollStreamLocked(dir, File(dir, "stdout.log"), outState, "stdout")
                pollStreamLocked(dir, File(dir, "stderr.log"), errState, "stderr")
                flushRingLocked(dir)
            }
            appendFile(
                File(dir, "android_crash.log"),
                buildString {
                    appendLine("[${now()}] ANDROID_UNCAUGHT_EXCEPTION thread=${Thread.currentThread().name}")
                    appendLine(throwable.stackTraceToString())
                    appendLine("--- last log lines (tail 100; full buffer in last_2000_lines.log) ---")
                    appendLine(ringTailLocked(100))
                }
            )
            appendSession(
                dir,
                "[${now()}] EVENT ANDROID_UNCAUGHT_EXCEPTION ${throwable.javaClass.name}: ${throwable.message}"
            )
            runCatching {
                val logcat = readLogcatCrash()
                if (logcat.isNotBlank()) {
                    appendFile(File(dir, "android_crash.log"), "[${now()}] LOGCAT_CRASH_BUFFER\n$logcat")
                }
            }
        }
    }

    /**
     * Finish the current session. Safe to call more than once and from any thread.
     */
    fun finishSession(exitCode: Int?, isSignal: Boolean, reason: String) {
        synchronized(lock) {
            finishSessionLocked(exitCode, isSignal, reason)
        }
    }

    private fun finishSessionLocked(exitCode: Int?, isSignal: Boolean, reason: String) {
        val dir = sessionDir ?: return
        if (!sessionActive || finished) return
        finished = true

        runCatching {
            pollStreamLocked(dir, File(dir, "stdout.log"), outState, "stdout")
            pollStreamLocked(dir, File(dir, "stderr.log"), errState, "stderr")
            flushPartialLocked(dir, outState, "stdout")
            flushPartialLocked(dir, errState, "stderr")
        }
        flushRingLocked(dir)
        runCatching { copyNewHsErrFiles(dir, sessionGameDir, sessionStartTime) }

        val clean = exitCode == 0 && !isSignal
        appendSession(
            dir,
            "[${now()}] EVENT SESSION_END reason=$reason exitCode=${exitCode ?: "unknown"} isSignal=$isSignal clean=$clean"
        )
        if (!exitRecorded && exitCode != null) {
            exitRecorded = true
            appendFile(
                File(dir, "exit_info.log"),
                buildString {
                    appendLine("time=${now()}")
                    appendLine("process=in-process JVM (JLI_Launch inside launcher process)")
                    appendLine("exitCode=$exitCode")
                    appendLine("isSignal=$isSignal")
                    appendLine("clean=$clean")
                    appendLine("reason=$reason")
                    appendLine("pid=${Process.myPid()}")
                }
            )
        }

        runCatching { LoggerBridge.stopDiagnosticCapture() }
        watcherJob?.cancel()
        watcherJob = null
        sessionActive = false
        File(PathManager.DIR_DIAGNOSTICS, "active_session.txt").takeIf { it.isFile }?.delete()

        sessionDir = null
        sessionGameDir = null
    }

    private suspend fun watchLoop(dir: File) {
        val stdout = File(dir, "stdout.log")
        val stderr = File(dir, "stderr.log")
        var active = true
        while (active) {
            runCatching {
                synchronized(lock) {
                    if (!sessionActive) {
                        active = false
                    } else {
                        pollStreamLocked(dir, stdout, outState, "stdout")
                        pollStreamLocked(dir, stderr, errState, "stderr")
                        val nowMs = System.currentTimeMillis()
                        if (ringDirty && nowMs - lastRingWrite >= RING_WRITE_INTERVAL_MS) {
                            flushRingLocked(dir)
                        }
                    }
                }
            }.onFailure { Logger.warning(TAG, "Diagnostics watcher error", it) }
            if (active) delay(POLL_INTERVAL_MS)
        }
    }

    private fun pollStreamLocked(dir: File, file: File, state: StreamState, stream: String) {
        if (!file.isFile) return
        val length = file.length()
        if (length < state.offset) {
            // file was truncated; start over
            state.offset = 0L
            state.pending.reset()
        }
        val available = length - state.offset
        if (available <= 0L) return
        val readSize = minOf(available, MAX_READ_PER_POLL.toLong()).toInt()
        val bytes = ByteArray(readSize)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(state.offset)
            var read = 0
            while (read < readSize) {
                val n = raf.read(bytes, read, readSize - read)
                if (n < 0) break
                read += n
            }
            if (read <= 0) return
            state.offset += read
            state.pending.write(bytes, 0, read)
        }

        val all = state.pending.toByteArray()
        var lineStart = 0
        for (i in all.indices) {
            if (all[i] == '\n'.code.toByte()) {
                val line = String(all, lineStart, i - lineStart, Charsets.UTF_8).trimEnd('\r')
                handleLineLocked(dir, stream, line)
                lineStart = i + 1
            }
        }
        if (lineStart > 0) {
            state.pending.reset()
            if (lineStart < all.size) {
                state.pending.write(all, lineStart, all.size - lineStart)
            }
        } else if (state.pending.size() > MAX_PARTIAL_BYTES) {
            val line = String(state.pending.toByteArray(), Charsets.UTF_8)
            state.pending.reset()
            handleLineLocked(dir, stream, line)
        }
    }

    private fun flushPartialLocked(dir: File, state: StreamState, stream: String) {
        if (state.pending.size() == 0) return
        val line = String(state.pending.toByteArray(), Charsets.UTF_8).trimEnd('\r')
        state.pending.reset()
        if (line.isNotEmpty()) handleLineLocked(dir, stream, line)
    }

    private fun handleLineLocked(dir: File, stream: String, line: String) {
        addRingLocked(line)
        if (line.isEmpty()) return

        if (oomHits < MAX_SPECIAL_HITS && oomPattern.containsMatchIn(line)) {
            val nowMs = System.currentTimeMillis()
            if (line != lastOomLine || nowMs - lastOomAt > 5000) {
                lastOomLine = line
                lastOomAt = nowMs
                oomHits++
                appendFile(
                    File(dir, "oom.log"),
                    buildString {
                        appendLine("[${now()}] OOM_DETECTED [$stream] $line")
                        appendLine("--- context (last 60 lines) ---")
                        appendLine(ringTailLocked(60))
                        appendLine("---")
                    }
                )
                appendSession(dir, "[${now()}] EVENT OOM_DETECTED [$stream] ${line.take(300)}")
            }
        }

        if (jvmCrashHits < MAX_SPECIAL_HITS && jvmCrashPattern.containsMatchIn(line)) {
            val nowMs = System.currentTimeMillis()
            if (line != lastJvmCrashLine || nowMs - lastJvmCrashAt > 5000) {
                lastJvmCrashLine = line
                lastJvmCrashAt = nowMs
                jvmCrashHits++
                appendFile(
                    File(dir, "jvm_crash.log"),
                    buildString {
                        appendLine("[${now()}] JVM_CRASH_DETECTED [$stream] $line")
                        appendLine("--- context (last 120 lines) ---")
                        appendLine(ringTailLocked(120))
                        appendLine("---")
                    }
                )
                appendSession(dir, "[${now()}] EVENT JVM_CRASH_DETECTED [$stream] ${line.take(300)}")
            }
        }

        if (glTraceCount < MAX_GL_TRACE_LINES && glPattern.containsMatchIn(line)) {
            glTraceCount++
            appendSession(dir, "[${now()}] GL_TRACE [$stream] ${line.take(500)}")
        }
    }

    private fun addRingLocked(line: String) {
        ring.addLast(line)
        while (ring.size > RING_MAX_LINES) ring.removeFirst()
        ringDirty = true
    }

    private fun ringTailLocked(maxLines: Int): String {
        if (ring.isEmpty()) return ""
        return ring.takeLast(maxLines).joinToString("\n")
    }

    private fun flushRingLocked(dir: File) {
        val content = ring.joinToString("\n") + if (ring.isNotEmpty()) "\n" else ""
        val target = File(dir, "last_2000_lines.log")
        val tmp = File(dir, "last_2000_lines.log.tmp")
        runCatching {
            tmp.writeText(content)
            if (!tmp.renameTo(target)) {
                target.writeText(content)
                tmp.delete()
            }
        }.onFailure { Logger.warning(TAG, "Unable to write last_2000_lines.log", it) }
        ringDirty = false
        lastRingWrite = System.currentTimeMillis()
    }

    private fun appendSession(dir: File, line: String) {
        appendFile(File(dir, "session.log"), line)
    }

    private fun appendFile(file: File, text: String) {
        runCatching {
            file.parentFile?.let { parent -> if (!parent.exists()) parent.mkdirs() }
            FileOutputStream(file, true).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                if (!text.endsWith("\n")) out.write('\n'.code)
            }
        }.onFailure { Logger.warning(TAG, "Unable to append ${file.name}", it) }
    }

    private fun writeMarker(base: File, dir: File, gameDir: File?) {
        runCatching {
            File(base, "active_session.txt").writeText(
                buildString {
                    appendLine("dir=${dir.absolutePath}")
                    appendLine("pid=${Process.myPid()}")
                    appendLine("startedAt=${sessionStartTime}")
                    appendLine("gameDir=${gameDir?.absolutePath ?: ""}")
                }
            )
        }
    }

    private fun parseMarker(file: File): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            file.readLines().forEach { line ->
                val index = line.indexOf('=')
                if (index > 0) {
                    map[line.substring(0, index).trim()] = line.substring(index + 1).trim()
                }
            }
        }
        return map
    }

    /**
     * When a previous game session did not write a clean exit, record that fact in its folder.
     * This is the best signal for Android process death, native crash or JVM fatal crash.
     */
    private fun recoverPreviousSession(base: File) {
        val marker = File(base, "active_session.txt")
        if (!marker.isFile) return
        val values = parseMarker(marker)
        marker.delete()
        val dirPath = values["dir"] ?: return
        val prevDir = File(dirPath)
        if (!prevDir.isDirectory) return
        val startedAt = values["startedAt"]?.toLongOrNull() ?: 0L
        val prevPid = values["pid"] ?: "?"
        val prevGameDir = values["gameDir"]?.takeIf { it.isNotEmpty() }?.let { File(it) }
        val stamp = now()
        appendFile(
            File(prevDir, "android_crash.log"),
            "[$stamp] PREVIOUS_SESSION_UNEXPECTED_END Previous game session did not record a clean exit. " +
                "Android process death, JVM fatal crash or native crash is suspected. pid=$prevPid startedAt=$startedAt"
        )
        appendSession(prevDir, "[$stamp] EVENT PREVIOUS_SESSION_UNEXPECTED_END pid=$prevPid")
        runCatching { copyNewHsErrFiles(prevDir, prevGameDir, startedAt) }

        // Reading logcat is restricted on modern Android; keep this best effort and off the launch path.
        scope.launch {
            runCatching {
                val logcat = readLogcatCrash(brief = true)
                if (logcat.isNotBlank()) {
                    appendFile(File(prevDir, "android_crash.log"), "[${now()}] LOGCAT_CRASH_BUFFER\n$logcat")
                }
            }
        }
    }

    private fun copyNewHsErrFiles(dir: File, gameDir: File?, since: Long) {
        if (gameDir == null) return
        val files = gameDir.listFiles { f -> f.isFile && f.name.startsWith("hs_err_pid") && f.name.endsWith(".log") }
            ?: return
        files.filter { since == 0L || it.lastModified() >= since - 2000L }.forEach { src ->
            val dest = File(dir, src.name)
            if (!dest.exists()) {
                src.copyTo(dest, overwrite = true)
                appendFile(
                    File(dir, "jvm_crash.log"),
                    "[${now()}] HS_ERR_FILE_FOUND ${src.name} (copied from ${src.absolutePath})"
                )
                appendSession(dir, "[${now()}] EVENT HS_ERR_FILE_FOUND ${src.name}")
            }
        }
    }

    /**
     * Best-effort read of the crash logcat buffer. Output goes to a file so a stuck
     * logcat process can be destroyed without blocking on a pipe.
     */
    private fun readLogcatCrash(brief: Boolean = false): String {
        val tmp = File(PathManager.DIR_CACHE, "secco_logcat_crash.tmp")
        return runCatching {
            tmp.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val process = ProcessBuilder(
                "logcat", "-d", "-b", "crash", "-t", if (brief) "150" else "300"
            )
                .redirectErrorStream(true)
                .redirectOutput(tmp)
                .start()
            process.waitFor(1200, TimeUnit.MILLISECONDS)
            if (process.isAlive) process.destroyForcibly()
            val text = if (tmp.isFile) tmp.readText().take(64 * 1024) else ""
            tmp.delete()
            text
        }.getOrElse {
            tmp.delete()
            ""
        }
    }
}
