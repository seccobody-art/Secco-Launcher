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
import com.movtery.zalithlauncher.game.performance.DeviceProfile
import com.movtery.zalithlauncher.game.performance.DeviceProfiler
import com.movtery.zalithlauncher.game.performance.GpuFamily
import com.movtery.zalithlauncher.utils.device.checkVulkanSupport

/** GPU and driver details found on this device. */
data class SeccoGpuInfo(
    val vendor: String?,
    val renderer: String?,
    val family: GpuFamily,
    val modelNumber: Int?,
    /** Short readable GPU name, for example "Adreno 610" */
    val displayName: String,
    /** OpenGL ES version string from the driver, if it could be read */
    val driverVersion: String?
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
    val lowMemoryFlag: Boolean
) {
    val pressure: SeccoRamPressure
        get() = when {
            lowMemoryFlag || usedPercent >= 92 -> SeccoRamPressure.CRITICAL
            usedPercent >= 80 -> SeccoRamPressure.HIGH
            else -> SeccoRamPressure.NORMAL
        }
}

data class SeccoHardwareReport(
    val profile: DeviceProfile,
    val gpu: SeccoGpuInfo,
    val ram: SeccoRamSnapshot,
    val vulkanSupported: Boolean
)

/**
 * Step 1 of the Secco road map: GPU detection, driver detection and a RAM snapshot.
 * Everything runs on the device. Call [read] off the main thread because it opens an EGL context.
 */
object SeccoHardware {
    private const val MB = 1024L * 1024L

    fun read(context: Context): SeccoHardwareReport {
        val profile = DeviceProfiler.read(context)
        val gpu = SeccoGpuInfo(
            vendor = profile.gpuVendor,
            renderer = profile.gpuRenderer,
            family = profile.gpuFamily,
            modelNumber = profile.gpuModelNumber,
            displayName = gpuDisplayName(profile),
            driverVersion = profile.glVersion
        )
        val vulkan = runCatching { checkVulkanSupport(context.packageManager) }.getOrDefault(false)
        return SeccoHardwareReport(
            profile = profile,
            gpu = gpu,
            ram = readRam(context),
            vulkanSupported = vulkan
        )
    }

    fun readRam(context: Context): SeccoRamSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)

        val totalMb = (info.totalMem / MB).toInt()
        val availableMb = (info.availMem / MB).toInt()
        val usedMb = (totalMb - availableMb).coerceAtLeast(0)
        val usedPercent = if (totalMb > 0) (usedMb * 100 / totalMb) else 0

        val runtime = Runtime.getRuntime()
        val appUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / MB).toInt()

        return SeccoRamSnapshot(
            totalMb = totalMb,
            availableMb = availableMb,
            usedMb = usedMb,
            usedPercent = usedPercent,
            appUsedMb = appUsedMb,
            lowMemoryFlag = info.lowMemory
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
