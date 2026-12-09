package com.secco.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secco.launcher.ui.theme.SeccoGradientEnd
import com.secco.launcher.ui.theme.SeccoGradientStart
import com.secco.launcher.ui.theme.SeccoMonoTiny
import com.secco.launcher.ui.theme.SeccoOnSurface
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoPanelBorder
import com.secco.launcher.ui.theme.SeccoWarningText
import kotlin.math.roundToInt

/** Ayar satırı: kalın başlık + soluk açıklama + sağda toggle. */
@Composable
fun SettingRow(
    title: String,
    description: String? = null,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = SeccoOnSurface
            )
            if (description != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        when {
            trailing != null -> trailing()
            checked != null && onCheckedChange != null -> Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF1A0B04),
                    checkedTrackColor = SeccoGradientEnd,
                    uncheckedThumbColor = SeccoOnSurfaceMuted,
                    uncheckedTrackColor = Color(0x33000000),
                    uncheckedBorderColor = SeccoPanelBorder.copy(alpha = 0.4f)
                )
            )
        }
    }
}

/**
 * Slider: turuncu-sarı dolgu, sağda büyük rakam + birim, ‹ › ince ayar butonları.
 */
@Composable
fun SeccoSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..100f,
    steps: Int = 0,
    unit: String = "%",
    minLabel: String? = null,
    midLabel: String? = null,
    maxLabel: String? = null,
    step: Float = 1f
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                steps = steps,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = SeccoGradientEnd,
                    activeTrackColor = SeccoGradientEnd,
                    inactiveTrackColor = Color(0x33FFFFFF),
                    activeTickColor = Color(0x661A0B04),
                    inactiveTickColor = Color(0x33FFFFFF)
                )
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "${value.roundToInt()} $unit",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SeccoGradientEnd
            )
            IconButton(
                onClick = {
                    val next = (value - step).coerceAtLeast(range.start)
                    onValueChange(next)
                },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = null,
                    tint = SeccoOnSurfaceMuted
                )
            }
            IconButton(
                onClick = {
                    val next = (value + step).coerceAtMost(range.endInclusive)
                    onValueChange(next)
                },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = SeccoOnSurfaceMuted
                )
            }
        }
        if (minLabel != null || midLabel != null || maxLabel != null) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = minLabel.orEmpty(),
                    style = SeccoMonoTiny,
                    color = SeccoOnSurfaceMuted,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = midLabel.orEmpty(),
                    style = SeccoMonoTiny,
                    color = SeccoOnSurfaceMuted,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = maxLabel.orEmpty(),
                    style = SeccoMonoTiny,
                    color = SeccoOnSurfaceMuted
                )
            }
        }
    }
}

/** Chip grubu: seçili olan gradyan dolu. */
@Composable
fun ChipGroup(
    options: List<String>,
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
        options.forEachIndexed { index, label ->
            SeccoPill(
                text = label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) }
            )
        }
    }
}

/** Büyük satır kartı: gradyan ikon + başlık + açıklama + › */
@Composable
fun BigRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    SeccoPanel(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        corner = 22.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientIconBox(icon = icon)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SeccoOnSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            }
            if (trailingText != null) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = SeccoGradientEnd
                )
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = SeccoOnSurfaceMuted
            )
        }
    }
}

/** Durum rozeti: İZİN VERİLDİ, KULLANIMDA, DAHİLİ, AARCH64. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = SeccoGradientEnd
) {
    Text(
        text = text.uppercase(),
        style = SeccoMonoTiny,
        color = color,
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** Uyarı bandı: "BU SEÇENEK TEST AŞAMASINDA". */
@Composable
fun WarningBanner(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SeccoWarningText.copy(alpha = 0.12f))
            .border(1.dp, SeccoWarningText.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text.uppercase(),
            style = SeccoMonoTiny,
            color = SeccoWarningText
        )
    }
}

/** Açılır liste (⌄). */
@Composable
fun SeccoDropdown(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(4.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x33000000))
                    .border(1.dp, SeccoPanelBorder.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = SeccoOnSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = SeccoOnSurfaceMuted
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(
                        text = { Text(text = option) },
                        onClick = {
                            expanded = false
                            onSelect(index)
                        }
                    )
                }
            }
        }
    }
}

/** Bölüm başlığı: monospace etiket + başlık. */
@Composable
fun SectionHeader(
    label: String,
    title: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        MonoLabel(text = label, color = SeccoGradientStart)
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = SeccoOnSurface
        )
    }
}
