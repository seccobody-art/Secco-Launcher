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

package com.movtery.zalithlauncher.game.performance

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.view.Display
import com.movtery.zalithlauncher.utils.platform.getMaxMemoryForSettings

enum class GpuFamily { ADRENO, MALI, XCLIPSE, POWERVR, OTHER }

/**
 * A snapshot of the hardware that matters for picking game settings.
 */
data class DeviceProfile(
    val totalRamMb: Int,
    val cpuCores: Int,
    val socName: String,
    val gpuVendor: String?,
    val gpuRenderer: String?,
    val gpuFamily: GpuFamily,
    /** Adreno 740 -> 740, Mali-G715 -> 715, unknown -> null */
    val gpuModelNumber: Int?,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val refreshRate: Float,
    /** OpenGL ES version string from the driver */
    val glVersion: String? = null,
    /** Free RAM reported by the system, in MB */
    val availableRamMb: Int = 0,
    /** True when Android reports a low memory state */
    val lowMemoryFlag: Boolean = false,
    /** Upper RAM limit the launcher settings allow, in MB */
    val maxHeapSettingMb: Int = 0,
    /** Shading language string from the GL driver */
    val shadingLanguage: String? = null,
    val eglVendor: String? = null,
    val eglVersion: String? = null,
    /** Highest OpenGL ES version the device declares, for example "3.2" */
    val glEsVersion: String? = null,
    /** True when the device declares both Vulkan hardware features */
    val vulkanSupported: Boolean = false,
    /** Vulkan API version from the system feature, for example "1.3.0" */
    val vulkanApiVersion: String? = null,
    /** Vulkan hardware level from the system feature */
    val vulkanLevel: Int? = null
)

object DeviceProfiler {
    private data class GlInfo(
        val vendor: String?,
        val renderer: String?,
        val version: String?,
        val shadingLanguage: String?,
        val eglVendor: String?,
        val eglVersion: String?,
        val contextCreated: Boolean
    )

    /**
     * Reads the device profile. Opens a tiny EGL context to read the GPU strings,
     * so call it off the main thread.
     */
    fun read(context: Context): DeviceProfile {
        val memoryInfo = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memoryInfo)
        val totalRamMb = (memoryInfo.totalMem / (1024L * 1024L)).toInt()
        val availableRamMb = (memoryInfo.availMem / (1024L * 1024L)).toInt()

