package com.secco.launcher.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.secco.launcher.core.accounts.MinecraftAccount
import com.secco.launcher.core.settings.AppLanguage
import com.secco.launcher.core.settings.GlassIntensity
import com.secco.launcher.core.settings.SeccoSettings
import com.secco.launcher.core.settings.ThemePreset
import com.secco.launcher.ui.components.AuroraBackground
import com.secco.launcher.ui.components.LocalSeccoGlassIntensity
import com.secco.launcher.ui.components.LocalSeccoHazeState
import com.secco.launcher.ui.components.SeccoSidebar
import com.secco.launcher.ui.navigation.SeccoDestination
import com.secco.launcher.ui.navigation.SeccoNavHost
import com.secco.launcher.ui.navigation.navLabel
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoBackgroundBottom
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Uygulama kabuğu:
 * - Geniş ekran (tablet / yatay telefon): kalıcı sidebar
 * - Dar ekran: hamburger menülü çekmece
 *
 * Cam bulanıklığının ortak durumu burada oluşturulur: arka plan kaynak,
 * paneller hedef olarak aynı HazeState'i kullanır.
 */
@Composable
fun SeccoApp(
    settings: SeccoSettings,
    accounts: List<MinecraftAccount>,
    activeAccountId: String?,
    onThemeChange: (ThemePreset) -> Unit,
    onAccentChange: (Int?) -> Unit,
    onGlassChange: (GlassIntensity) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onAddOfflineAccount: (String) -> Unit,
    onSelectAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit
) {
    val strings = LocalSeccoStrings.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SeccoDestination.Home.route
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }

    val onSelect: (SeccoDestination) -> Unit = { destination ->
        scope.launch { drawerState.close() }
        if (destination.route != currentRoute) {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    CompositionLocalProvider(
        LocalSeccoHazeState provides hazeState,
        LocalSeccoGlassIntensity provides settings.glassIntensity
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wideLayout = maxWidth >= 840.dp

            AuroraBackground {
                if (wideLayout) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        SeccoSidebar(
                            currentRoute = currentRoute,
                            onSelect = onSelect,
                            modifier = Modifier
                                .width(248.dp)
                                .fillMaxHeight()
                        )
                        SeccoNavHost(
                            navController = navController,
                            settings = settings,
                            accounts = accounts,
                            activeAccountId = activeAccountId,
                            onThemeChange = onThemeChange,
                            onAccentChange = onAccentChange,
                            onGlassChange = onGlassChange,
                            onLanguageChange = onLanguageChange,
                            onAddOfflineAccount = onAddOfflineAccount,
                            onSelectAccount = onSelectAccount,
                            onRemoveAccount = onRemoveAccount,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = SeccoBackgroundBottom
                            ) {
                                SeccoSidebar(
                                    currentRoute = currentRoute,
                                    onSelect = onSelect,
                                    modifier = Modifier.fillMaxHeight()
                                )
                            }
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            SeccoTopBar(
                                title = strings.navLabel(
                                    SeccoDestination.fromRoute(currentRoute)
                                ),
                                menuLabel = strings.menu,
                                onMenuClick = { scope.launch { drawerState.open() } }
                            )
                            SeccoNavHost(
                                navController = navController,
                                settings = settings,
                                accounts = accounts,
                                activeAccountId = activeAccountId,
                                onThemeChange = onThemeChange,
                                onAccentChange = onAccentChange,
                                onGlassChange = onGlassChange,
                                onLanguageChange = onLanguageChange,
                                onAddOfflineAccount = onAddOfflineAccount,
                                onSelectAccount = onSelectAccount,
                                onRemoveAccount = onRemoveAccount,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeccoTopBar(title: String, menuLabel: String, onMenuClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onMenuClick) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = menuLabel
            )
        }
        Text(text = title, style = MaterialTheme.typography.titleLarge)
    }
}
