package town.pablo.horaires_transports.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import town.pablo.horaires_transports.HorairesApp
import town.pablo.horaires_transports.data.TransitRepository
import town.pablo.horaires_transports.domain.Station

data class SearchUiState(
    val query: String = "",
    val results: List<Station> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val searched: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(private val repository: TransitRepository) : ViewModel() {

    private val query = MutableStateFlow("")

    val uiState: StateFlow<SearchUiState> = query
        .debounce(300)
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { q ->
            when {
                q.length < 2 -> flowOf(SearchUiState(query = q, searched = false))
                else -> flow {
                    emit(SearchUiState(query = q, loading = true))
                    val result = runCatching { repository.searchStations(q) }
                    result.exceptionOrNull()?.let {
                        android.util.Log.e("Horaires", "search failed for '$q'", it)
                    }
                    emit(
                        result.fold(
                            onSuccess = { SearchUiState(query = q, results = it, searched = true) },
                            onFailure = { SearchUiState(query = q, error = true, searched = true) },
                        )
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(value: String) {
        query.value = value
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HorairesApp
                SearchViewModel(app.container.transitRepository)
            }
        }
    }
}
