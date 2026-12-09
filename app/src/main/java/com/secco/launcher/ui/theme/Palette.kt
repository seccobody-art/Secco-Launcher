package com.secco.launcher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.secco.launcher.core.settings.ThemePreset

/**
 * Bir temanın bütün renkleri. Ekranlar renkleri MaterialTheme üzerinden ya da
 * Color.kt'deki kısayollar üzerinden okur; hiçbir ekran tema adını bilmez.
 *
 * v3 ek alanları:
 * - gradientStart / gradientEnd: buton ve seçili öğe gradyanı
 * - hud: HUD ve "Düzenle" vurgusu (açık mavi)
 * - panelFill / panelBorder: cam panelin koyu dolgusu ve turuncu kenarlığı
 * - microsoft / offline / ely: hesap türü renkleri
 * - warningText: pembe-kırmızı uyarı yazısı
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
    val error: Color,
    val gradientStart: Color = accent,
    val gradientEnd: Color = accentSecondary,
    val hud: Color = Color(0xFF7FD6FF),
    val panelFill: Color = Color(0xB30F0805),
    val panelBorder: Color = Color(0x73FF6A1F),
    val microsoft: Color = Color(0xFF2F9BFF),
    val offline: Color = Color(0xFFFF8A3D),
    val ely: Color = Color(0xFFB58CFF),
    val warningText: Color = Color(0xFFFF5C8A)
)

/** Aynı cam efekti ve durum renkleri her temada geçerli. */
private fun palette(
    top: Color,
    bottom: Color,
    accent: Color,
    accentSecondary: Color,
    gradientStart: Color = accent,
    gradientEnd: Color = accentSecondary,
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
    error = Color(0xFFF87171),
    gradientStart = gradientStart,
    gradientEnd = gradientEnd,
    panelFill = top.copy(alpha = 0.68f),
    panelBorder = gradientStart.copy(alpha = 0.42f)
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
    accentSecondary = Color(0xFF9CA3AF),
    gradientStart = Color(0xFF6B7280),
    gradientEnd = Color(0xFFD4D4D8)
)

/** Secco v3 varsayılan görünümü: koyu kahve zemin, turuncu-kırmızı-sarı gradyan. */
private val ObsidianPalette = palette(
    top = Color(0xFF0F0805),
    bottom = Color(0xFF1D1109),
    accent = Color(0xFFFF4E1A),
    accentSecondary = Color(0xFFFFA630),
    gradientStart = Color(0xFFFF4E1A),
    gradientEnd = Color(0xFFFFA630)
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
    return if (customAccentArgb == null) {
        base
    } else {
        base.copy(
            accent = Color(customAccentArgb),
            gradientStart = Color(customAccentArgb)
        )
    }
}

/** Aktif palet. SeccoTheme tarafından sağlanır, Color.kt bunu okur. */
val LocalSeccoPalette = staticCompositionLocalOf { ObsidianPalette }
