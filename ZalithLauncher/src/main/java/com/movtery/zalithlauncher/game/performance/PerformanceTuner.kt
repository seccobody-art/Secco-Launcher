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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.performance

import com.movtery.zalithlauncher.game.renderer.RendererInterface
import com.movtery.zalithlauncher.game.renderer.renderers.GL4ESRenderer
import com.movtery.zalithlauncher.game.renderer.renderers.MobileGluesRenderer
import com.movtery.zalithlauncher.game.renderer.renderers.SeccoRenderer
import com.movtery.zalithlauncher.game.renderer.renderers.NGGL4ESRenderer
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.utils.isBiggerVer
import com.movtery.zalithlauncher.game.version.installed.utils.isLowerVer
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "PerformanceTuner"

enum class PerformanceTier { LOW, MID, HIGH, FLAGSHIP }

enum class PerformanceGoal { BALANCED, MAX_FPS }

/**
 * The settings the tuner wants to apply. A null [rendererId] keeps the current renderer.
 */
data class PerformancePlan(
    val tier: PerformanceTier,
    val goal: PerformanceGoal,
    val rendererId: String?,
    val ramMb: Int,
    val resolutionPercent: Int,
    val sustainedPerformance: Boolean,
    val requestMaxRefreshRate: Boolean
)

/**
 * Rule based tuner: it classifies the device from its RAM, CPU and GPU, then derives
 * renderer, memory and resolution settings. It runs fully on-device.
 */
object PerformanceTuner {
    fun classify(profile: DeviceProfile): PerformanceTier {
        //reported total memory is a bit below the marketed size (an 8 GB phone shows ~7.5 GB)
        var score = when {
            profile.totalRamMb < 3300 -> 0
            profile.totalRamMb < 6500 -> 1
            profile.totalRamMb < 10500 -> 2
            else -> 3
        }

        val n = profile.gpuModelNumber
        score += when (profile.gpuFamily) {
            GpuFamily.ADRENO -> when {
                n == null -> 0
                n >= 730 -> 1
                n >= 640 -> 0
                else -> -1
            }
            GpuFamily.MALI -> when {
                n == null -> 0
                n >= 715 -> 1
                n >= 610 || n in 76..78 -> 0
                else -> -1
            }
            GpuFamily.POWERVR -> -1
            GpuFamily.XCLIPSE, GpuFamily.OTHER -> 0
        }
        if (profile.cpuCores <= 4) score -= 1

        return PerformanceTier.entries[score.coerceIn(0, PerformanceTier.entries.lastIndex)]
    }

    /**
     * Safe Minecraft Java heap in MB. It is separate from system RAM.
     * It uses total RAM, free RAM and the launcher limit, and keeps room for Android.
     */
    fun safeRamMb(profile: DeviceProfile, critical: Boolean = profile.lowMemoryFlag): Int {
        val maxLimit = if (profile.maxHeapSettingMb > 0) {
            profile.maxHeapSettingMb
        } else {
            (profile.totalRamMb - if (profile.totalRamMb < 3064) 800 else 1024).coerceAtLeast(512)
        }
        val fromTotal = (profile.totalRamMb * 0.40).toInt()
        //When the user starts the game, the JVM must still fit next to Android and off-heap memory
        val fromAvail = if (profile.availableRamMb > 0) profile.availableRamMb - 384 else fromTotal
        var target = minOf(fromTotal, maxLimit, if (fromAvail > 0) fromAvail else fromTotal)
        if (critical) target = minOf(target, profile.totalRamMb / 4)
        return (target.coerceIn(512, 5120) / 128) * 128
    }

    /**
     * Rough GPU capacity score from 1 to 6. It uses the GPU model, the OpenGL ES
     * version and Vulkan support read from the device.
     */
    fun gpuCapacity(profile: DeviceProfile): Int {
        val n = profile.gpuModelNumber
        var score = when (profile.gpuFamily) {
            GpuFamily.ADRENO -> when {
                n == null -> 2
                n >= 730 -> 5
                n >= 640 -> 4
                n >= 610 -> 3
                n >= 505 -> 2
                else -> 1
            }
            GpuFamily.MALI -> when {
                n == null -> 2
                n >= 715 -> 5
                n >= 610 || n in 76..78 -> 3
                n >= 52 -> 2
                else -> 1
            }
            GpuFamily.XCLIPSE -> 4
            GpuFamily.POWERVR -> 1
            GpuFamily.OTHER -> 2
        }
        if (profile.vulkanSupported) score += 1
        val esMajor = profile.glEsVersion?.substringBefore('.')?.toIntOrNull()
        if (esMajor != null && esMajor < 3) score -= 1
        return score.coerceIn(1, 6)
    }

