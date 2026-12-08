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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.secco.launcher.core.settings.SeccoSettings
import com.secco.launcher.core.settings.ThemePreset
import com.secco.launcher.ui.components.AuroraBackground
import com.secco.launcher.ui.components.SeccoSidebar
import com.secco.launcher.ui.navigation.SeccoDestination
import com.secco.launcher.ui.navigation.SeccoNavHost
import com.secco.launcher.ui.theme.SeccoBackgroundBottom
import kotlinx.coroutines.launch

/**
 * Uygulama kabuğu:
 * - Geniş ekran (tablet / yatay telefon): kalıcı sidebar
 * - Dar ekran: hamburger menülü çekmece
 */
@Composable
fun SeccoApp(
    settings: SeccoSettings,
    onThemeChange: (ThemePreset) -> Unit,
    onAccentChange: (Int?) -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SeccoDestination.Home.route
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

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
                        onThemeChange = onThemeChange,
                        onAccentChange = onAccentChange,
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
                            title = SeccoDestination.fromRoute(currentRoute).label,
                            onMenuClick = { scope.launch { drawerState.open() } }
                        )
                        SeccoNavHost(
                            navController = navController,
                            settings = settings,
                            onThemeChange = onThemeChange,
                            onAccentChange = onAccentChange,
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

@Composable
private fun SeccoTopBar(title: String, onMenuClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onMenuClick) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = "Menü"
            )
        }
        Text(text = title, style = MaterialTheme.typography.titleLarge)
    }
}
