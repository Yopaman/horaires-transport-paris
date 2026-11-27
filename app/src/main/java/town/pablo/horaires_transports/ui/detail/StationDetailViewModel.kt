package town.pablo.horaires_transports.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import town.pablo.horaires_transports.HorairesApp
import town.pablo.horaires_transports.data.FavoritesRepository
import town.pablo.horaires_transports.data.TransitRepository
import town.pablo.horaires_transports.data.local.FavoriteLine
import town.pablo.horaires_transports.domain.DirectionBoard
import town.pablo.horaires_transports.domain.StationBoard

data class DetailUiState(
    val stationName: String,
    val apiKeyConfigured: Boolean,
    val loading: Boolean = true,
    val error: Boolean = false,
    val board: StationBoard? = null,
)

class StationDetailViewModel(
    private val stationId: String,
    stationName: String,
    /** Set when opened from a search hit on one bus stop: only that stop's boards are shown. */
    private val stopKey: String?,
    private val transit: TransitRepository,
    private val favorites: FavoritesRepository,
    apiKeyConfigured: Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DetailUiState(stationName = stationName, apiKeyConfigured = apiKeyConfigured)
    )
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val stationFavorites: StateFlow<List<FavoriteLine>> = favorites.stationFavorites(stationId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** favKey of each favourited board -> its favourite row id; drives the per-card stars. */
    val favoriteIdsByBoard: StateFlow<Map<String, String>> =
        combine(stationFavorites, _uiState) { favs, state ->
            FavoritesRepository.matchBoards(favs, state.board?.directions.orEmpty())
                .entries.associate { (fav, board) -> board.favKey to fav.id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    init {
        refresh()
    }

    fun refresh() {
        if (!_uiState.value.apiKeyConfigured) {
            _uiState.value = _uiState.value.copy(loading = false, error = true)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = false)
            val result = runCatching { transit.getStationBoard(stationId) }.map { board ->
                if (stopKey == null) board
                else board.copy(
                    directions = board.directions
                        .filter { it.stopKey == stopKey }
                        .map { it.copy(stopName = null) }, // one stop: the title already names it
                )
            }
            _uiState.value = result.fold(
                onSuccess = { _uiState.value.copy(loading = false, error = false, board = it) },
                onFailure = {
                    android.util.Log.e("Horaires", "getStationBoard failed for $stationId", it)
                    _uiState.value.copy(loading = false, error = true)
                },
            )
        }
    }

    fun toggleFavorite(board: DirectionBoard) {
        viewModelScope.launch {
            val favId = favoriteIdsByBoard.value[board.favKey]
            if (favId != null) {
                favorites.remove(favId)
            } else {
                favorites.add(FavoritesRepository.fromBoard(stationId, _uiState.value.stationName, board))
            }
        }
    }

    companion object {
        fun factory(stationId: String, stationName: String, stopKey: String?) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HorairesApp
                StationDetailViewModel(
                    stationId = stationId,
                    stationName = stationName,
                    stopKey = stopKey,
                    transit = app.container.transitRepository,
                    favorites = app.container.favoritesRepository,
                    apiKeyConfigured = app.container.apiKeyConfigured,
                )
            }
        }
    }
}