    /** Resolution percent from the GPU capacity and the real screen size. */
    fun resolutionFor(profile: DeviceProfile, goal: PerformanceGoal): Int {
        val capacity = gpuCapacity(profile)
        var resolution = when (capacity) {
            6 -> 100
            5 -> 95
            4 -> 90
            3 -> 80
            2 -> 70
            else -> 60
        }
        //Each GPU class has a pixel count it renders at full speed; a larger screen costs fill rate
        val comfortablePixels = when (capacity) {
            6 -> 6_000_000L
            5 -> 4_500_000L
            4 -> 3_200_000L
            3 -> 2_400_000L
            2 -> 1_800_000L
            else -> 1_400_000L
        }
        val pixels = profile.screenWidthPx.toLong() * profile.screenHeightPx
        if (pixels > comfortablePixels) resolution -= 10
        if (goal == PerformanceGoal.MAX_FPS) resolution -= 15
        return (resolution.coerceIn(50, 100) / 5.0).let { Math.round(it).toInt() * 5 }
    }

    fun recommend(
        profile: DeviceProfile,
        goal: PerformanceGoal,
        minecraftVersion: String?,
        renderers: List<RendererInterface>
    ): PerformancePlan {
        val tier = classify(profile)
        val ramMb = safeRamMb(profile)
        val resolution = resolutionFor(profile, goal)

        val preferred = when {
            goal == PerformanceGoal.MAX_FPS -> listOf(
                GL4ESRenderer.getUniqueIdentifier(),
                NGGL4ESRenderer.getUniqueIdentifier(),
                SeccoRenderer.getUniqueIdentifier(),
                MobileGluesRenderer.getUniqueIdentifier()
            )
            tier >= PerformanceTier.HIGH -> listOf(
                SeccoRenderer.getUniqueIdentifier(),
                MobileGluesRenderer.getUniqueIdentifier(),
                NGGL4ESRenderer.getUniqueIdentifier(),
                GL4ESRenderer.getUniqueIdentifier()
            )
            else -> listOf(
                NGGL4ESRenderer.getUniqueIdentifier(),
                GL4ESRenderer.getUniqueIdentifier(),
                SeccoRenderer.getUniqueIdentifier(),
                MobileGluesRenderer.getUniqueIdentifier()
            )
        }
        val rendererId = preferred.firstOrNull { id ->
            renderers.firstOrNull { it.getUniqueIdentifier() == id }
                ?.let { supportsVersion(it, minecraftVersion) } == true
        }

        return PerformancePlan(
            tier = tier,
            goal = goal,
            rendererId = rendererId,
            ramMb = ramMb,
            resolutionPercent = resolution,
            sustainedPerformance = !(tier == PerformanceTier.FLAGSHIP && goal == PerformanceGoal.MAX_FPS),
            requestMaxRefreshRate = true
        )
    }

    private fun supportsVersion(renderer: RendererInterface, minecraftVersion: String?): Boolean {
        if (minecraftVersion == null) return true
        val minOk = renderer.getMinMCVersion()?.let { !minecraftVersion.isLowerVer(it) } ?: true
        val maxOk = renderer.getMaxMCVersion()?.let { !minecraftVersion.isBiggerVer(it) } ?: true
        return minOk && maxOk
    }

    /**
     * Saves the plan into the global settings. Per-version overrides of the renderer and memory
     * on [version] are cleared, otherwise they would win over the tuned global values.
     */
    fun apply(plan: PerformancePlan, version: Version?) {
        plan.rendererId?.let { AllSettings.renderer.save(it) }
        AllSettings.ramAllocation.save(plan.ramMb)
        AllSettings.resolutionRule.save(ResolutionRule.PERCENTAGE)
        AllSettings.resolutionRatio.save(plan.resolutionPercent)
        AllSettings.sustainedPerformance.save(plan.sustainedPerformance)
        AllSettings.requestMaxRefreshRate.save(plan.requestMaxRefreshRate)

        version?.getVersionConfig()?.let { config ->
            var changed = false
            if (config.renderer.isNotEmpty()) {
                config.renderer = ""
                changed = true
            }
            if (config.ramAllocation >= 0) {
                config.ramAllocation = -1
                changed = true
            }
            if (changed) {
                runCatching { config.saveWithThrowable() }
                    .onFailure { Logger.error(TAG, "Failed to clear version overrides", it) }
            }
        }
    }
}
