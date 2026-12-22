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

package com.movtery.zalithlauncher.ui.screens.content.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.performance.PerformanceGoal
import com.movtery.zalithlauncher.game.performance.PerformanceTier
import com.movtery.zalithlauncher.game.performance.PerformanceTuner
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import com.movtery.zalithlauncher.game.renderer.config.GlobalRendererConfigStore
import com.movtery.zalithlauncher.game.renderer.config.RendererConfigSession
import com.movtery.zalithlauncher.game.renderer.renderers.SeccoRenderer
import com.movtery.zalithlauncher.game.secco.SeccoHardware
import com.movtery.zalithlauncher.game.secco.SeccoHardwareReport
import com.movtery.zalithlauncher.game.secco.SeccoHeapSource
import com.movtery.zalithlauncher.game.secco.RendererRecovery
import com.movtery.zalithlauncher.game.secco.SeccoRamPressure
import com.movtery.zalithlauncher.game.secco.SeccoRendererSource
import com.movtery.zalithlauncher.game.secco.SeccoSuiteConfig
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedColumn
import com.movtery.zalithlauncher.ui.components.DefaultSwitch
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Performance mode page inside the settings. It scans the device, shows the real
 * hardware data, a plan, and applies the plan to the global game settings.
 */
@Composable
fun SeccoPerformanceScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?
) {
    val context = LocalContext.current
    val version by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<SeccoHardwareReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var goal by remember { mutableStateOf(PerformanceGoal.BALANCED) }
    var seccoPreset by remember { mutableStateOf(0) }
    var particleEnabled by remember { mutableStateOf(true) }
    var particleLoaded by remember { mutableStateOf(false) }
    var particleHasVersion by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        seccoPreset = readSeccoPreset()
    }

    LaunchedEffect(version?.getVersionName(), version?.getGameDir()?.absolutePath) {
        val dir = version?.getGameDir()
        particleHasVersion = dir != null
        particleLoaded = false
        if (dir != null) {
            particleEnabled = withContext(Dispatchers.IO) {
                SeccoSuiteConfig.isParticleEnabled(dir)
            }
        }
        particleLoaded = true
    }

    fun scan(showToast: Boolean) {
        scope.launch {
            loading = true
            val result = withContext(Dispatchers.Default) {
                SeccoHardware.read(context, version)
            }
            report = result
            loading = false
            if (showToast) {
                Toast.makeText(
                    context,
                    context.getString(R.string.secco_hw_refreshed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    LaunchedEffect(version?.getVersionName()) {
        loading = true
        report = withContext(Dispatchers.Default) {
            SeccoHardware.read(context, version)
        }
        loading = false
    }

    val profile = report?.profile
    val minecraftVersion = version?.getVersionInfo()?.minecraftVersion
    val plan = remember(profile, goal, minecraftVersion, report) {
        profile?.let {
            PerformanceTuner.recommend(it, goal, minecraftVersion, Renderers.getRenderers())
        }
    }

    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.SeccoPerformance, settingsScreenKey, false)
    ) { isVisible ->
        AnimatedColumn(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollWithBar(state = rememberScrollState())
                .padding(all = 12.dp),
            isVisible = isVisible
        ) {
            AnimatedItem { ctx ->
                SettingsCardColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                ) {
                    val r = report
                    val p = plan

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.secco_performance_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        TextButton(
                            onClick = { if (!loading) scan(showToast = true) },
                            enabled = !loading
                        ) {
                            Text(stringResource(R.string.secco_hw_refresh))
                        }
                    }

                    if (r == null || p == null) {
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.secco_performance_scanning),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        val device = r.profile
                        val unknown = stringResource(R.string.secco_driver_unknown)

                        //Hardware card
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.secco_hw_hardware),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                InfoLine(stringResource(R.string.secco_hw_soc, device.socName.ifBlank { "?" }))
                                InfoLine(stringResource(R.string.secco_hw_cpu, device.cpuCores))
                                InfoLine(
                                    stringResource(
                                        R.string.secco_gpu_line,
                                        r.gpu.displayName + (r.gpu.renderer?.let { " ($it)" } ?: "")
                                    )
                                )
                                InfoLine(stringResource(R.string.secco_hw_gl_vendor, r.gpu.glVendor ?: unknown))
                                InfoLine(stringResource(R.string.secco_hw_gl_renderer, r.gpu.glRenderer ?: unknown))
                                InfoLine(stringResource(R.string.secco_driver_line, r.gpu.driverVersion ?: unknown))
                                val eglVendor = r.gpu.eglVendor
                                val eglVersion = r.gpu.eglVersion
                                if (!eglVendor.isNullOrBlank() || !eglVersion.isNullOrBlank()) {
                                    InfoLine(
                                        stringResource(
                                            R.string.secco_hw_egl,
                                            eglVendor ?: unknown,
                                            eglVersion ?: unknown
                                        )
                                    )
                                }
                                r.gpu.shadingLanguage?.takeIf { it.isNotBlank() }?.let {
                                    InfoLine(stringResource(R.string.secco_hw_glsl, it))
                                }
                                //OpenGL ES and Vulkan are checked and shown separately
                                InfoLine(
                                    if (r.openGl.supported) {
                                        stringResource(
                                            R.string.secco_hw_opengl_supported,
                                            r.openGl.esVersion
                                                ?: r.openGl.versionString
                                                ?: unknown
                                        )
                                    } else {
                                        stringResource(R.string.secco_hw_opengl_unsupported)
                                    }
                                )
                                InfoLine(
                                    if (r.vulkan.supported) {
                                        r.vulkan.apiVersion?.let {
                                            stringResource(R.string.secco_hw_vulkan_supported, it)
                                        } ?: stringResource(R.string.secco_hw_vulkan_version_only)
                                    } else {
                                        stringResource(R.string.secco_hw_vulkan_unsupported)
                                    }
                                )
                                r.vulkan.level?.let {
                                    InfoLine(stringResource(R.string.secco_hw_vulkan_level, it))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        //Memory card: system RAM, launcher app heap and Minecraft Java heap are separate
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.secco_mem_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                InfoLine(
                                    stringResource(
                                        R.string.secco_mem_system,
                                        r.ram.availableMb,
                                        r.ram.totalMb,
                                        r.ram.usedPercent
                                    )
                                )
                                if (r.ram.thresholdMb > 0) {
                                    InfoLine(stringResource(R.string.secco_mem_threshold, r.ram.thresholdMb))
                                }
                                InfoLine(
                                    stringResource(
                                        R.string.secco_mem_app,
                                        r.ram.appUsedMb,
                                        r.ram.appHeapLimitMb
                                    )
                                )
                                val heap = r.minecraftHeap
                                val sourceName = stringResource(
                                    when (heap.source) {
                                        SeccoHeapSource.VERSION -> R.string.secco_mem_mc_version
                                        SeccoHeapSource.GLOBAL -> R.string.secco_mem_mc_global
                                        SeccoHeapSource.DEFAULT -> R.string.secco_mem_mc_default
                                    }
                                )
                                InfoLine(stringResource(R.string.secco_mem_mc_current, heap.currentMb, sourceName))
                                InfoLine(stringResource(R.string.secco_mem_mc_safe, heap.safeRecommendedMb))
                                InfoLine(stringResource(R.string.secco_mem_limit, heap.settingMaxMb))
                                if (r.ram.pressure != SeccoRamPressure.NORMAL) {
                                    Text(
                                        text = stringResource(R.string.secco_ram_warning, pressureName(r.ram.pressure)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (r.backgroundRestricted) {
                                    Text(
                                        text = stringResource(R.string.secco_bg_restricted_warning),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (r.powerSaveMode) {
                                    Text(
                                        text = stringResource(R.string.secco_power_save_warning),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        //Active renderer card, read from the real launcher settings
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.secco_renderer_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                val renderer = r.activeRenderer
                                val rendererText = when {
                                    renderer.displayName != null -> renderer.displayName
                                    renderer.id != null -> stringResource(
                                        R.string.secco_renderer_unknown,
                                        renderer.id
                                    )
                                    else -> stringResource(R.string.secco_renderer_none)
                                }
                                InfoLine(stringResource(R.string.secco_renderer_active, rendererText))
                                when (renderer.source) {
                                    SeccoRendererSource.VERSION ->
                                        InfoLine(stringResource(R.string.secco_renderer_source_version))
                                    SeccoRendererSource.GLOBAL ->
                                        InfoLine(stringResource(R.string.secco_renderer_source_global))
                                    SeccoRendererSource.NONE -> Unit
                                }
                                InfoLine(
                                    stringResource(
                                        R.string.secco_renderer_api,
                                        renderer.graphicsApi.displayName.ifBlank { renderer.graphicsApi.name }
                                    )
                                )
                                version?.getDriver()?.takeIf { it.isNotBlank() }?.let { driver ->
                                    InfoLine(stringResource(R.string.secco_renderer_driver, driver))
                                }
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(
                                        R.string.performance_mode_device,
                                        device.socName.ifBlank { "?" },
                                        device.gpuRenderer ?: "?"
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        //Particle optimization switch for the Secco Optimization Suite mod
                        val noVersion = stringResource(R.string.secco_particle_no_version)
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.secco_particle_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        modifier = Modifier.alpha(0.7f),
                                        text = stringResource(R.string.secco_particle_summary),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (!particleHasVersion) {
                                        Text(
                                            text = noVersion,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                DefaultSwitch(
                                    checked = particleEnabled,
                                    enabled = particleHasVersion && particleLoaded,
                                    onCheckedChange = { checked ->
                                        version?.getGameDir()?.let { dir ->
                                            scope.launch {
                                                val ok = withContext(Dispatchers.IO) {
                                                    SeccoSuiteConfig.setParticleEnabled(dir, checked)
                                                }
                                                if (ok) {
                                                    particleEnabled = checked
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(
                                                            if (checked) R.string.secco_particle_on
                                                            else R.string.secco_particle_off
                                                        ),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.secco_particle_failed),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        //Plan card
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.performance_mode_tier, tierName(p.tier)),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = goal == PerformanceGoal.BALANCED,
                                        onClick = { goal = PerformanceGoal.BALANCED },
                                        label = { Text(stringResource(R.string.performance_goal_balanced)) }
                                    )
                                    FilterChip(
                                        selected = goal == PerformanceGoal.MAX_FPS,
                                        onClick = { goal = PerformanceGoal.MAX_FPS },
                                        label = { Text(stringResource(R.string.performance_goal_max_fps)) }
                                    )
                                }
                                val rendererName = p.rendererId?.let { id ->
                                    Renderers.getRenderers()
                                        .firstOrNull { it.getUniqueIdentifier() == id }
                                        ?.getRendererName()
                                } ?: stringResource(R.string.performance_plan_renderer_keep)
                                val onOff = stringResource(
                                    if (p.sustainedPerformance) R.string.performance_on else R.string.performance_off
                                )
                                Text(stringResource(R.string.performance_plan_renderer, rendererName))
                                Text(stringResource(R.string.performance_plan_ram, p.ramMb))
                                Text(stringResource(R.string.performance_plan_resolution, p.resolutionPercent))
                                Text(stringResource(R.string.performance_plan_sustained, onOff))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(R.string.performance_mode_note),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        //Quick shortcut for the existing Secco Renderer presets
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.secco_preset_shortcut_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(R.string.secco_preset_shortcut_summary),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    seccoPresetOptions.forEach { option ->
                                        FilterChip(
                                            selected = seccoPreset == option.first,
                                            onClick = {
                                                scope.launch {
                                                    val ok = applySeccoPreset(option.first)
                                                    if (ok) {
                                                        seccoPreset = option.first
                                                        Toast.makeText(
                                                            context,
                                                            context.getString(
                                                                R.string.secco_preset_applied,
                                                                context.getString(option.second)
                                                            ),
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    } else {
                                                        Toast.makeText(
                                                            context,
                                                            context.getString(R.string.secco_preset_failed),
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            },
                                            label = { Text(stringResource(option.second)) }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Renderer recovery card (features 267, 270)
                        if (RendererRecovery.failedRendererId() != null || RendererRecovery.pendingSafeMode()) {
                            SettingsCard(
                                modifier = Modifier.fillMaxWidth(),
                                position = CardPosition.Single
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Renderer recovery",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    RendererRecovery.failedRendererId()?.let {
                                        Text(
                                            text = "Failed renderer: $it (crashes: ${RendererRecovery.crashCount()})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    if (RendererRecovery.pendingSafeMode()) {
                                        Text(
                                            text = "Safe mode is pending. Apply the Potato preset to recover.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        text = "Safe mode applies the Potato preset. Normal mode restores Balanced.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.alpha(0.7f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            scope.launch(Dispatchers.IO) {
                                                val ok = RendererRecovery.applySafeMode()
                                                withContext(Dispatchers.Main) {
                                                    if (ok) RendererRecovery.markSafeModeApplied()
                                                    Toast.makeText(
                                                        context,
                                                        if (ok) "Safe mode applied" else "Safe mode failed",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }) {
                                            Text("Apply safe mode")
                                        }
                                        TextButton(onClick = {
                                            scope.launch(Dispatchers.IO) {
                                                val ok = RendererRecovery.restoreNormalMode()
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(
                                                        context,
                                                        if (ok) "Normal mode restored" else "Restore failed",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }) {
                                            Text("Restore normal")
                                        }
                                        TextButton(onClick = {
                                            RendererRecovery.clearFailure()
                                            Toast.makeText(context, "Recovery state cleared", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Text("Clear")
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                PerformanceTuner.apply(p, version)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.performance_mode_applied),
                                    Toast.LENGTH_SHORT
                                ).show()
                                //Read again so the active renderer and heap show the applied values
                                scan(showToast = false)
                            }
                        ) {
                            Text(stringResource(R.string.performance_mode_apply))
                        }
                    }
                }
            }
        }
    }
}

private val seccoPresetOptions: List<Pair<Int, Int>> = listOf(
    1 to R.string.renderer_config_secco_preset_potato,
    2 to R.string.renderer_config_secco_preset_low,
    3 to R.string.renderer_config_secco_preset_balanced,
    4 to R.string.renderer_config_secco_preset_high,
    5 to R.string.renderer_config_secco_preset_ultra
)

private suspend fun readSeccoPreset(): Int = withContext(Dispatchers.IO) {
    runCatching {
        val value = GlobalRendererConfigStore.getValue(SeccoRenderer.getUniqueIdentifier(), "seccoPreset")
        (value as? ConfigScalar.IntValue)?.value ?: 0
    }.getOrDefault(0)
}

private suspend fun applySeccoPreset(preset: Int): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val rendererId = SeccoRenderer.getUniqueIdentifier()
        GlobalRendererConfigStore.migrateLegacy(rendererId, SeccoRenderer.legacyConfigKeys)
        val session = RendererConfigSession(
            rendererId = rendererId,
            spec = SeccoRenderer.configSpec,
            localStore = GlobalRendererConfigStore,
            onValueChanged = SeccoRenderer::onConfigValueChanged
        )
        val state = session.states.firstOrNull { it.entry.id == "seccoPreset" } ?: return@runCatching false
        state.saveValue(ConfigScalar.IntValue(preset))
        true
    }.getOrDefault(false)
}

@Composable
private fun InfoLine(text: String) {
    Text(
        modifier = Modifier.alpha(0.8f),
        text = text,
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun pressureName(pressure: SeccoRamPressure): String = stringResource(
    when (pressure) {
        SeccoRamPressure.NORMAL -> R.string.secco_ram_normal
        SeccoRamPressure.HIGH -> R.string.secco_ram_high
        SeccoRamPressure.CRITICAL -> R.string.secco_ram_critical
    }
)

@Composable
private fun tierName(tier: PerformanceTier): String = stringResource(
    when (tier) {
        PerformanceTier.LOW -> R.string.performance_tier_low
        PerformanceTier.MID -> R.string.performance_tier_mid
        PerformanceTier.HIGH -> R.string.performance_tier_high
        PerformanceTier.FLAGSHIP -> R.string.performance_tier_flagship
    }
)
