package com.secco.launcher.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.secco.launcher.ui.components.GlassPanel
import com.secco.launcher.ui.theme.SeccoAccent
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoSuccess
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class QuickAction(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

private data class StatusItem(
    val label: String,
    val value: String,
    val icon: ImageVector
)

private val quickActions = listOf(
    QuickAction("Oyun Başlat", "Henüz sürüm yok", Icons.Rounded.PlayArrow),
    QuickAction("Sürüm Ekle", "Faz 4'te gelecek", Icons.Rounded.Layers),
    QuickAction("Hesap Ekle", "Faz 3'te gelecek", Icons.Rounded.Person),
    QuickAction("Ayarlar", "Faz 2'de gelecek", Icons.Rounded.Tune)
)

private val statusItems = listOf(
    StatusItem("Java", "Algılanmadı", Icons.Rounded.Memory),
    StatusItem("RAM", "Ayarlanmadı", Icons.Rounded.Memory),
    StatusItem("Render", "Seçilmedi", Icons.Rounded.Layers),
    StatusItem("Hesap", "Yok", Icons.Rounded.Person)
)

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val clock = rememberClock()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 158.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            HomeHeader(time = clock.first, date = clock.second)
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionTitle("Hızlı İşlemler")
        }

        items(quickActions) { action ->
            QuickActionCard(action = action)
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionTitle("Sistem Durumu")
        }

        items(statusItems) { item ->
            StatusCard(item = item)
        }
    }
}

@Composable
private fun HomeHeader(time: String, date: String) {
    val context = LocalContext.current

    GlassPanel(modifier = Modifier.fillMaxWidth(), strong = true) {
        Text(
            text = "Hoş geldin",
            style = MaterialTheme.typography.labelLarge,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = time,
            style = MaterialTheme.typography.displaySmall
        )
        Text(
            text = date,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                Toast.makeText(
                    context,
                    "Oyun başlatma çekirdeği Faz 6'da eklenecek.",
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = "Oyun Başlat", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun QuickActionCard(action: QuickAction) {
    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = SeccoAccent,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(text = action.title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = action.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
    }
}

@Composable
private fun StatusCard(item: StatusItem) {
    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.value,
            style = MaterialTheme.typography.titleMedium,
            color = SeccoSuccess
        )
    }
}

@Composable
private fun rememberClock(): Pair<String, String> {
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("d MMMM EEEE", Locale.getDefault())
    }
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000L)
        }
    }

    return timeFormatter.format(now) to now.format(dateFormatter)
}
