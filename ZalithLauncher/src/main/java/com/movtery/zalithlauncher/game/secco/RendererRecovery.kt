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

package com.movtery.zalithlauncher.game.secco

import com.movtery.zalithlauncher.game.renderer.RendererInterface
import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import com.movtery.zalithlauncher.game.renderer.config.GlobalRendererConfigStore
import com.movtery.zalithlauncher.game.renderer.config.RendererConfigSession
import com.movtery.zalithlauncher.game.renderer.renderers.SeccoRenderer
import com.tencent.mmkv.MMKV
import java.util.concurrent.TimeUnit

/**
 * Tracks renderer launch failures and offers a safe fallback / safe mode.
 * State is stored locally (MMKV); nothing is uploaded.
 *
 * Fallback and safe-mode state are kept in separate keys so one cannot
 * corrupt the other.
 */
object RendererRecovery {
    private const val MMKV_ID = "renderer_recovery"
    private const val KEY_FAILED_RENDERER = "failedRenderer"
    private const val KEY_CRASH_COUNT = "crashCount"
    private const val KEY_PENDING_SAFE_MODE = "pendingSafeMode"
    private const val KEY_LAST_RENDERER = "lastRenderer"
    private const val KEY_LAST_FAILURE_TIME = "lastFailureTime"
    private const val KEY_SAFE_MODE_APPLIED = "safeModeApplied"
    private const val KEY_PREVIOUS_PRESET = "previousPreset"

    // Crash records older than this are treated as a new incident.
    private const val CRASH_WINDOW_MS = 24L * 60L * 60L * 1000L
    // Stop changing settings after this many attempts to avoid infinite loops.
    private const val MAX_RECOVERY_ATTEMPTS = 6

    private val mmkv: MMKV by lazy { MMKV.mmkvWithID(MMKV_ID) }

    private fun safeDecodeString(key: String): String? = runCatching {
        mmkv.decodeString(key, null)
    }.getOrNull()

    private fun safeDecodeInt(key: String): Int = runCatching {
        mmkv.decodeInt(key, 0)
    }.getOrDefault(0)

    private fun safeDecodeLong(key: String): Long = runCatching {
        mmkv.decodeLong(key, 0L)
    }.getOrDefault(0L)

    private fun safeDecodeBool(key: String): Boolean = runCatching {
        mmkv.decodeBool(key, false)
    }.getOrDefault(false)

    fun recordLaunch(rendererId: String?) {
        if (rendererId.isNullOrBlank()) return
        mmkv.encode(KEY_LAST_RENDERER, rendererId)
    }

