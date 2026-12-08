package com.secco.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.secco.launcher.core.settings.SeccoSettings
import com.secco.launcher.ui.SeccoApp
import com.secco.launcher.ui.theme.SeccoTheme

/**
 * Tek Activity yaklaşımı: bütün ekranlar Jetpack Compose ile çizilir.
 * Faz 6'da oyun yüzeyi (SurfaceView) ayrı bir Activity olarak eklenecek.
 *
 * Ayarlar DataStore'dan akış olarak okunur: kullanıcı temayı, cam yoğunluğunu
 * veya dili değiştirdiği anda bütün arayüz yeniden çizilir.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = (application as SeccoApplication).settingsRepository

        setContent {
            val settings by repository.settings.collectAsState(initial = SeccoSettings())

            SeccoTheme(settings = settings) {
                SeccoApp(
                    settings = settings,
                    onThemeChange = { theme -> repository.setTheme(theme) },
                    onAccentChange = { argb -> repository.setCustomAccent(argb) },
                    onGlassChange = { intensity -> repository.setGlassIntensity(intensity) },
                    onLanguageChange = { language -> repository.setLanguage(language) }
                )
            }
        }
    }
}
