package com.secco.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.secco.launcher.ui.theme.SeccoGradientEnd
import com.secco.launcher.ui.theme.SeccoGradientStart
import com.secco.launcher.ui.theme.SeccoOnSurface
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoPanel
import com.secco.launcher.ui.theme.SeccoPanelBorder
import dev.chrisbanes.haze.hazeChild

/**
 * v3 cam yüzeyi: koyu yarı saydam dolgu, turuncu ince kenarlık, isteğe bağlı glow.
 * Arka plan bulanıklığı (haze) açıksa yüzeyin arkası da bulanır.
 */
@Composable
fun SeccoPanel(
    modifier: Modifier = Modifier,
    corner: Dp = 26.dp,
    fill: Color = SeccoPanel,
    borderColor: Color = SeccoPanelBorder,
    borderWidth: Dp = 1.dp,
    glow: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(corner)
    val hazeState = LocalSeccoHazeState.current
    val intensity = LocalSeccoGlassIntensity.current
    val hazeStyle = remember(intensity, fill) { hazeStyleFor(intensity, fill) }

    Column(
        modifier = modifier
            .then(
                if (glow) {
                    Modifier.shadow(
                        elevation = 18.dp,
                        shape = shape,
                        ambientColor = borderColor,
                        spotColor = borderColor
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .then(
                if (hazeState != null && hazeStyle != null) {
                    Modifier.hazeChild(state = hazeState, shape = shape, style = hazeStyle)
                } else {
                    Modifier
                }
            )
            .background(color = fill, shape = shape)
            .border(width = borderWidth, color = borderColor, shape = shape)
            .padding(contentPadding),
        content = content
    )
}

/** Turuncu-sarı gradyan dolgulu pill buton. */
@Composable
fun GradientPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val start = SeccoGradientStart
    val end = SeccoGradientEnd
    val shape = CircleShape

    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        if (enabled) start else start.copy(alpha = 0.35f),
                        if (enabled) end else end.copy(alpha = 0.35f)
                    )
                )
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF1A0B04),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1A0B04)
        )
    }
}

/** Seçili / seçili olmayan küçük pill (chip, filtre, sekme). */
@Composable
fun SeccoPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val shape = CircleShape
    val start = SeccoGradientStart
    val end = SeccoGradientEnd

    Row(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(Brush.horizontalGradient(listOf(start, end)))
                } else {
                    Modifier
                        .background(Color(0x33000000))
                        .border(1.dp, SeccoPanelBorder.copy(alpha = 0.35f), shape)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF1A0B04) else SeccoOnSurfaceMuted,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color(0xFF1A0B04) else SeccoOnSurfaceMuted
        )
    }
}

/** Turuncu noktalı ince ayırıcı. */
@Composable
fun DottedDivider(modifier: Modifier = Modifier, color: Color = SeccoGradientStart) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(26) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(color.copy(alpha = 0.45f))
            )
        }
    }
}

/** Büyük harf, harf aralıklı monospace etiket. */
@Composable
fun MonoLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = SeccoOnSurfaceMuted
) {
    Text(
        text = text.uppercase(),
        style = com.secco.launcher.ui.theme.SeccoMonoLabel,
        color = color,
        modifier = modifier
    )
}

/** Gradyan kare ikon kutusu (kart başlıklarında kullanılır). */
@Composable
fun GradientIconBox(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3))
            .background(
                Brush.linearGradient(listOf(SeccoGradientStart, SeccoGradientEnd))
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFF1A0B04),
            modifier = Modifier.size(size / 2)
        )
    }
}

/** Metin rengi yardımcısı: koyu zeminde okunur ana yazı rengi. */
@Composable
fun seccoTextColor(): Color = SeccoOnSurface
