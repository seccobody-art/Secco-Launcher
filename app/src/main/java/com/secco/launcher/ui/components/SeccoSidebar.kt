package com.secco.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secco.launcher.ui.navigation.SeccoDestination
import com.secco.launcher.ui.navigation.navLabel
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoGradientEnd
import com.secco.launcher.ui.theme.SeccoGradientStart
import com.secco.launcher.ui.theme.SeccoOnSurface
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoPanel
import com.secco.launcher.ui.theme.SeccoPanelBorder

/**
 * v3 sidebar: logo + sürüm hapı, sayfalı dikey pill menü, ‹ 1 2 › geçişi,
 * turuncu noktalı ayırıcı.
 * Hem geniş ekranda kalıcı sidebar, hem telefonda çekmece içeriği olarak kullanılır.
 */
@Composable
fun SeccoSidebar(
    currentRoute: String,
    onSelect: (SeccoDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalSeccoStrings.current
    val currentPage = SeccoDestination.fromRoute(currentRoute).page
    var page by rememberSaveable { mutableIntStateOf(currentPage) }

    // Sayfa değişince sidebar o sayfayı gösterir.
    LaunchedEffect(currentPage) { page = currentPage }

    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState())
    ) {
        BrandHeader(versionPill = strings.versionPill)

        Spacer(Modifier.height(16.dp))

        SeccoDestination.forPage(page).forEach { destination ->
            SidebarItem(
                destination = destination,
                label = strings.navLabel(destination),
                selected = destination.route == currentRoute,
                onClick = { onSelect(destination) }
            )
            Spacer(Modifier.height(6.dp))
        }

        Spacer(Modifier.height(14.dp))

        PageSwitcher(
            page = page,
            pageCount = SeccoDestination.pageCount,
            onPage = { page = it }
        )

        Spacer(Modifier.height(14.dp))
        DottedDivider()

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Secco Launcher 0.1.0",
            style = MaterialTheme.typography.labelSmall,
            color = SeccoOnSurfaceMuted
        )
    }
}

@Composable
private fun BrandHeader(versionPill: String) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(listOf(SeccoGradientStart, SeccoGradientEnd))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = Color(0xFF1A0B04)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Secco",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = SeccoOnSurface
                )
                Text(
                    text = "LAUNCHER",
                    style = com.secco.launcher.ui.theme.SeccoMonoTiny,
                    color = SeccoOnSurfaceMuted
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(SeccoPanel)
                .border(1.dp, SeccoPanelBorder.copy(alpha = 0.5f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = versionPill,
                style = com.secco.launcher.ui.theme.SeccoMonoTiny,
                color = SeccoGradientEnd
            )
        }
    }
}

@Composable
private fun SidebarItem(
    destination: SeccoDestination,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = CircleShape
    val itemModifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .then(
            if (selected) {
                Modifier.background(
                    Brush.horizontalGradient(listOf(SeccoGradientStart, SeccoGradientEnd))
                )
            } else {
                Modifier
                    .background(SeccoPanel.copy(alpha = 0.45f))
                    .border(1.dp, SeccoPanelBorder.copy(alpha = 0.18f), shape)
            }
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 11.dp)

    Row(modifier = itemModifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = destination.icon,
            contentDescription = null,
            tint = if (selected) Color(0xFF1A0B04) else SeccoOnSurfaceMuted,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF1A0B04) else SeccoOnSurface
        )
    }
}

/** ‹ 1 2 › sayfa geçişi. */
@Composable
private fun PageSwitcher(page: Int, pageCount: Int, onPage: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        IconButton(
            onClick = { if (page > 0) onPage(page - 1) },
            enabled = page > 0,
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = null,
                tint = if (page > 0) SeccoOnSurface else SeccoOnSurfaceMuted.copy(alpha = 0.35f)
            )
        }
        repeat(pageCount) { index ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .then(
                        if (index == page) {
                            Modifier.background(
                                Brush.horizontalGradient(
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
                    .clickable { onPage(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (index + 1).toString(),
                    style = com.secco.launcher.ui.theme.SeccoMonoTiny,
                    color = if (index == page) Color(0xFF1A0B04) else SeccoOnSurfaceMuted
                )
            }
        }
        IconButton(
            onClick = { if (page < pageCount - 1) onPage(page + 1) },
            enabled = page < pageCount - 1,
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = if (page < pageCount - 1) {
                    SeccoOnSurface
                } else {
                    SeccoOnSurfaceMuted.copy(alpha = 0.35f)
                }
            )
        }
    }
}
