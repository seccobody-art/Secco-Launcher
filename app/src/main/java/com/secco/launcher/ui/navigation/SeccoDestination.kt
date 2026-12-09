package com.secco.launcher.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.vector.ImageVector
import com.secco.launcher.ui.theme.SeccoStrings

/**
 * Sidebar ve navigasyon grafiğinin tek kaynağı.
 *
 * page: sidebar'ın hangi sayfasında görüneceği (0 = 1. sayfa, 1 = 2. sayfa).
 * Yeni bir sayfa eklemek için: buraya bir satır ekle + SeccoNavHost'ta composable ekle
 * + Strings.kt'de iki dilde etiketini yaz (navLabel aşağıda).
 */
enum class SeccoDestination(
    val route: String,
    val icon: ImageVector,
    val page: Int
) {
    Home("home", Icons.Rounded.Home, 0),
    Versions("versions", Icons.Rounded.Layers, 0),
    Downloads("downloads", Icons.Rounded.Download, 0),
    Accounts("accounts", Icons.Rounded.Person, 0),
    Settings("settings", Icons.Rounded.Settings, 0),
    Website("website", Icons.Rounded.Public, 0),
    Donate("donate", Icons.Rounded.Favorite, 1),
    Mods("mods", Icons.Rounded.Extension, 1),
    TikTokLive("tiktok", Icons.Rounded.Videocam, 1),
    DelChunk("delchunk", Icons.Rounded.GridView, 1),
    ChunkBase("chunkbase", Icons.Rounded.Map, 1);

    companion object {
        fun fromRoute(route: String?): SeccoDestination {
            return entries.firstOrNull { it.route == route } ?: Home
        }

        /** Sidebar sayfa sayısı (1 ve 2). */
        val pageCount: Int = 2

        fun forPage(page: Int): List<SeccoDestination> =
            entries.filter { it.page == page }
    }
}

/** Sayfa adı, seçili dilin metinlerinden okunur. */
fun SeccoStrings.navLabel(destination: SeccoDestination): String = when (destination) {
    SeccoDestination.Home -> navHome
    SeccoDestination.Versions -> navVersions
    SeccoDestination.Downloads -> navDownloads
    SeccoDestination.Accounts -> navAccounts
    SeccoDestination.Settings -> navSettings
    SeccoDestination.Website -> navWebsite
    SeccoDestination.Donate -> navDonate
    SeccoDestination.Mods -> navMods
    SeccoDestination.TikTokLive -> navTikTok
    SeccoDestination.DelChunk -> navDelChunk
    SeccoDestination.ChunkBase -> navChunkBase
}