        val metrics = context.resources.displayMetrics
        val refreshRate = runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            dm.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate
        }.getOrNull() ?: 60f

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
                .joinToString(" ")
        } else ""

        val pm = context.packageManager
        val features = pm.systemAvailableFeatures
        val glesVersion = readGlEsVersion(features)
        val vulkanSupported = runCatching {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) &&
                pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
        }.getOrDefault(false)
        val vulkanApiVersion = readVulkanApiVersion(features, vulkanSupported)
        val vulkanLevel = readVulkanLevel(features, vulkanSupported)

        val gl = readGlStrings()
        val vendor = gl.vendor
        val renderer = gl.renderer
        val lower = renderer?.lowercase().orEmpty()
        val family = when {
            "adreno" in lower -> GpuFamily.ADRENO
            "mali" in lower -> GpuFamily.MALI
            "xclipse" in lower -> GpuFamily.XCLIPSE
            "powervr" in lower -> GpuFamily.POWERVR
            else -> GpuFamily.OTHER
        }
        val modelNumber = when (family) {
            GpuFamily.ADRENO -> Regex("""adreno[^0-9]*(\d{3})""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            GpuFamily.MALI -> Regex("""mali-?g(\d+)""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            else -> null
        }

        val maxHeap = runCatching { getMaxMemoryForSettings(context) }.getOrDefault(0)

        return DeviceProfile(
            totalRamMb = totalRamMb,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            socName = soc.ifBlank { Build.HARDWARE.orEmpty() },
            gpuVendor = vendor,
            gpuRenderer = renderer,
            gpuFamily = family,
            gpuModelNumber = modelNumber,
            screenWidthPx = maxOf(metrics.widthPixels, metrics.heightPixels),
            screenHeightPx = minOf(metrics.widthPixels, metrics.heightPixels),
            refreshRate = refreshRate,
            glVersion = gl.version,
            availableRamMb = availableRamMb,
            lowMemoryFlag = memoryInfo.lowMemory,
            maxHeapSettingMb = maxHeap,
            shadingLanguage = gl.shadingLanguage,
            eglVendor = gl.eglVendor,
            eglVersion = gl.eglVersion,
            glEsVersion = glesVersion,
            vulkanSupported = vulkanSupported,
            vulkanApiVersion = vulkanApiVersion,
            vulkanLevel = vulkanLevel
        )
    }

    /** Highest OpenGL ES version declared by the system, for example "3.2" */
    private fun readGlEsVersion(features: Array<android.content.pm.FeatureInfo>?): String? {
        val value = features?.map { it.reqGlEsVersion }?.filter { it > 0 }?.maxOrNull() ?: return null
        val major = value shr 16
        val minor = value and 0xFFFF
        return "$major.$minor"
    }

    /** Vulkan API version from the system Vulkan feature, for example "1.3.0" */
    private fun readVulkanApiVersion(features: Array<android.content.pm.FeatureInfo>?, supported: Boolean): String? {
        if (!supported) return null
        val value = features?.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            ?.version?.takeIf { it > 0 } ?: return null
        val major = (value ushr 22) and 0x3FF
        val minor = (value ushr 12) and 0x3FF
        val patch = value and 0xFFF
        return "$major.$minor.$patch"
    }

    private fun readVulkanLevel(features: Array<android.content.pm.FeatureInfo>?, supported: Boolean): Int? {
        if (!supported) return null
        return features?.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }
            ?.version?.takeIf { it >= 0 }
    }

    /**
     * Returns GL_VENDOR, GL_RENDERER, GL_VERSION and other driver strings.
     * Null fields mean that no EGL context could be created.
     */
    private fun readGlStrings(): GlInfo {
        val empty = GlInfo(null, null, null, null, null, null, false)
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return empty
        if (!EGL14.eglInitialize(display, null, 0, null, 0)) return empty

        val eglVendor = runCatching { EGL14.eglQueryString(display, EGL14.EGL_VENDOR) }.getOrNull()
        val eglVersion = runCatching { EGL14.eglQueryString(display, EGL14.EGL_VERSION) }.getOrNull()

        try {
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            val chosen = EGL14.eglChooseConfig(
                display,
                intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE),
                0, configs, 0, 1, numConfigs, 0
            )
            val config = configs[0]
            if (!chosen || numConfigs[0] == 0 || config == null) {
                return empty.copy(eglVendor = eglVendor, eglVersion = eglVersion)
            }

            //Try an OpenGL ES 3 context first, then fall back to ES 2
            var context = EGL14.EGL_NO_CONTEXT
            for (clientVersion in intArrayOf(3, 2)) {
                context = EGL14.eglCreateContext(
                    display, config, EGL14.EGL_NO_CONTEXT,
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, clientVersion, EGL14.EGL_NONE), 0
                )
                if (context != EGL14.EGL_NO_CONTEXT) break
            }
            if (context == EGL14.EGL_NO_CONTEXT) {
                return empty.copy(eglVendor = eglVendor, eglVersion = eglVersion)
            }

            try {
                if (!EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)) {
                    return empty.copy(eglVendor = eglVendor, eglVersion = eglVersion)
                }
                val info = GlInfo(
                    vendor = GLES20.glGetString(GLES20.GL_VENDOR),
                    renderer = GLES20.glGetString(GLES20.GL_RENDERER),
                    version = GLES20.glGetString(GLES20.GL_VERSION),
                    shadingLanguage = GLES20.glGetString(GLES20.GL_SHADING_LANGUAGE_VERSION),
                    eglVendor = eglVendor,
                    eglVersion = eglVersion,
                    contextCreated = true
                )
                return info
            } finally {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroyContext(display, context)
            }
        } finally {
            EGL14.eglTerminate(display)
        }
    }
}
