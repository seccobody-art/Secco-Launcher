package com.secco.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.secco.launcher.core.settings.AppLanguage
import com.secco.launcher.core.settings.GlassIntensity
import com.secco.launcher.core.settings.SeccoSettings
import com.secco.launcher.core.settings.ThemePreset
import com.secco.launcher.ui.components.GlassPanel
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoAccent
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.paletteFor
import java.util.Locale

/** Hazır vurgu renkleri (özel renk seçeneğine ek olarak). */
private val accentChoices = listOf(
    0xFF4DA3FF.toInt(),
    0xFF9A6BFF.toInt(),
    0xFF22D3EE.toInt(),
    0xFF34D399.toInt(),
    0xFFFBBF24.toInt(),
    0xFFFB7185.toInt(),
    0xFFF9A8D4.toInt(),
    0xFFFF7A45.toInt()
)

/**
 * Gerçek Ayarlar ekranı (Faz 2).
 * Bölümler: temalar, vurgu rengi + özel renk, cam bulanıklığı, dil.
 * Bütün değişiklikler anında uygulanır ve DataStore'da saklanır.
 */
@Composable
fun SettingsScreen(
    settings: SeccoSettings,
    onThemeChange: (ThemePreset) -> Unit,
    onAccentChange: (Int?) -> Unit,
    onGlassChange: (GlassIntensity) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        ThemeSection(settings = settings, onThemeChange = onThemeChange)
        Spacer(Modifier.height(12.dp))
        AccentSection(settings = settings, onAccentChange = onAccentChange)
        Spacer(Modifier.height(12.dp))
        GlassSection(settings = settings, onGlassChange = onGlassChange)
        Spacer(Modifier.height(12.dp))
        LanguageSection(settings = settings, onLanguageChange = onLanguageChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSection(
    settings: SeccoSettings,
    onThemeChange: (ThemePreset) -> Unit
) {
    val strings = LocalSeccoStrings.current

    GlassPanel(modifier = Modifier.fillMaxWidth(), strong = true) {
        Text(text = strings.appearance, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            text = strings.appearanceSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemePreset.entries.forEach { preset ->
                ThemeCard(
                    preset = preset,
                    label = preset.displayName(settings.language),
                    selected = preset == settings.theme,
                    onClick = { onThemeChange(preset) }
                )
            }
        }
    }
}

@Composable
private fun ThemeCard(
    preset: ThemePreset,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = remember(preset) { paletteFor(preset, null) }
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(shape)
            .background(
                if (selected) palette.accent.copy(alpha = 0.18f)
                else Color.White.copy(alpha = 0.05f)
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) palette.accent else Color.White.copy(alpha = 0.12f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(palette.backgroundTop, palette.backgroundBottom)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(palette.accent, palette.accentSecondary)
                        )
                    )
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentSection(
    settings: SeccoSettings,
    onAccentChange: (Int?) -> Unit
) {
    val strings = LocalSeccoStrings.current
    val themePalette = remember(settings.theme) { paletteFor(settings.theme, null) }

    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Text(text = strings.accentColor, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            text = strings.accentSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccentDot(
                color = themePalette.accent,
                selected = settings.customAccentArgb == null,
                onClick = { onAccentChange(null) }
            )
            accentChoices.forEach { argb ->
                AccentDot(
                    color = Color(argb),
                    selected = settings.customAccentArgb == argb,
                    onClick = { onAccentChange(argb) }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        CustomAccentEditor(
            currentArgb = settings.customAccentArgb,
            themeAccent = themePalette.accent,
            onApply = onAccentChange
        )
    }
}

@Composable
private fun AccentDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun CustomAccentEditor(
    currentArgb: Int?,
    themeAccent: Color,
    onApply: (Int?) -> Unit
) {
    val strings = LocalSeccoStrings.current
    val seed = remember(currentArgb, themeAccent) {
        currentArgb?.let { Color(it) } ?: themeAccent
    }
    val seedHsv = remember(seed) { toHsv(seed) }

    var hue by remember(seed) { mutableFloatStateOf(seedHsv.first) }
    var saturation by remember(seed) { mutableFloatStateOf(seedHsv.second) }
    var brightness by remember(seed) { mutableFloatStateOf(seedHsv.third) }

    val preview = Color.hsv(hue, saturation, brightness)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(preview)
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(text = strings.customColor, style = MaterialTheme.typography.titleMedium)
            Text(
                text = hexOf(preview) + "  •  " + strings.livePreview,
                style = MaterialTheme.typography.labelSmall,
                color = SeccoOnSurfaceMuted
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    ColorSlider(label = strings.hue, value = hue, range = 0f..360f) { hue = it }
    ColorSlider(label = strings.saturation, value = saturation, range = 0f..1f) {
        saturation = it
    }
    ColorSlider(label = strings.brightness, value = brightness, range = 0.1f..1f) {
        brightness = it
    }

    Spacer(Modifier.height(8.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(onClick = { onApply(preview.toArgb()) }) {
            Text(text = strings.useThisColor)
        }
        TextButton(onClick = { onApply(null) }) {
            Text(text = strings.backToTheme, color = SeccoAccent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlassSection(
    settings: SeccoSettings,
    onGlassChange: (GlassIntensity) -> Unit
) {
    val strings = LocalSeccoStrings.current

    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Text(text = strings.glassBlur, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            text = strings.glassSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassIntensity.entries.forEach { intensity ->
                FilterChip(
                    selected = settings.glassIntensity == intensity,
                    onClick = { onGlassChange(intensity) },
                    label = { Text(text = strings.glassLabel(intensity)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageSection(
    settings: SeccoSettings,
    onLanguageChange: (AppLanguage) -> Unit
) {
    val strings = LocalSeccoStrings.current

    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Text(text = strings.language, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            text = strings.languageSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = settings.language == AppLanguage.Turkish,
                onClick = { onLanguageChange(AppLanguage.Turkish) },
                label = { Text(text = strings.turkish) }
            )
            FilterChip(
                selected = settings.language == AppLanguage.English,
                onClick = { onLanguageChange(AppLanguage.English) },
                label = { Text(text = strings.english) }
            )
        }
    }
}

@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SeccoOnSurfaceMuted
        )
        Slider(
            value = value.coerceIn(range),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** "#RRGGBB" biçiminde metin. */
private fun hexOf(color: Color): String =
    String.format(Locale.US, "#%06X", 0xFFFFFF and color.toArgb())

/** Rengi HSV'ye çevirir: (ton 0..360, doygunluk 0..1, parlaklık 0..1). */
private fun toHsv(color: Color): Triple<Float, Float, Float> {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min

    val rawHue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }

    return Triple(
        (rawHue + 360f) % 360f,
        if (max == 0f) 0f else delta / max,
        max
    )
}
