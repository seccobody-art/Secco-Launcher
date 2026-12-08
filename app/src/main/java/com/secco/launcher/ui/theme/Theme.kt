package com.secco.launcher.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.secco.launcher.core.settings.SeccoSettings

/**
 * Faz 2 tema girişi: seçili tema + varsa özel vurgu rengi burada uygulanır.
 * Ekranlar renkleri MaterialTheme / Color.kt üzerinden okuduğu için
 * tema değişimi ekran kodlarını etkilemez.
 */
@Composable
fun SeccoTheme(
    settings: SeccoSettings = SeccoSettings(),
    content: @Composable () -> Unit
) {
    val palette = remember(settings.theme, settings.customAccentArgb) {
        paletteFor(settings.theme, settings.customAccentArgb)
    }

    // Seçili dilin metinleri bütün ekranlara buradan yayılır.
    val strings = remember(settings.language) { stringsFor(settings.language) }

    val colorScheme = remember(palette) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accent.copy(alpha = 0.24f),
            onPrimaryContainer = palette.onSurface,
            secondary = palette.accentSecondary,
            onSecondary = Color.White,
            background = palette.backgroundTop,
            onBackground = palette.onSurface,
            surface = palette.backgroundBottom,
            onSurface = palette.onSurface,
            surfaceVariant = palette.glassFillStrong,
            onSurfaceVariant = palette.onSurfaceMuted,
            error = palette.error,
            outline = palette.glassBorder
        )
    }

    CompositionLocalProvider(
        LocalSeccoPalette provides palette,
        LocalSeccoStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SeccoTypography
        ) {
            // Compose varsayılan içerik rengi siyahtır. Koyu cam arayüzde rengi
            // açıkça yazılmayan bütün yazılar (saat, bölüm başlıkları, kart
            // başlıkları) siyah görünüyordu; burada açık metin rengini veriyoruz.
            CompositionLocalProvider(LocalContentColor provides palette.onSurface) {
                content()
            }
        }
    }
}
