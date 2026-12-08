package com.secco.launcher.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.secco.launcher.core.settings.SeccoSettings
import com.secco.launcher.core.settings.ThemePreset
import com.secco.launcher.ui.screens.HomeScreen
import com.secco.launcher.ui.screens.PlaceholderScreen
import com.secco.launcher.ui.screens.SettingsScreen

@Composable
fun SeccoNavHost(
    navController: NavHostController,
    settings: SeccoSettings,
    onThemeChange: (ThemePreset) -> Unit,
    onAccentChange: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = SeccoDestination.Home.route,
        modifier = modifier,
        enterTransition = {
            fadeIn(animationSpec = tween(220)) +
                slideInHorizontally(animationSpec = tween(220)) { fullWidth -> fullWidth / 16 }
        },
        exitTransition = {
            fadeOut(animationSpec = tween(140))
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(220))
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(140)) +
                slideOutHorizontally(animationSpec = tween(140)) { fullWidth -> fullWidth / 16 }
        }
    ) {
        composable(SeccoDestination.Home.route) {
            HomeScreen()
        }
        composable(SeccoDestination.Versions.route) {
            PlaceholderScreen(
                title = "Sürümler",
                message = "Sürüm listesi, indirme, silme ve sürüme özel ayarlar Faz 4'te eklenecek.",
                icon = SeccoDestination.Versions.icon
            )
        }
        composable(SeccoDestination.Accounts.route) {
            PlaceholderScreen(
                title = "Hesaplar",
                message = "Offline ve Microsoft hesap girişi Faz 3'te eklenecek.",
                icon = SeccoDestination.Accounts.icon
            )
        }
        composable(SeccoDestination.Downloads.route) {
            PlaceholderScreen(
                title = "İndirmeler",
                message = "İndirme kuyruğu Faz 4'te, mod/shader mağazası Faz 8'de eklenecek.",
                icon = SeccoDestination.Downloads.icon
            )
        }
        composable(SeccoDestination.Mods.route) {
            PlaceholderScreen(
                title = "Modlar",
                message = "Mod, shader ve resource pack yönetimi Faz 8'de eklenecek.",
                icon = SeccoDestination.Mods.icon
            )
        }
        composable(SeccoDestination.Settings.route) {
            SettingsScreen(
                settings = settings,
                onThemeChange = onThemeChange,
                onAccentChange = onAccentChange
            )
        }
    }
}
