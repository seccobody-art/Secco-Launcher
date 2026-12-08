package com.secco.launcher.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Sidebar ve navigasyon grafiğinin tek kaynağı.
 * Yeni bir sayfa eklemek için: buraya bir satır ekle + SeccoNavHost'ta composable ekle.
 */
enum class SeccoDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    Home("home", "Ana Sayfa", Icons.Rounded.Home),
    Versions("versions", "Sürümler", Icons.Rounded.Layers),
    Accounts("accounts", "Hesaplar", Icons.Rounded.Person),
    Downloads("downloads", "İndirmeler", Icons.Rounded.Download),
    Mods("mods", "Modlar", Icons.Rounded.Extension),
    Settings("settings", "Ayarlar", Icons.Rounded.Settings);

    companion object {
        fun fromRoute(route: String?): SeccoDestination {
            return entries.firstOrNull { it.route == route } ?: Home
        }
    }
}
