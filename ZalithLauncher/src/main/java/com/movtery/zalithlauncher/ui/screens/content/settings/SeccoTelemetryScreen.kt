package com.movtery.zalithlauncher.ui.screens.content.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.utils.device.SeccoTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun SeccoTelemetryScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var statsJson by remember { mutableStateOf<String?>(null) }
    var capsJson by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val s = withContext(Dispatchers.IO) { SeccoTelemetry.getStatsJson() }
            val c = withContext(Dispatchers.IO) { SeccoTelemetry.getCapsJson() }
            if (s == null && c == null) {
                error = "Veri alınamadı."
            } else {
                statsJson = s
                capsJson = c
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    BaseScreen(
        Triple(key, settingsScreenKey, false),
        Triple(NormalNavKey.Settings.SeccoTelemetry, settingsScreenKey, false)
    ) { isVisible ->
        if (!isVisible) return@BaseScreen
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Secco GPU Telemetrisi", style = MaterialTheme.typography.titleMedium)
            Text(
                "Minecraft aynı Android sürecinde çalışır. Sayaçlar oyun çalışırken artar; oyun kapalıyken sıfır kalabilir.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { if (!loading) refresh() }, enabled = !loading) {
                    Text("Yenile")
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    SeccoTelemetry.resetStats()
                    refresh()
                }, enabled = !loading) {
                    Text("Sıfırla")
                }
                if (loading) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                }
            }
            if (error != null) {
                Text(error!!, color = MaterialTheme.colorScheme.error)
                return@BaseScreen
            }

            val stats = statsJson?.let { runCatching { JSONObject(it) }.getOrNull() }
            val caps = capsJson?.let { runCatching { JSONObject(it) }.getOrNull() }

            if (stats == null && caps == null) {
                Text("Veri alınamadı.")
                return@BaseScreen
            }

            if (caps != null) {
                Section("GPU Yetenekleri") {
                    Line("ES", "${caps.optInt("es_major")}.${caps.optInt("es_minor")}")
                    Line("MDI", boolText(caps.optInt("mdi") == 1))
                    Line("MDI arrays", boolText(caps.optInt("mdi_arrays") == 1))
                    Line("Compute", boolText(caps.optInt("compute") == 1))
                    Line("Buffer storage", boolText(caps.optInt("buffer_storage") == 1))
                    Line("Base vertex", boolText(caps.optInt("basevertex") == 1))
                    Line("Secco opts mask", caps.optInt("opts").toString())
                }
            }

            if (stats != null) {
                Section("MDI") {
                    Line("Toplam çağrı", stats.optLong("mdi_calls_total").toString())
                    Line("Başarılı", stats.optLong("mdi_calls_served").toString())
                    Line("Fallback toplam", stats.optLong("mdi_fallback_total").toString())
                    Line("No-IBO", stats.optLong("mdi_fallback_no_ibo").toString())
                    Line("Probe", stats.optLong("mdi_fallback_probe").toString())
                    Line("Alloc", stats.optLong("mdi_fallback_alloc").toString())
                    Line("Backend unroll", stats.optLong("mdi_backend_unroll").toString())
                    Line("Backend basevertex", stats.optLong("mdi_backend_basevertex").toString())
                    Line("Backend indirect", stats.optLong("mdi_backend_indirect").toString())
                    Line("Backend multiarrays", stats.optLong("mdi_backend_multiarrays").toString())
                    Line("Backend multibasevertex", stats.optLong("mdi_backend_multibasevertex").toString())
                    Line("Backend multiindirect", stats.optLong("mdi_backend_multiindirect").toString())
                    Line("Backend compute", stats.optLong("mdi_backend_compute").toString())
                }
                Section("Buffer") {
                    Line("Toplam", stats.optLong("buf_total").toString())
                    Line("Atlanan", stats.optLong("buf_skipped").toString())
                    Line("Orphan", stats.optLong("buf_orphan_count").toString())
                    Line("Reuse", stats.optLong("buf_reuse_count").toString())
                }
                Section("Texture") {
                    Line("Bind toplam", stats.optLong("tex_bind_total").toString())
                    Line("Bind atlanan", stats.optLong("tex_bind_skipped").toString())
                    Line("Upload toplam", stats.optLong("tex_upload_total").toString())
                    Line("Upload redundant", stats.optLong("tex_upload_skipped_redundant").toString())
                    Line("Upload zero", stats.optLong("tex_upload_skipped_zero").toString())
                }
                Section("State") {
                    Line("State çağrıları", stats.optLong("state_calls_total").toString())
                    Line("Context reset", stats.optLong("context_reset_count").toString())
                }
                Section("Bellek") {
                    Line("RSS KB", stats.optLong("rss_kb").toString())
                    Line("HWM KB", stats.optLong("hwm_kb").toString())
                    Line("VM KB", stats.optLong("vm_kb").toString())
                    Line("Threads", stats.optLong("threads").toString())
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}

private fun boolText(v: Boolean): String = if (v) "Açık" else "Kapalı"
