package com.secco.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secco.launcher.ui.theme.SeccoGradientEnd
import com.secco.launcher.ui.theme.SeccoGradientStart
import com.secco.launcher.ui.theme.SeccoOnSurface
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoPanel
import com.secco.launcher.ui.theme.SeccoPanelBorder
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * v3 üst bar: geri oku + sayfa başlığı hapı + Liquid Glass (yıldız) + göz +
 * Dosyalar (klasör) + canlı saat (SS:DD:SN).
 */
@Composable
fun SeccoTopBar(
    title: String,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onMenu: (() -> Unit)?,
    onFiles: () -> Unit,
    onGlass: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = com.secco.launcher.ui.theme.LocalSeccoStrings.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onMenu != null) {
            IconButton(onClick = onMenu) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = strings.menu,
                    tint = SeccoOnSurface
                )
            }
        } else {
            IconButton(onClick = onBack, enabled = canGoBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = strings.topBarBack,
                    tint = if (canGoBack) SeccoOnSurface else SeccoOnSurfaceMuted.copy(alpha = 0.4f)
                )
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(SeccoPanel)
                .border(1.dp, SeccoPanelBorder.copy(alpha = 0.5f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = SeccoOnSurface,
                maxLines = 1
            )
        }

        Spacer(Modifier.width(6.dp))

        TopBarIcon(
            icon = Icons.Rounded.AutoAwesome,
            label = strings.topBarGlass,
            tint = SeccoGradientEnd,
            onClick = onGlass
        )
        TopBarIcon(
            icon = Icons.Rounded.Visibility,
            label = strings.topBarHide,
            onClick = onHide
        )
        TopBarIcon(
            icon = Icons.Rounded.Folder,
            label = strings.topBarFiles,
            onClick = onFiles
        )

        Spacer(Modifier.width(6.dp))
        ClockPill()
    }
}

@Composable
private fun TopBarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = SeccoOnSurfaceMuted,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick) {
        Icon(imageVector = icon, contentDescription = label, tint = tint)
    }
}

/** Canlı saat: SS:DD:SN. */
@Composable
private fun ClockPill() {
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm:ss") }
    var now by remember { mutableStateOf(LocalTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1_000L)
        }
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(SeccoPanel)
            .border(1.dp, SeccoPanelBorder.copy(alpha = 0.4f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = formatter.format(now),
            style = com.secco.launcher.ui.theme.SeccoMonoLabel,
            color = SeccoGradientEnd
        )
    }
}

/** Sekme çubuğu: numara + ikon + ad. Aktif sekme gradyan dolu. */
@Composable
fun SeccoTabBar(
    tabs: List<SeccoTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .then(
                        if (selected) {
                            Modifier.background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(SeccoGradientStart, SeccoGradientEnd)
                                )
                            )
                        } else {
                            Modifier
                                .background(SeccoPanel)
                                .border(
                                    1.dp,
                                    SeccoPanelBorder.copy(alpha = 0.35f),
                                    CircleShape
                                )
                        }
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) Color(0xFF1A0B04) else Color(0x33000000)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = (index + 1).toString(),
                        style = com.secco.launcher.ui.theme.SeccoMonoTiny,
                        color = if (selected) SeccoGradientEnd else SeccoOnSurfaceMuted
                    )
                }
                Spacer(Modifier.width(7.dp))
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = if (selected) Color(0xFF1A0B04) else SeccoOnSurfaceMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) Color(0xFF1A0B04) else SeccoOnSurfaceMuted
                )
            }
        }
    }
}

/** Sekme tanımı. */
data class SeccoTab(
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
