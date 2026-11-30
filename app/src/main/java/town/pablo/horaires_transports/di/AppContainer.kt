package town.pablo.horaires_transports.di

import android.content.Context
import androidx.room.Room
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import town.pablo.horaires_transports.BuildConfig
import town.pablo.horaires_transports.data.ApiKeyStore
import town.pablo.horaires_transports.data.FavoritesRepository
import town.pablo.horaires_transports.data.TrafficRepository
import town.pablo.horaires_transports.data.TransitRepository
import town.pablo.horaires_transports.data.local.AppDatabase
import town.pablo.horaires_transports.data.remote.ApiKeyInterceptor
import town.pablo.horaires_transports.data.remote.NavitiaService
import town.pablo.horaires_transports.data.remote.SiriService
import town.pablo.horaires_transports.data.remote.TrafficService
import town.pablo.horaires_transports.widget.FavoritesWidget
import java.util.concurrent.TimeUnit

/** Manual dependency container held by the [Application]. */
class AppContainer(private val appContext: Context) {

    /** The user's PRIM key, entered at first launch (see ui/setup). */
    val apiKeyStore = ApiKeyStore(appContext)

    val apiKeyConfigured: Boolean get() = apiKeyStore.current.isNotBlank()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(ApiKeyInterceptor { apiKeyStore.current })
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                redactHeader("apikey")
                // BODY in debug so status codes + error payloads (e.g. bad/again-missing key)
                // are visible in Logcat under the "okhttp.OkHttpClient" tag.
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                else HttpLoggingInterceptor.Level.NONE
            }
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val converterFactory = json.asConverterFactory("application/json".toMediaType())

    private val navitiaService: NavitiaService = Retrofit.Builder()
        .baseUrl(NavitiaService.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(converterFactory)
        .build()
        .create(NavitiaService::class.java)

    private val siriService: SiriService = Retrofit.Builder()
        .baseUrl(SiriService.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(converterFactory)
        .build()
        .create(SiriService::class.java)

    private val trafficService: TrafficService = Retrofit.Builder()
        .baseUrl(TrafficService.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(converterFactory)
        .build()
        .create(TrafficService::class.java)

    private val database: AppDatabase = Room.databaseBuilder(
        appContext.applicationContext,
        AppDatabase::class.java,
        "horaires.db",
    )
        .addMigrations(AppDatabase.MIGRATION_2_3)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    val transitRepository = TransitRepository(navitiaService, siriService)
    val trafficRepository = TrafficRepository(navitiaService, trafficService)
    val favoritesRepository = FavoritesRepository(
        dao = database.favoriteDao(),
        onFavoritesChanged = { refreshWidgets() },
    )

    /** Refresh every placed widget in the background (favourites or API key changed). */
    fun refreshWidgets() {
        FavoritesWidget.refreshAll(appContext.applicationContext)
    }
}
