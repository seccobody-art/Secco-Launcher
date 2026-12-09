package com.secco.launcher.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.secco.launcher.core.accounts.MinecraftAccount
import com.secco.launcher.core.settings.AppLanguage
import com.secco.launcher.core.settings.GlassIntensity
import com.secco.launcher.core.settings.SeccoSettings
import com.secco.launcher.core.settings.ThemePreset
import com.secco.launcher.ui.screens.AccountsScreen
import com.secco.launcher.ui.screens.HomeScreen
import com.secco.launcher.ui.screens.PlaceholderScreen
import com.secco.launcher.ui.screens.SettingsScreen
import com.secco.launcher.ui.screens.VersionsScreen
import com.secco.launcher.ui.theme.LocalSeccoStrings

@Composable
fun SeccoNavHost(
    navController: NavHostController,
    settings: SeccoSettings,
    accounts: List<MinecraftAccount>,
    activeAccountId: String?,
    onThemeChange: (ThemePreset) -> Unit,
    onAccentChange: (Int?) -> Unit,
    onGlassChange: (GlassIntensity) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onAddOfflineAccount: (String) -> Unit,
    onSelectAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalSeccoStrings.current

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
            HomeScreen(
                activeAccountName = accounts.firstOrNull { it.id == activeAccountId }?.username,
                onOpenAccounts = {
                    navController.navigate(SeccoDestination.Accounts.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenSettings = {
                    navController.navigate(SeccoDestination.Settings.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
        composable(SeccoDestination.Versions.route) {
            PlaceholderScreen(
                title = strings.versionsTitle,
                message = strings.versionsBody,
                icon = SeccoDestination.Versions.icon
            )
        }
        composable(SeccoDestination.Accounts.route) {
            AccountsScreen(
                accounts = accounts,
                activeId = activeAccountId,
                onAddOffline = onAddOfflineAccount,
                onSelect = onSelectAccount,
                onRemove = onRemoveAccount
            )
        }
        composable(SeccoDestination.Downloads.route) {
            PlaceholderScreen(
                title = strings.downloadsTitle,
                message = strings.downloadsBody,
                icon = SeccoDestination.Downloads.icon
            )
        }
        composable(SeccoDestination.Mods.route) {
            PlaceholderScreen(
                title = strings.modsTitle,
                message = strings.modsBody,
                icon = SeccoDestination.Mods.icon
            )
        }
                composable(SeccoDestination.Website.route) {
            PlaceholderScreen(
                title = strings.websiteTitle,
                message = strings.websiteBody,
                icon = SeccoDestination.Website.icon
            )
        }
        composable(SeccoDestination.Donate.route) {
            PlaceholderScreen(
                title = strings.donateTitle,
                message = strings.donateBody,
                icon = SeccoDestination.Donate.icon
            )
        }
        composable(SeccoDestination.TikTokLive.route) {
            PlaceholderScreen(
                title = strings.tiktokTitle,
                message = strings.tiktokBody,
                icon = SeccoDestination.TikTokLive.icon
            )
        }
        composable(SeccoDestination.DelChunk.route) {
            PlaceholderScreen(
                title = strings.delchunkTitle,
                message = strings.delchunkBody,
                icon = SeccoDestination.DelChunk.icon
            )
        }
        composable(SeccoDestination.ChunkBase.route) {
            PlaceholderScreen(
                title = strings.chunkbaseTitle,
                message = strings.chunkbaseBody,
                icon = SeccoDestination.ChunkBase.icon
            )
        }
        composable(SeccoDestination.Settings.route) {
            SettingsScreen(
                settings = settings,
                onThemeChange = onThemeChange,
                onAccentChange = onAccentChange,
                onGlassChange = onGlassChange,
                onLanguageChange = onLanguageChange
            )
        }
    }
}
