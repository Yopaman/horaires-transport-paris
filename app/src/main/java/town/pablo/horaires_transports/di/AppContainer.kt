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
import town.pablo.horaires_transports.data.FavoritesRepository
import town.pablo.horaires_transports.data.TransitRepository
import town.pablo.horaires_transports.data.local.AppDatabase
import town.pablo.horaires_transports.data.remote.ApiKeyInterceptor
import town.pablo.horaires_transports.data.remote.NavitiaService
import town.pablo.horaires_transports.data.remote.SiriService
import town.pablo.horaires_transports.widget.FavoritesWidget
import androidx.glance.appwidget.updateAll
import java.util.concurrent.TimeUnit

/** Manual dependency container held by the [Application]. */
class AppContainer(private val appContext: Context) {

    val apiKeyConfigured: Boolean = BuildConfig.PRIM_API_KEY.isNotBlank()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(ApiKeyInterceptor(BuildConfig.PRIM_API_KEY))
        .addInterceptor(
            HttpLoggingInterceptor().apply {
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

    private val database: AppDatabase = Room.databaseBuilder(
        appContext.applicationContext,
        AppDatabase::class.java,
        "horaires.db",
    ).fallbackToDestructiveMigration(dropAllTables = true).build()

    val transitRepository = TransitRepository(navitiaService, siriService)
    val favoritesRepository = FavoritesRepository(
        dao = database.favoriteDao(),
        onFavoritesChanged = { FavoritesWidget().updateAll(appContext.applicationContext) },
    )
}
