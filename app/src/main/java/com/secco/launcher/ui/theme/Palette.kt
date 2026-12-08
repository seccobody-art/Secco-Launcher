package com.secco.launcher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.secco.launcher.core.settings.ThemePreset

/**
 * Bir temanın bütün renkleri. Ekranlar renkleri MaterialTheme üzerinden ya da
 * Color.kt'deki kısayollar üzerinden okur; hiçbir ekran tema adını bilmez.
 */
data class SeccoPalette(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val accent: Color,
    val accentSecondary: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorder: Color,
    val glassShadow: Color,
    val success: Color,
    val warning: Color,
    val error: Color
)

/** Aynı cam efekti ve durum renkleri her temada geçerli. */
private fun palette(
    top: Color,
    bottom: Color,
    accent: Color,
    accentSecondary: Color,
    onSurface: Color = Color(0xFFEDF2FF),
    onSurfaceMuted: Color = Color(0xFFA9B4CC)
) = SeccoPalette(
    backgroundTop = top,
    backgroundBottom = bottom,
    accent = accent,
    accentSecondary = accentSecondary,
    onSurface = onSurface,
    onSurfaceMuted = onSurfaceMuted,
    glassFill = Color(0x26FFFFFF),
    glassFillStrong = Color(0x33FFFFFF),
    glassBorder = Color(0x40FFFFFF),
    glassShadow = Color(0x66000000),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    error = Color(0xFFF87171)
)

private val AuroraPalette = palette(
    top = Color(0xFF0B1220),
    bottom = Color(0xFF131C33),
    accent = Color(0xFF4DA3FF),
    accentSecondary = Color(0xFF9A6BFF)
)

private val GalaxyPalette = palette(
    top = Color(0xFF100A22),
    bottom = Color(0xFF221440),
    accent = Color(0xFF9F7BFF),
    accentSecondary = Color(0xFFFF6BD6)
)

private val MarinePalette = palette(
    top = Color(0xFF04121F),
    bottom = Color(0xFF0A2A3F),
    accent = Color(0xFF22D3EE),
    accentSecondary = Color(0xFF3B82F6)
)

private val EmeraldPalette = palette(
    top = Color(0xFF05150F),
    bottom = Color(0xFF0C2A1E),
    accent = Color(0xFF34D399),
    accentSecondary = Color(0xFFA3E635)
)

private val SunsetPalette = palette(
    top = Color(0xFF1A0B10),
    bottom = Color(0xFF331A24),
    accent = Color(0xFFFB7185),
    accentSecondary = Color(0xFFFBBF24)
)

private val SakuraPalette = palette(
    top = Color(0xFF170E14),
    bottom = Color(0xFF2A1822),
    accent = Color(0xFFF9A8D4),
    accentSecondary = Color(0xFFC084FC)
)

private val CyberpunkPalette = palette(
    top = Color(0xFF08060F),
    bottom = Color(0xFF15102A),
    accent = Color(0xFFFF2E88),
    accentSecondary = Color(0xFF00F0FF)
)

private val MonoPalette = palette(
    top = Color(0xFF0A0A0A),
    bottom = Color(0xFF18181B),
    accent = Color(0xFFE5E5E5),
    accentSecondary = Color(0xFF9CA3AF)
)

private val ObsidianPalette = palette(
    top = Color(0xFF070505),
    bottom = Color(0xFF161010),
    accent = Color(0xFFFF7A45),
    accentSecondary = Color(0xFFFFB020)
)

/** Tema + (varsa) özel vurgu renginden nihai paleti üretir. */
fun paletteFor(theme: ThemePreset, customAccentArgb: Int?): SeccoPalette {
    val base = when (theme) {
        ThemePreset.Aurora -> AuroraPalette
        ThemePreset.Galaxy -> GalaxyPalette
        ThemePreset.Marine -> MarinePalette
        ThemePreset.Emerald -> EmeraldPalette
        ThemePreset.Sunset -> SunsetPalette
        ThemePreset.Sakura -> SakuraPalette
        ThemePreset.Cyberpunk -> CyberpunkPalette
        ThemePreset.Mono -> MonoPalette
        ThemePreset.Obsidian -> ObsidianPalette
    }
    return if (customAccentArgb == null) base else base.copy(accent = Color(customAccentArgb))
}

/** Aktif palet. SeccoTheme tarafından sağlanır, Color.kt bunu okur. */
val LocalSeccoPalette = staticCompositionLocalOf { AuroraPalette }
