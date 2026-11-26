package app.sprout.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.sprout.R
import app.sprout.advisor.AdvisorViewModel
import app.sprout.core.AppContainer
import app.sprout.ui.screens.AskScreen
import app.sprout.ui.screens.FarmScreen
import app.sprout.ui.screens.HistoryScreen
import app.sprout.ui.screens.SettingsScreen
import app.sprout.ui.screens.ToolsScreen

private data class Tab(val route: String, val labelRes: Int, val icon: ImageVector)

/**
 * Five tabs, which is the ceiling for a bottom bar before the labels start
 * truncating — and these labels have to survive being rendered in Tamil.
 */
private val tabs = listOf(
    Tab("ask", R.string.tab_ask, Icons.Filled.QuestionAnswer),
    Tab("farm", R.string.tab_farm, Icons.Filled.Agriculture),
    Tab("tools", R.string.tab_tools, Icons.Filled.Calculate),
    Tab("history", R.string.tab_history, Icons.Filled.History),
    Tab("settings", R.string.tab_settings, Icons.Filled.Settings),
)

@Composable
fun SproutNav(container: AppContainer, vm: AdvisorViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: "ask"

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        // Icon plus a visible label always. An icon-only bar is
                        // a guessing game for anyone who has not used the app
                        // before, which is everyone it is built for.
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.labelRes)) },
                        alwaysShowLabel = true,
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "ask",
            modifier = Modifier.padding(padding),
        ) {
            composable("ask") { AskScreen(vm) }
            composable("farm") { FarmScreen(vm, container.profiles) }
            composable("tools") { ToolsScreen(vm) }
            composable("history") { HistoryScreen(vm) }
            composable("settings") { SettingsScreen(vm, container) }
        }
    }
}
