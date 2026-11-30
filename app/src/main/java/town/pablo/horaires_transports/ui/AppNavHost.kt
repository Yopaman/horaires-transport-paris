package town.pablo.horaires_transports.ui

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Traffic
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.appContainer
import town.pablo.horaires_transports.ui.detail.StationDetailScreen
import town.pablo.horaires_transports.ui.home.HomeScreen
import town.pablo.horaires_transports.ui.search.SearchScreen
import town.pablo.horaires_transports.ui.setup.ApiKeyScreen
import town.pablo.horaires_transports.ui.traffic.TrafficLineScreen
import town.pablo.horaires_transports.ui.traffic.TrafficScreen

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"

    /** First-launch key entry (no back) and later key change from Home (with back). */
    const val API_KEY_SETUP = "api_key_setup"
    const val API_KEY_EDIT = "api_key_edit"
    const val STATION = "station/{id}?name={name}&stop={stop}"

    /** [stopKey] restricts the board to one bus stop of the station (search hit on that stop). */
    fun station(id: String, name: String, stopKey: String? = null): String =
        "station/${Uri.encode(id)}?name=${Uri.encode(name)}" +
            (stopKey?.let { "&stop=${Uri.encode(it)}" } ?: "")

    const val STATION_DEEPLINK = "horaires://station/{id}?name={name}&stop={stop}"

    const val TRAFFIC = "traffic"
    const val TRAFFIC_LINE = "traffic/line/{lineId}"
    fun trafficLine(lineId: String): String = "traffic/line/${Uri.encode(lineId)}"
}

/** Top-level destinations of the bottom navigation bar. */
private enum class Tab(val route: String, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME(Routes.HOME, R.string.nav_home, Icons.Outlined.Home, Icons.Filled.Home),
    TRAFFIC(Routes.TRAFFIC, R.string.nav_traffic, Icons.Outlined.Traffic, Icons.Filled.Traffic),
}

@Composable
private fun BottomBar(navController: NavHostController, currentRoute: String?) {
    ShortNavigationBar {
        Tab.entries.forEach { tab ->
            val selected = currentRoute == tab.route
            ShortNavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        navController.navigate(tab.route) {
                            // Home is the root of the tabs: switching keeps one entry per tab
                            // and restores each tab's scroll position.
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
            )
        }
    }
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val context = LocalContext.current
    // Decided once: without a key, the app opens on the key screen before anything else.
    val startDestination = remember {
        if (context.appContainer.apiKeyConfigured) Routes.HOME else Routes.API_KEY_SETUP
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = Tab.entries.any { it.route == currentRoute }

    // Each screen has its own Scaffold; this outer one only adds the bar (and its inset) below.
    Scaffold(
        bottomBar = { if (showBottomBar) BottomBar(navController, currentRoute) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.API_KEY_SETUP) {
                ApiKeyScreen(
                    onSaved = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.API_KEY_SETUP) { inclusive = true }
                        }
                    },
                    onBack = null,
                )
            }
            composable(Routes.API_KEY_EDIT) {
                ApiKeyScreen(
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onSearch = { navController.navigate(Routes.SEARCH) },
                    onSettings = { navController.navigate(Routes.API_KEY_EDIT) },
                    onOpenStation = { id, name -> navController.navigate(Routes.station(id, name)) },
                )
            }
            composable(Routes.TRAFFIC) {
                TrafficScreen(
                    onOpenLine = { navController.navigate(Routes.trafficLine(it)) },
                    onSettings = { navController.navigate(Routes.API_KEY_EDIT) },
                )
            }
            composable(
                route = Routes.TRAFFIC_LINE,
                arguments = listOf(navArgument("lineId") { type = NavType.StringType }),
            ) { entry ->
                TrafficLineScreen(
                    lineId = Uri.decode(entry.arguments?.getString("lineId").orEmpty()),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onOpenStation = { id, name, stop -> navController.navigate(Routes.station(id, name, stop)) },
                )
            }
            composable(
                route = Routes.STATION,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                    navArgument("stop") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
                deepLinks = listOf(navDeepLink { uriPattern = Routes.STATION_DEEPLINK }),
            ) { entry ->
                val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                val stop = entry.arguments?.getString("stop")?.let(Uri::decode)?.ifBlank { null }
                StationDetailScreen(
                    stationId = id,
                    stationName = name,
                    stopKey = stop,
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.STATION) { inclusive = true }
                            }
                        }
                    },
                )
            }
        }
    }
}
