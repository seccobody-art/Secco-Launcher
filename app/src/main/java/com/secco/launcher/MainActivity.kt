package com.secco.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.secco.launcher.ui.SeccoApp
import com.secco.launcher.ui.theme.SeccoTheme

/**
 * Tek Activity yaklaşımı: bütün ekranlar Jetpack Compose ile çizilir.
 * Faz 6'da oyun yüzeyi (SurfaceView) ayrı bir Activity olarak eklenecek.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SeccoTheme {
                SeccoApp()
            }
        }
    }
}
