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

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.movtery.zalithlauncher.game.performance.DeviceProfile
import com.movtery.zalithlauncher.game.performance.DeviceProfiler
import com.movtery.zalithlauncher.game.performance.GpuFamily
import com.movtery.zalithlauncher.game.performance.PerformanceTuner
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.version.installed.GraphicsApi
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.unit.getOrMin
import com.movtery.zalithlauncher.utils.platform.getMaxMemoryForSettings

/** GPU and driver details found on this device. */
data class SeccoGpuInfo(
    val vendor: String?,
    val renderer: String?,
    val family: GpuFamily,
    val modelNumber: Int?,
    /** Short readable GPU name, for example "Adreno 610" */
    val displayName: String,
    /** OpenGL ES version string from the driver, if it could be read */
    val driverVersion: String?,
    val glVendor: String?,
    val glRenderer: String?,
    val glVersion: String?,
    val shadingLanguage: String?,
    val eglVendor: String?,
    val eglVersion: String?
)

/** OpenGL ES state read from the driver and the system feature list. */
data class SeccoOpenGlInfo(
    /** True when the device has a GL ES driver and a context could be created */
    val supported: Boolean,
    /** Highest GL ES version declared by the system, for example "3.2" */
    val esVersion: String?,
    /** GL_VERSION string from the driver, for example "OpenGL ES 3.2 v1..." */
    val versionString: String?,
    /** True when a real EGL context was created and queried */
    val contextReady: Boolean
)

/** Vulkan state read from the Android system features. */
data class SeccoVulkanInfo(
    val supported: Boolean,
    /** Vulkan API version from the system, for example "1.3.0" */
    val apiVersion: String?,
    val level: Int?
)

enum class SeccoRamPressure { NORMAL, HIGH, CRITICAL }

/** One RAM reading of the whole device. All values are in MB. */
data class SeccoRamSnapshot(
    val totalMb: Int,
    val availableMb: Int,
    val usedMb: Int,
    val usedPercent: Int,
    /** Heap memory used by the launcher app itself */
    val appUsedMb: Int,
    val lowMemoryFlag: Boolean,
    /** Free memory below this value makes Android kill apps, in MB */
    val thresholdMb: Int = 0,
    /** True when Android marks this as a low RAM device */
    val isLowRamDevice: Boolean = false,
    /** Java heap limit of the launcher app, in MB */
    val appHeapLimitMb: Int = 0,
    /** Large heap limit of the launcher app, in MB */
    val appLargeHeapLimitMb: Int = 0
) {
    val pressure: SeccoRamPressure
        get() = when {
            lowMemoryFlag || usedPercent >= 92 || (thresholdMb > 0 && availableMb < thresholdMb) ->
                SeccoRamPressure.CRITICAL
            usedPercent >= 80 || (thresholdMb > 0 && availableMb < thresholdMb * 2) ->
                SeccoRamPressure.HIGH
            else -> SeccoRamPressure.NORMAL
        }
}

/** Which setting provides the Minecraft Java heap value. */
enum class SeccoHeapSource { VERSION, GLOBAL, DEFAULT }

/**
 * Minecraft Java heap (-Xmx). It is separate from the system RAM and from the
 * launcher app Java heap.
 */
data class SeccoMinecraftHeap(
    val currentMb: Int,
    val source: SeccoHeapSource,
    val safeRecommendedMb: Int,
    /** Upper limit the launcher settings allow, in MB */
    val settingMaxMb: Int,
    /** Per-version override, when one is set */
    val versionOverrideMb: Int?
)

/** Which setting provides the active renderer. */
enum class SeccoRendererSource { VERSION, GLOBAL, NONE }

data class SeccoRendererInfo(
    val id: String?,
    val displayName: String?,
    val source: SeccoRendererSource,
    /** False when the stored id is not in the renderer list */
    val known: Boolean,
    val graphicsApi: GraphicsApi
)

data class SeccoHardwareReport(
    val profile: DeviceProfile,
    val gpu: SeccoGpuInfo,
    val ram: SeccoRamSnapshot,
    val vulkanSupported: Boolean,
    val openGl: SeccoOpenGlInfo,
    val vulkan: SeccoVulkanInfo,
    val minecraftHeap: SeccoMinecraftHeap,
    val activeRenderer: SeccoRendererInfo,
    /** True when Android battery saver is on and may limit CPU/GPU performance */
    val powerSaveMode: Boolean,
    /** True when Android restricts background activity for this app */
    val backgroundRestricted: Boolean,
    val scannedAtMs: Long
)

/**
 * Step 1 of the Secco road map: GPU detection, driver detection, a RAM snapshot,
 * active renderer and Minecraft heap read from the real launcher configuration.
 * Everything runs on the device. Call [read] off the main thread because it opens an EGL context.
 */
object SeccoHardware {
    private const val MB = 1024L * 1024L

