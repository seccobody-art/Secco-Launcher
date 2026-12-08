package com.secco.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.secco.launcher.ui.theme.GlassBorder
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoAccent
import com.secco.launcher.ui.theme.SeccoAccentSecondary
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted

/**
 * Hem geniş ekranda kalıcı sidebar, hem telefonda çekmece içeriği olarak kullanılır.
 */
@Composable
fun SeccoSidebar(
    currentRoute: String,
    onSelect: (SeccoDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalSeccoStrings.current

    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState())
    ) {
        BrandHeader()

        Spacer(Modifier.height(20.dp))

        SeccoDestination.entries.forEach { destination ->
            SidebarItem(
                destination = destination,
                label = strings.navLabel(destination),
                selected = destination.route == currentRoute,
                onClick = { onSelect(destination) }
            )
            Spacer(Modifier.height(6.dp))
        }

        Spacer(Modifier.height(20.dp))
        HorizontalDivider(color = GlassBorder.copy(alpha = 0.25f))
        Spacer(Modifier.height(12.dp))

        Text(
            text = "Secco Launcher 0.1.0",
            style = MaterialTheme.typography.labelSmall,
            color = SeccoOnSurfaceMuted
        )
    }
}

@Composable
private fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(listOf(SeccoAccent, SeccoAccentSecondary))
                ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "S",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = Color.White
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = "SECCO",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Launcher",
                style = MaterialTheme.typography.labelSmall,
                color = SeccoOnSurfaceMuted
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
    val shape = RoundedCornerShape(16.dp)
    val itemModifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .then(
            if (selected) {
                Modifier.background(
                    Brush.linearGradient(
                        listOf(
                            SeccoAccent.copy(alpha = 0.32f),
                            SeccoAccentSecondary.copy(alpha = 0.16f)
                        )
                    )
                )
            } else {
                Modifier
            }
        )
        .border(
            width = 1.dp,
            color = if (selected) GlassBorder.copy(alpha = 0.55f) else Color.Transparent,
            shape = shape
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)

    Row(modifier = itemModifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = destination.icon,
            contentDescription = null,
            tint = if (selected) SeccoAccent else SeccoOnSurfaceMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else SeccoOnSurfaceMuted
        )
    }
}
