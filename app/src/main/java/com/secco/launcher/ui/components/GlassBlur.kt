package com.secco.launcher.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.secco.launcher.core.settings.GlassIntensity
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle

/**
 * Cam bulanıklığının ortak durumu.
 * AuroraBackground kaynak (haze), GlassPanel hedef (hazeChild) olarak bunu paylaşır.
 * SeccoApp tarafından sağlanır; yoksa (null) bulanıklık çizilmez.
 */
val LocalSeccoHazeState = compositionLocalOf<HazeState?> { null }

/** Seçili cam yoğunluğu; kaynak ve paneller aynı değeri okur. */
val LocalSeccoGlassIntensity = compositionLocalOf { GlassIntensity.Light }

/**
 * Yoğunluğa göre haze stilini üretir.
 * Off ise null döner: hiçbir bulanıklık çizilmez, en az pil tüketimi.
 */
fun hazeStyleFor(intensity: GlassIntensity, tint: Color): HazeStyle? = when (intensity) {
    GlassIntensity.Off -> null
    GlassIntensity.Light -> HazeStyle(
        tint = tint.copy(alpha = 0.10f),
        blurRadius = 12.dp,
        noiseFactor = 0.03f
    )
    GlassIntensity.Strong -> HazeStyle(
        tint = tint.copy(alpha = 0.16f),
        blurRadius = 24.dp,
        noiseFactor = 0.05f
    )
}
