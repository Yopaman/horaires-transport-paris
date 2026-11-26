package town.pablo.horaires_transports.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's IDFM PRIM API key, entered in the app and kept in private SharedPreferences. */
class ApiKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _key = MutableStateFlow(prefs.getString(KEY_API_KEY, null).orEmpty())
    val key: StateFlow<String> = _key.asStateFlow()

    val current: String get() = _key.value

    fun save(key: String) {
        val trimmed = key.trim()
        prefs.edit().putString(KEY_API_KEY, trimmed).apply()
        _key.value = trimmed
    }

    private companion object {
        const val PREFS_NAME = "settings"
        const val KEY_API_KEY = "prim_api_key"
    }
}
