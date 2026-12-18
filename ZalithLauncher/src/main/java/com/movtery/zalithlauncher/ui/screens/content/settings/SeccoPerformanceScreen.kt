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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.movtery.zalithlauncher.game.secco.SeccoHardware
import com.movtery.zalithlauncher.game.secco.SeccoHardwareReport
import com.movtery.zalithlauncher.game.secco.SeccoRamPressure
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedColumn
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Performance mode page inside the settings. It scans the device, shows a plan
 * and applies it to the global game settings.
 */
@Composable
fun SeccoPerformanceScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?
) {
    val context = LocalContext.current
    val version by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    var report by remember { mutableStateOf<SeccoHardwareReport?>(null) }
    var goal by remember { mutableStateOf(PerformanceGoal.BALANCED) }

    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.Default) { SeccoHardware.read(context) }
    }

    val profile = report?.profile
    val minecraftVersion = version?.getVersionInfo()?.minecraftVersion
    val plan = remember(profile, goal, minecraftVersion) {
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
                        SettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.performance_mode_device,
                                        device.socName.ifBlank { "?" },
                                        device.gpuRenderer ?: "?"
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(
                                        R.string.performance_mode_specs,
                                        device.totalRamMb / 1024.0,
                                        device.cpuCores
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(R.string.secco_gpu_line, r.gpu.displayName),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(
                                        R.string.secco_driver_line,
                                        r.gpu.driverVersion?.takeIf { it.isNotBlank() }
                                            ?: stringResource(R.string.secco_driver_unknown)
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    modifier = Modifier.alpha(0.7f),
                                    text = stringResource(R.string.secco_ram_free, r.ram.availableMb, r.ram.totalMb),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (r.ram.pressure != SeccoRamPressure.NORMAL) {
                                    Text(
                                        text = stringResource(R.string.secco_ram_warning, pressureName(r.ram.pressure)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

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
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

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
