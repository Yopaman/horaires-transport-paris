package town.pablo.horaires_transports.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import town.pablo.horaires_transports.appContainer
import town.pablo.horaires_transports.ui.detail.StationDetailScreen
import town.pablo.horaires_transports.ui.home.HomeScreen
import town.pablo.horaires_transports.ui.search.SearchScreen
import town.pablo.horaires_transports.ui.setup.ApiKeyScreen

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"

    /** First-launch key entry (no back) and later key change from Home (with back). */
    const val API_KEY_SETUP = "api_key_setup"
    const val API_KEY_EDIT = "api_key_edit"
    const val STATION = "station/{id}?name={name}"

    fun station(id: String, name: String): String =
        "station/${Uri.encode(id)}?name=${Uri.encode(name)}"

    const val STATION_DEEPLINK = "horaires://station/{id}?name={name}"
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val context = LocalContext.current
    // Decided once: without a key, the app opens on the key screen before anything else.
    val startDestination = remember {
        if (context.appContainer.apiKeyConfigured) Routes.HOME else Routes.API_KEY_SETUP
    }

    NavHost(navController = navController, startDestination = startDestination) {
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
        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onOpenStation = { id, name -> navController.navigate(Routes.station(id, name)) },
            )
        }
        composable(
            route = Routes.STATION,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" },
            ),
            deepLinks = listOf(navDeepLink { uriPattern = Routes.STATION_DEEPLINK }),
        ) { entry ->
            val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
            val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
            StationDetailScreen(
                stationId = id,
                stationName = name,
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
