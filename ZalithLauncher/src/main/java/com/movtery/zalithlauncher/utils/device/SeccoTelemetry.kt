/*
 * Secco Launcher
 * Derived from Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.movtery.zalithlauncher.utils.device

import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "SeccoTelemetry"

@Suppress("unused")
object SeccoTelemetry {
    private var loaded = false

    init {
        try {
            System.loadLibrary("seccoglues")
            loaded = true
        } catch (e: UnsatisfiedLinkError) {
            Logger.error(TAG, "Failed to load seccoglues library", e)
            loaded = false
        }
    }

    val isAvailable: Boolean
        get() = loaded

    @JvmStatic
    private external fun nativeGetStats(): String?

    @JvmStatic
    private external fun nativeGetCaps(): String?

    @JvmStatic
    private external fun nativeResetStats()

    fun getStatsJson(): String? {
        if (!loaded) return null
        return try {
            synchronized(this) { nativeGetStats() }
        } catch (e: UnsatisfiedLinkError) {
            Logger.error(TAG, "nativeGetStats not found", e)
            null
        } catch (e: Exception) {
            Logger.error(TAG, "nativeGetStats failed", e)
            null
        }
    }

    fun getCapsJson(): String? {
        if (!loaded) return null
        return try {
            synchronized(this) { nativeGetCaps() }
        } catch (e: UnsatisfiedLinkError) {
            Logger.error(TAG, "nativeGetCaps not found", e)
            null
        } catch (e: Exception) {
            Logger.error(TAG, "nativeGetCaps failed", e)
            null
        }
    }

    fun resetStats() {
        if (!loaded) return
        try {
            synchronized(this) { nativeResetStats() }
        } catch (e: Exception) {
            Logger.error(TAG, "nativeResetStats failed", e)
        }
    }
}
