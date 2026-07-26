package town.pablo.horaires_transports.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import town.pablo.horaires_transports.ui.detail.StationDetailScreen
import town.pablo.horaires_transports.ui.home.HomeScreen
import town.pablo.horaires_transports.ui.search.SearchScreen

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val STATION = "station/{id}?name={name}"

    fun station(id: String, name: String): String =
        "station/${Uri.encode(id)}?name=${Uri.encode(name)}"

    const val STATION_DEEPLINK = "horaires://station/{id}?name={name}"
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onSearch = { navController.navigate(Routes.SEARCH) },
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
