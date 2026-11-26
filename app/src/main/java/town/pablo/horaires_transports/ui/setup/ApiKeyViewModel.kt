package town.pablo.horaires_transports.ui.setup

import android.util.Log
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
import town.pablo.horaires_transports.data.ApiKeyCheck
import town.pablo.horaires_transports.di.AppContainer

enum class ApiKeyError { Invalid }

data class ApiKeyUiState(
    val input: String = "",
    val checking: Boolean = false,
    val error: ApiKeyError? = null,
    /** True once a key has been saved; the screen then navigates away. */
    val saved: Boolean = false,
)

class ApiKeyViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ApiKeyUiState(input = container.apiKeyStore.current))
    val uiState: StateFlow<ApiKeyUiState> = _uiState.asStateFlow()

    fun onInputChange(value: String) {
        _uiState.update { it.copy(input = value, error = null) }
    }

    fun save() {
        val key = _uiState.value.input.trim()
        if (key.isEmpty() || _uiState.value.checking) return
        _uiState.update { it.copy(checking = true, error = null) }
        viewModelScope.launch {
            val check = container.transitRepository.checkApiKey(key)
            check.exceptionOrNull()?.let {
                // Offline / server error: can't tell, so accept the key rather than block setup.
                Log.e("Horaires", "API key check failed, saving key unverified", it)
            }
            if (check.getOrNull() == ApiKeyCheck.Invalid) {
                _uiState.update { it.copy(checking = false, error = ApiKeyError.Invalid) }
            } else {
                container.apiKeyStore.save(key)
                container.refreshWidgets()
                _uiState.update { it.copy(checking = false, saved = true) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HorairesApp
                ApiKeyViewModel(app.container)
            }
        }
    }
}
