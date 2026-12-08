package com.secco.launcher.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.secco.launcher.core.settings.GlassIntensity
import com.secco.launcher.ui.theme.SeccoAccent
import com.secco.launcher.ui.theme.SeccoAccentSecondary
import com.secco.launcher.ui.theme.SeccoBackgroundBottom
import com.secco.launcher.ui.theme.SeccoBackgroundTop
import dev.chrisbanes.haze.haze

/**
 * Liquid Glass arayüzünün arka planı.
 * İki yumuşak ışık lekesi çok yavaş hareket eder.
 *
 * Cam bulanıklığı (haze) açıksa, yalnızca bu arka planı çizen iç Box haze kaynağı
 * olur; ekran içeriği kaynağa girmez. Böylece paneller sadece arka planı bulanıklaştırır.
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    // Renkler aktif temadan okunur; Canvas'ın çizim bloğu @Composable olmadığı için
    // değerleri burada bir kez alıyoruz.
    val accent = SeccoAccent
    val accentSecondary = SeccoAccentSecondary
    val backgroundTop = SeccoBackgroundTop
    val backgroundBottom = SeccoBackgroundBottom

    val hazeState = LocalSeccoHazeState.current
    val glassIntensity = LocalSeccoGlassIntensity.current

    val transition = rememberInfiniteTransition(label = "aurora")

    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(backgroundTop, backgroundBottom)))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (hazeState != null && glassIntensity != GlassIntensity.Off) {
                        Modifier.haze(hazeState)
                    } else {
                        Modifier
                    }
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val firstCenter = Offset(
                    x = size.width * (0.18f + 0.22f * shift),
                    y = size.height * 0.10f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.30f), Color.Transparent),
                        center = firstCenter,
                        radius = size.minDimension * 0.75f
                    ),
                    radius = size.minDimension * 0.75f,
                    center = firstCenter
                )

                val secondCenter = Offset(
                    x = size.width * (0.85f - 0.25f * shift),
                    y = size.height * 0.72f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentSecondary.copy(alpha = 0.26f), Color.Transparent),
                        center = secondCenter,
                        radius = size.minDimension * 0.65f
                    ),
                    radius = size.minDimension * 0.65f,
                    center = secondCenter
                )
            }
        }

        content()
    }
}
