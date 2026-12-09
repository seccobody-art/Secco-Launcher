package com.secco.launcher.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoAccent
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoSuccess
import com.secco.launcher.ui.theme.SeccoStrings
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class QuickAction(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: (() -> Unit)? = null
)

private data class StatusItem(
    val label: String,
    val value: String,
    val icon: ImageVector
)

@Composable
fun HomeScreen(
    activeAccountName: String?,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalSeccoStrings.current
    val clock = rememberClock(strings.localeTag, strings.datePattern)

    val quickActions = listOf(
        QuickAction(strings.launchGame, strings.noVersionYet, Icons.Rounded.PlayArrow),
        QuickAction(strings.addVersion, strings.addVersionHint, Icons.Rounded.Layers),
        QuickAction(
            title = strings.addAccount,
            subtitle = activeAccountName ?: strings.addAccountHint,
            icon = Icons.Rounded.Person,
            onClick = onOpenAccounts
        ),
        QuickAction(
            title = strings.openSettings,
            subtitle = strings.openSettingsHint,
            icon = Icons.Rounded.Tune,
            onClick = onOpenSettings
        )
    )

    val statusItems = listOf(
        StatusItem(strings.labelJava, strings.notDetected, Icons.Rounded.Memory),
        StatusItem(strings.labelRam, strings.notConfigured, Icons.Rounded.Memory),
        StatusItem(strings.labelRender, strings.notSelected, Icons.Rounded.Layers),
        StatusItem(
            strings.labelAccount,
            activeAccountName ?: strings.noneYet,
            Icons.Rounded.Person
        )
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 158.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            HomeHeader(
                welcome = strings.welcome,
                time = clock.first,
                date = clock.second,
                launchText = strings.launchGame,
                launchToast = strings.launchToast
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionTitle(strings.quickActions)
        }

        items(quickActions) { action ->
            QuickActionCard(action = action)
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionTitle(strings.systemStatus)
        }

        items(statusItems) { item ->
            StatusCard(item = item)
        }
    }
}

@Composable
private fun HomeHeader(
    welcome: String,
    time: String,
    date: String,
    launchText: String,
    launchToast: String
) {
    val context = LocalContext.current

    GlassPanel(modifier = Modifier.fillMaxWidth(), strong = true) {
        Text(
            text = welcome,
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
                Toast.makeText(context, launchToast, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = launchText, style = MaterialTheme.typography.labelLarge)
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
    val clickableModifier = if (action.onClick != null) {
        Modifier.clickable(onClick = action.onClick)
    } else {
        Modifier
    }

    GlassPanel(modifier = Modifier.fillMaxWidth().then(clickableModifier)) {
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

/**
 * Saat ve tarih. Tarih, seçili dilin yerel ayarıyla yazılır: dil değişince
 * ay adları da değişir.
 */
@Composable
private fun rememberClock(localeTag: String, datePattern: String): Pair<String, String> {
    val locale = remember(localeTag) { Locale.forLanguageTag(localeTag) }
    val timeFormatter = remember(locale) { DateTimeFormatter.ofPattern("HH:mm", locale) }
    val dateFormatter = remember(locale, datePattern) {
        DateTimeFormatter.ofPattern(datePattern, locale)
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