    fun read(context: Context, version: Version? = null): SeccoHardwareReport {
        val profile = DeviceProfiler.read(context)
        val gpu = SeccoGpuInfo(
            vendor = profile.gpuVendor,
            renderer = profile.gpuRenderer,
            family = profile.gpuFamily,
            modelNumber = profile.gpuModelNumber,
            displayName = gpuDisplayName(profile),
            driverVersion = profile.glVersion,
            glVendor = profile.gpuVendor,
            glRenderer = profile.gpuRenderer,
            glVersion = profile.glVersion,
            shadingLanguage = profile.shadingLanguage,
            eglVendor = profile.eglVendor,
            eglVersion = profile.eglVersion
        )
        val openGl = SeccoOpenGlInfo(
            supported = profile.gpuRenderer != null || profile.glEsVersion != null,
            esVersion = profile.glEsVersion,
            versionString = profile.glVersion,
            contextReady = profile.gpuRenderer != null && profile.glVersion != null
        )
        val vulkan = SeccoVulkanInfo(
            supported = profile.vulkanSupported,
            apiVersion = profile.vulkanApiVersion,
            level = profile.vulkanLevel
        )
        val ram = readRam(context)

        return SeccoHardwareReport(
            profile = profile,
            gpu = gpu,
            ram = ram,
            vulkanSupported = profile.vulkanSupported,
            openGl = openGl,
            vulkan = vulkan,
            minecraftHeap = readMinecraftHeap(context, version, profile, ram),
            activeRenderer = readActiveRenderer(version),
            powerSaveMode = readPowerSaveMode(context),
            backgroundRestricted = readBackgroundRestricted(context),
            scannedAtMs = System.currentTimeMillis()
        )
    }

    private fun readPowerSaveMode(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isPowerSaveMode }.getOrDefault(false)
    }

    private fun readBackgroundRestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return runCatching { am.isBackgroundRestricted }.getOrDefault(false)
    }

    fun readRam(context: Context): SeccoRamSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)

        val totalMb = (info.totalMem / MB).toInt()
        val availableMb = (info.availMem / MB).toInt()
        val usedMb = (totalMb - availableMb).coerceAtLeast(0)
        val usedPercent = if (totalMb > 0) (usedMb * 100 / totalMb) else 0
        val thresholdMb = (info.threshold / MB).toInt()

        val runtime = Runtime.getRuntime()
        val appUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / MB).toInt()
        val appHeapLimitMb = (runtime.maxMemory() / MB).toInt()

        return SeccoRamSnapshot(
            totalMb = totalMb,
            availableMb = availableMb,
            usedMb = usedMb,
            usedPercent = usedPercent,
            appUsedMb = appUsedMb,
            lowMemoryFlag = info.lowMemory,
            thresholdMb = thresholdMb,
            isLowRamDevice = am.isLowRamDevice,
            appHeapLimitMb = appHeapLimitMb,
            appLargeHeapLimitMb = am.largeMemoryClass
        )
    }

    /**
     * Reads the Minecraft Java heap from the real launcher settings.
     * A per-version value wins over the global value, the same way the game launcher reads it.
     */
    private fun readMinecraftHeap(
        context: Context,
        version: Version?,
        profile: DeviceProfile,
        ram: SeccoRamSnapshot
    ): SeccoMinecraftHeap {
        val settingMax = runCatching { getMaxMemoryForSettings(context) }.getOrDefault(profile.maxHeapSettingMb)
        val override = version?.getVersionConfig()?.ramAllocation?.takeIf { it >= 256 }
        val global = AllSettings.ramAllocation.getValue()
        val current = version?.getRamAllocation(context)
            ?: global
            ?: AllSettings.ramAllocation.getOrMin()
        val source = when {
            override != null -> SeccoHeapSource.VERSION
            global != null -> SeccoHeapSource.GLOBAL
            else -> SeccoHeapSource.DEFAULT
        }
        val safe = PerformanceTuner.safeRamMb(profile, ram.pressure == SeccoRamPressure.CRITICAL)
        return SeccoMinecraftHeap(
            currentMb = current,
            source = source,
            safeRecommendedMb = safe,
            settingMaxMb = settingMax,
            versionOverrideMb = override
        )
    }

    /**
     * Reads the active renderer from the real launcher configuration.
     * The renderer id comes from the version config, then the global setting.
     */
    private fun readActiveRenderer(version: Version?): SeccoRendererInfo {
        val versionId = version?.getVersionConfig()?.renderer?.takeIf { it.isNotBlank() }
        val globalId = AllSettings.renderer.getValue().takeIf { it.isNotBlank() }
        val id = versionId ?: globalId
        val source = when {
            versionId != null -> SeccoRendererSource.VERSION
            globalId != null -> SeccoRendererSource.GLOBAL
            else -> SeccoRendererSource.NONE
        }
        val renderers = runCatching {
            Renderers.init()
            Renderers.getRenderers()
        }.getOrDefault(emptyList())
        val renderer = id?.let { rendererId ->
            renderers.firstOrNull { it.getUniqueIdentifier() == rendererId }
        }
        val api = runCatching { version?.getGraphicsApi() }.getOrNull() ?: AllSettings.graphicsApi.getValue()
        return SeccoRendererInfo(
            id = id,
            displayName = renderer?.getRendererName(),
            source = source,
            known = renderer != null,
            graphicsApi = api
        )
    }

    private fun gpuDisplayName(profile: DeviceProfile): String {
        val n = profile.gpuModelNumber
        return when (profile.gpuFamily) {
            GpuFamily.ADRENO -> if (n != null) "Adreno $n" else "Adreno"
            GpuFamily.MALI -> if (n != null) "Mali-G$n" else "Mali"
            GpuFamily.XCLIPSE -> if (n != null) "Xclipse $n" else "Xclipse"
            GpuFamily.POWERVR -> "PowerVR"
            GpuFamily.OTHER -> profile.gpuRenderer?.takeIf { it.isNotBlank() } ?: "?"
        }
    }
}
