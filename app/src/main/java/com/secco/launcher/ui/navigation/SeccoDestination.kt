package com.secco.launcher.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.secco.launcher.ui.theme.SeccoStrings

/**
 * Sidebar ve navigasyon grafiğinin tek kaynağı.
 * Yeni bir sayfa eklemek için: buraya bir satır ekle + SeccoNavHost'ta composable ekle
 * + Strings.kt'de iki dilde etiketini yaz (navLabel aşağıda).
 */
enum class SeccoDestination(
    val route: String,
    val icon: ImageVector
) {
    Home("home", Icons.Rounded.Home),
    Versions("versions", Icons.Rounded.Layers),
    Accounts("accounts", Icons.Rounded.Person),
    Downloads("downloads", Icons.Rounded.Download),
    Mods("mods", Icons.Rounded.Extension),
    Settings("settings", Icons.Rounded.Settings);

    companion object {
        fun fromRoute(route: String?): SeccoDestination {
            return entries.firstOrNull { it.route == route } ?: Home
        }
    }
}

/** Sayfa adı, seçili dilin metinlerinden okunur. */
fun SeccoStrings.navLabel(destination: SeccoDestination): String = when (destination) {
    SeccoDestination.Home -> navHome
    SeccoDestination.Versions -> navVersions
    SeccoDestination.Accounts -> navAccounts
    SeccoDestination.Downloads -> navDownloads
    SeccoDestination.Mods -> navMods
    SeccoDestination.Settings -> navSettings
}
