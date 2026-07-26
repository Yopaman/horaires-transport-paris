package town.pablo.horaires_transports.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import town.pablo.horaires_transports.HorairesApp
import town.pablo.horaires_transports.data.FavoritesRepository
import town.pablo.horaires_transports.data.TransitRepository
import town.pablo.horaires_transports.domain.DirectionBoard

sealed interface BoardState {
    data object Loading : BoardState
    data class Ready(val directions: List<DirectionBoard>) : BoardState
    data object Error : BoardState
}

data class HomeItem(val stationId: String, val stationName: String, val board: BoardState)

data class HomeUiState(
    val apiKeyConfigured: Boolean = true,
    val loading: Boolean = true,
    val items: List<HomeItem> = emptyList(),
)

/** A favourited station with the set of (line|direction) keys chosen for it. */
private data class FavStation(val stationId: String, val stationName: String, val favKeys: Set<String>)

class HomeViewModel(
    private val transit: TransitRepository,
    private val favorites: FavoritesRepository,
    val apiKeyConfigured: Boolean,
) : ViewModel() {

    private val boards = MutableStateFlow<Map<String, BoardState>>(emptyMap())

    private val favStations: StateFlow<List<FavStation>> =
        favorites.favorites.map { lines ->
            lines.groupBy { it.stationId }.map { (stationId, rows) ->
                FavStation(
                    stationId = stationId,
                    stationName = rows.first().stationName,
                    favKeys = rows.map { FavoritesRepository.keyOf(it.lineKey, it.direction) }.toSet(),
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<HomeUiState> =
        combine(favStations, boards) { stations, boardMap ->
            HomeUiState(
                apiKeyConfigured = apiKeyConfigured,
                loading = false,
                items = stations.map { HomeItem(it.stationId, it.stationName, boardMap[it.stationId] ?: BoardState.Loading) },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            favStations.collect { stations -> stations.forEach { loadBoard(it) } }
        }
    }

    fun refresh() {
        viewModelScope.launch { favStations.value.forEach { loadBoard(it) } }
    }

    private fun loadBoard(station: FavStation) {
        if (!apiKeyConfigured) {
            boards.update(station.stationId, BoardState.Error)
            return
        }
        viewModelScope.launch {
            boards.update(station.stationId, BoardState.Loading)
            val result = runCatching {
                transit.getStationBoard(station.stationId).directions
                    .filter { FavoritesRepository.keyOf(it.line.key, it.direction) in station.favKeys }
                    .map { it.copy(upcoming = it.upcoming.take(HOME_MAX_DEPARTURES)) }
            }
            result.exceptionOrNull()?.let {
                android.util.Log.e("Horaires", "home board failed for ${station.stationId}", it)
            }
            boards.update(
                station.stationId,
                result.fold({ BoardState.Ready(it) }, { BoardState.Error }),
            )
        }
    }

    private fun MutableStateFlow<Map<String, BoardState>>.update(id: String, state: BoardState) {
        value = value.toMutableMap().apply { put(id, state) }
    }

    companion object {
        const val HOME_MAX_DEPARTURES = 3

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HorairesApp
                HomeViewModel(
                    app.container.transitRepository,
                    app.container.favoritesRepository,
                    app.container.apiKeyConfigured,
                )
            }
        }
    }
}
