package com.secco.launcher.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val SeccoColorScheme = darkColorScheme(
    primary = SeccoAccent,
    onPrimary = Color.White,
    primaryContainer = SeccoAccent.copy(alpha = 0.24f),
    onPrimaryContainer = SeccoOnSurface,
    secondary = SeccoAccentSecondary,
    onSecondary = Color.White,
    background = SeccoBackgroundTop,
    onBackground = SeccoOnSurface,
    surface = SeccoBackgroundBottom,
    onSurface = SeccoOnSurface,
    surfaceVariant = GlassFillStrong,
    onSurfaceVariant = SeccoOnSurfaceMuted,
    error = SeccoError,
    outline = GlassBorder
)

/**
 * Faz 1 tema girişi. Faz 2'de kullanıcı temaları (Secco Galaxy, Marine, ...)
 * buraya bağlanacak; ekranlar MaterialTheme üzerinden okuduğu için
 * o aşamada ekran kodları değişmeyecek.
 */
@Composable
fun SeccoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SeccoColorScheme,
        typography = SeccoTypography
    ) {
        // Compose varsayılan içerik rengi siyahtır. Koyu cam arayüzde rengi
        // açıkça yazılmayan bütün yazılar (saat, bölüm başlıkları, kart
        // başlıkları) siyah görünüyordu; burada açık metin rengini veriyoruz.
        CompositionLocalProvider(LocalContentColor provides SeccoOnSurface) {
            content()
        }
    }
}
