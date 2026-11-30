package town.pablo.horaires_transports.ui.traffic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import town.pablo.horaires_transports.HorairesApp
import town.pablo.horaires_transports.data.TrafficRepository
import town.pablo.horaires_transports.domain.TrafficOverview

data class TrafficUiState(
    val apiKeyConfigured: Boolean = true,
    val loading: Boolean = true,
    val error: Boolean = false,
    val overview: TrafficOverview? = null,
)

/** Traffic overview (all lines) and, with [lineId], one line's messages: both read the same cache. */
class TrafficViewModel(
    private val repository: TrafficRepository,
    private val apiKeyConfigured: Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrafficUiState(apiKeyConfigured = apiKeyConfigured))
    val uiState: StateFlow<TrafficUiState> = _uiState.asStateFlow()

    init {
        load(force = false)
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean) {
        if (!apiKeyConfigured) {
            _uiState.update { it.copy(loading = false, error = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            val result = runCatching { repository.getOverview(force) }
            result.exceptionOrNull()?.let { android.util.Log.e("Horaires", "traffic failed", it) }
            _uiState.update { state ->
                result.fold(
                    { state.copy(loading = false, error = false, overview = it) },
                    // Keep showing the last data on a failed refresh.
                    { state.copy(loading = false, error = true) },
                )
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HorairesApp
                TrafficViewModel(app.container.trafficRepository, app.container.apiKeyConfigured)
            }
        }
    }
}