    fun recordFailure(rendererId: String?) {
        if (rendererId.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        val last = safeDecodeLong(KEY_LAST_FAILURE_TIME)
        val count = if (last == 0L || now - last > CRASH_WINDOW_MS) {
            // New incident window: reset the counter.
            1
        } else {
            safeDecodeInt(KEY_CRASH_COUNT) + 1
        }
        mmkv.encode(KEY_FAILED_RENDERER, rendererId)
        mmkv.encode(KEY_CRASH_COUNT, count)
        mmkv.encode(KEY_LAST_FAILURE_TIME, now)
    }

    fun clearFailure() {
        mmkv.removeValueForKey(KEY_FAILED_RENDERER)
        mmkv.removeValueForKey(KEY_CRASH_COUNT)
        mmkv.removeValueForKey(KEY_LAST_FAILURE_TIME)
        mmkv.removeValueForKey(KEY_PENDING_SAFE_MODE)
        mmkv.removeValueForKey(KEY_SAFE_MODE_APPLIED)
    }

    fun failedRendererId(): String? = safeDecodeString(KEY_FAILED_RENDERER)

    fun crashCount(): Int = safeDecodeInt(KEY_CRASH_COUNT)

    fun isCrashLoop(): Boolean = crashCount() >= 3

    fun requestSafeMode() {
        mmkv.encode(KEY_PENDING_SAFE_MODE, true)
    }

    fun consumeSafeMode(): Boolean {
        val v = safeDecodeBool(KEY_PENDING_SAFE_MODE)
        if (v) mmkv.removeValueForKey(KEY_PENDING_SAFE_MODE)
        return v
    }

    fun pendingSafeMode(): Boolean = safeDecodeBool(KEY_PENDING_SAFE_MODE)

    fun safeModeApplied(): Boolean = safeDecodeBool(KEY_SAFE_MODE_APPLIED)

    fun markSafeModeApplied() {
        mmkv.encode(KEY_SAFE_MODE_APPLIED, true)
    }

    /**
     * Returns a fallback renderer id based on real availability and
     * compatibility. Prefers Adreno-friendly Freedreno, then GL4ES, then
     * NGGL4ES (Krypton), then MobileGlues/Secco. Excludes the failed id.
     * Returns null when no alternative exists or recovery attempts are exhausted.
     */
    fun fallbackRendererId(
        failedId: String?,
        available: List<RendererInterface>,
        glesVersion: Int = 3
    ): String? {
        if (crashCount() >= MAX_RECOVERY_ATTEMPTS) return null
        val availableIds = available.map { it.getUniqueIdentifier() }.toSet()
        val availableById = available.associateBy { it.getUniqueIdentifier() }
        // Compatibility-ordered candidates. GLES3-only renderers are excluded
        // when the device reports less than GLES 3.
        val candidates = mutableListOf<String?>()
        // Freedreno (Adreno-native gallium) works on GLES2+.
        candidates += available.firstOrNull { it.getRendererId().contains("freedreno", ignoreCase = true) }?.getUniqueIdentifier()
        // GL4ES is GLES2-based and always a safe fallback.
        candidates += "8b52d82d-8f6d-4d3a-a767-dc93f8b72fc7"
        if (glesVersion >= 3) {
            // NGGL4ES / Krypton (GLES3).
            candidates += "e7b90ed6-e518-4d4e-93dc-5c7133cd5b31"
            // MobileGlues (non-Secco, GLES3).
            candidates += "acaf8100-bbaf-4d68-b30d-38bf42fcd640"
        }
        for (candidate in candidates) {
            if (candidate.isNullOrBlank()) continue
            if (candidate == failedId) continue
            if (candidate !in availableIds) continue
            // Extra guard: ensure candidate is not the Secco renderer that just failed.
            if (availableById[candidate]?.getRendererId()?.contains("mobileglues", ignoreCase = true) == true &&
                failedId?.let { availableById[it]?.getRendererId()?.contains("mobileglues", ignoreCase = true) } == true) {
                continue
            }
            return candidate
        }
        return available.firstOrNull { it.getUniqueIdentifier() != failedId }?.getUniqueIdentifier()
    }

    /**
     * Applies the Potato (safe) preset to the global Secco Renderer config.
     * Returns true on success.
     */
    fun applySafeMode(): Boolean {
        return try {
            val rendererId = SeccoRenderer.getUniqueIdentifier()
            GlobalRendererConfigStore.migrateLegacy(rendererId, SeccoRenderer.legacyConfigKeys)
            val session = RendererConfigSession(
                rendererId = rendererId,
                spec = SeccoRenderer.configSpec,
                localStore = GlobalRendererConfigStore,
                onValueChanged = SeccoRenderer::onConfigValueChanged
            )
            val state = session.states.firstOrNull { it.entry.id == "seccoPreset" } ?: return false
            // Store the current preset so normal mode can restore it.
            val current = (state.value as? ConfigScalar.IntValue)?.value ?: 3
            mmkv.encode(KEY_PREVIOUS_PRESET, current)
            state.saveValue(ConfigScalar.IntValue(1)) // Potato
            markSafeModeApplied()
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Restores the normal (balanced) preset. Used for "back to normal mode".
     */
    fun restoreNormalMode(): Boolean {
        return try {
            val rendererId = SeccoRenderer.getUniqueIdentifier()
            GlobalRendererConfigStore.migrateLegacy(rendererId, SeccoRenderer.legacyConfigKeys)
            val session = RendererConfigSession(
                rendererId = rendererId,
                spec = SeccoRenderer.configSpec,
                localStore = GlobalRendererConfigStore,
                onValueChanged = SeccoRenderer::onConfigValueChanged
            )
            val state = session.states.firstOrNull { it.entry.id == "seccoPreset" } ?: return false
            val previous = safeDecodeInt(KEY_PREVIOUS_PRESET).takeIf { it in 1..5 } ?: 3
            state.saveValue(ConfigScalar.IntValue(previous))
            mmkv.removeValueForKey(KEY_PREVIOUS_PRESET)
            clearFailure()
            true
        } catch (e: Exception) {
            false
        }
    }
}
