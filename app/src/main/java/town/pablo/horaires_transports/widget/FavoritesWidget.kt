package town.pablo.horaires_transports.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import town.pablo.horaires_transports.MainActivity
import town.pablo.horaires_transports.appContainer
import town.pablo.horaires_transports.data.FavoritesRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Home-screen widget listing favourited lines per station. Never refreshes on a timer: data is
 * fetched when the widget is (re)started with no recent snapshot, when favourites change, and on
 * the ↻ button.
 *
 * The fetched snapshot is kept in the widget's Glance state (not in local variables of
 * [provideGlance]): while a Glance session is alive, `update()` only recomposes and never re-runs
 * [provideGlance], so data captured there would never be refreshed.
 *
 * Fetching always happens in [WidgetRefreshWorker], never in the ↻ click's broadcast receiver:
 * battery optimisation often blocks network for background receivers, while a WorkManager job
 * with a network constraint gets it. One worker run serves every widget instance.
 */
class FavoritesWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id)
        val snapshot = prefs.snapshot()
        val fresh = snapshot != null &&
            System.currentTimeMillis() - snapshot.fetchedAt < FRESH_SNAPSHOT_MILLIS
        // Initial load (or restart after the session died): ask for data unless a refresh just
        // wrote some or is already running.
        if (!fresh && !prefs.isLoading()) {
            updateAppWidgetState(context, id) { it[LOADING_SINCE_KEY] = System.currentTimeMillis() }
            WidgetRefreshWorker.enqueue(context)
        }

        provideContent {
            val state = currentState<Preferences>()
            GlanceTheme {
                WidgetContent(snapshot = state.snapshot(), loading = state.isLoading())
            }
        }
    }

    companion object {
        private val SNAPSHOT_KEY = stringPreferencesKey("snapshot")
        private val LOADING_SINCE_KEY = longPreferencesKey("loading_since")
        private const val FRESH_SNAPSHOT_MILLIS = 60_000L

        /** A refresh older than this is assumed dead (process killed) and no longer shown. */
        private const val LOADING_TIMEOUT_MILLIS = 2 * 60_000L
        private val json = Json { ignoreUnknownKeys = true }

        private fun Preferences.snapshot(): WidgetSnapshot? =
            this[SNAPSHOT_KEY]?.let { runCatching { json.decodeFromString<WidgetSnapshot>(it) }.getOrNull() }

        private fun Preferences.isLoading(): Boolean =
            this[LOADING_SINCE_KEY]?.let { System.currentTimeMillis() - it < LOADING_TIMEOUT_MILLIS } == true

        /** ↻ tapped: show the loading state right away, then fetch in the background. */
        suspend fun requestRefresh(context: Context, id: GlanceId) {
            updateAppWidgetState(context, id) { it[LOADING_SINCE_KEY] = System.currentTimeMillis() }
            FavoritesWidget().update(context, id)
            WidgetRefreshWorker.enqueue(context)
        }

        /** Refresh every placed instance (favourites or API key changed). */
        fun refreshAll(context: Context) {
            WidgetRefreshWorker.enqueue(context)
        }

        /** Fetch once and write the result to every widget instance. Called by the worker. */
        internal suspend fun fetchAndStoreAll(context: Context) {
            val ids = GlanceAppWidgetManager(context).getGlanceIds(FavoritesWidget::class.java)
            if (ids.isEmpty()) return
            val previous = getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, ids.first())
                .snapshot()
            val encoded = json.encodeToString(loadSnapshot(context, previous))
            ids.forEach { id ->
                updateAppWidgetState(context, id) {
                    it[SNAPSHOT_KEY] = encoded
                    it.remove(LOADING_SINCE_KEY)
                }
                FavoritesWidget().update(context, id)
            }
        }

        /**
         * Build the widget content from favourites + live boards. Stations are fetched one after
         * the other to stay clear of PRIM rate limits. A station whose fetch fails keeps its
         * previous departures, flagged [WidgetStation.stale], and the error is reported in
         * [WidgetSnapshot.error] so a failure is visible instead of looking like a non-refresh.
         */
        private suspend fun loadSnapshot(context: Context, previous: WidgetSnapshot?): WidgetSnapshot {
            val container = context.appContainer
            val favLines = runCatching { container.favoritesRepository.getAll() }
                .onFailure { Log.e("Horaires", "widget: loading favourites failed", it) }
                .getOrDefault(emptyList())
            val previousLines = previous?.stations.orEmpty()
                .flatMap { st -> st.lines.map { "${st.id}|${it.code}|${it.direction}|${it.stopName}" to it } }
                .toMap()
            var error: String? = if (container.apiKeyConfigured) null else "clé API manquante"

            val stations = favLines.groupBy { it.stationId }.map { (stationId, lines) ->
                val boards = if (container.apiKeyConfigured) {
                    runCatching { container.transitRepository.getWidgetBoard(stationId) }
                        .onFailure {
                            Log.e("Horaires", "widget: getWidgetBoard failed for $stationId", it)
                            error = it.shortReason()
                        }
                        .getOrNull()
                        ?.let { FavoritesRepository.matchBoards(lines, it) }
                } else null

                WidgetStation(
                    id = stationId,
                    name = lines.first().stationName,
                    stale = boards == null,
                    lines = lines.map { fav ->
                        val departures = if (boards != null) {
                            boards[fav]
                                ?.upcoming?.take(3)
                                ?.map { WidgetDeparture(it.waitMinutes, it.destination) }
                                ?: emptyList()
                        } else {
                            previousLines["$stationId|${fav.lineCode}|${fav.direction}|${fav.stopName}"]?.departures
                                ?: emptyList()
                        }
                        WidgetLine(
                            code = fav.lineCode,
                            color = fav.lineColor,
                            textColor = fav.lineTextColor,
                            direction = fav.direction,
                            departures = departures,
                            stopName = fav.stopName,
                        )
                    },
                )
            }
            return WidgetSnapshot(
                stations = stations,
                updatedAt = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                fetchedAt = System.currentTimeMillis(),
                error = error,
            )
        }

        private fun Throwable.shortReason(): String = when (this) {
            is HttpException -> when (code()) {
                401, 403 -> "clé API refusée"
                429 -> "trop de requêtes"
                else -> "erreur HTTP ${code()}"
            }
            is IOException -> "hors ligne"
            else -> javaClass.simpleName
        }
    }
}

/** ↻ button: marks the widget as loading and hands the fetch to [WidgetRefreshWorker]. */
class RefreshFavoritesWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        FavoritesWidget.requestRefresh(context, glanceId)
    }
}

/** Fetches departures for all widget instances; waits for a network connection if needed. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        FavoritesWidget.fetchAndStoreAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "favorites-widget-refresh"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // REPLACE: a tap while a refresh is pending restarts it rather than queueing a second.
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

@Serializable
data class WidgetSnapshot(
    val stations: List<WidgetStation>,
    val updatedAt: String,
    val fetchedAt: Long,
    /** Short French reason when at least one station couldn't be refreshed. */
    val error: String? = null,
)

@Serializable
data class WidgetStation(
    val id: String,
    val name: String,
    val lines: List<WidgetLine>,
    /** True when this refresh failed and [lines] still hold the previous departures. */
    val stale: Boolean = false,
)
@Serializable
data class WidgetLine(
    val code: String,
    val color: Long,
    val textColor: Long,
    val direction: String,
    val departures: List<WidgetDeparture>,
    /** Bus stop, when the station has several (two 116 favourites at Val de Fontenay). */
    val stopName: String? = null,
)
@Serializable
data class WidgetDeparture(val waitMinutes: Long, val destination: String?)

private fun openStationIntent(context: Context, id: String, name: String): Intent =
    Intent(
        Intent.ACTION_VIEW,
        Uri.parse("horaires://station/${Uri.encode(id)}?name=${Uri.encode(name)}"),
        context,
        MainActivity::class.java,
    )

@Composable
private fun WidgetContent(snapshot: WidgetSnapshot?, loading: Boolean) {
    val stations = snapshot?.stations.orEmpty()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "Favoris — ${snapshot?.updatedAt ?: "…"}" + (snapshot?.error?.let { " · ⚠ $it" } ?: ""),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
            )
            // Pill-shaped tonal button (Material 3 Expressive).
            Text(
                text = if (loading) "↻ …" else "↻ Actualiser",
                style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier
                    .background(GlanceTheme.colors.primaryContainer)
                    .cornerRadius(50.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable(actionRunCallback<RefreshFavoritesWidget>()),
            )
        }
        Spacer(GlanceModifier.height(6.dp))

        if (snapshot == null) {
            Text(
                text = "Chargement…",
                style = TextStyle(color = GlanceTheme.colors.onSurface),
            )
        } else if (stations.isEmpty()) {
            Text(
                text = "Ajoutez des favoris dans l'application.",
                style = TextStyle(color = GlanceTheme.colors.onSurface),
            )
        } else {
            LazyColumn {
                items(stations, itemId = { it.id.hashCode().toLong() }) { station ->
                    StationBlock(station)
                }
            }
        }
    }
}

/** One station as its own rounded tonal card, so stations are clearly separated. */
@Composable
private fun StationBlock(station: WidgetStation) {
    // Outer padding = gap between cards (Glance lazy lists have no item spacing).
    androidx.glance.layout.Box(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 8.dp)) {
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(actionStartActivity(openStationIntentHolder(station))),
    ) {
        Text(
            text = if (station.stale) "${station.name} ⚠" else station.name,
            style = TextStyle(
                color = GlanceTheme.colors.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            ),
        )
        station.lines.forEach { WidgetLineRow(it) }
    }
    }
}

// Glance actions can't capture a Context in composition scope cleanly; build via LocalContext.
@Composable
private fun openStationIntentHolder(station: WidgetStation): Intent {
    val context = androidx.glance.LocalContext.current
    return openStationIntent(context, station.id, station.name)
}

@Composable
private fun WidgetLineRow(line: WidgetLine) {
    // Show per-passage destinations when a board mixes terminuses (e.g. Villiers vs Tournan).
    val mixed = line.departures.any { it.destination != null }
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(top = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Badge(line)
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (mixed) {
                line.departures.forEach { dep ->
                    Text(
                        text = "${if (dep.waitMinutes <= 0) "0" else dep.waitMinutes} min → ${dep.destination ?: line.direction}",
                        style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            } else {
                val waits = line.departures.joinToString(" · ") { if (it.waitMinutes <= 0) "0" else it.waitMinutes.toString() }
                Text(
                    text = if (waits.isBlank()) "—" else "$waits min",
                    style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontWeight = FontWeight.Bold),
                )
            }
            line.stopName?.let { stop ->
                Text(
                    text = stop,
                    style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 11.sp, fontWeight = FontWeight.Normal),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Badge(line: WidgetLine) {
    androidx.glance.layout.Box(
        modifier = GlanceModifier
            .background(ColorProvider(Color(line.color)))
            .cornerRadius(4.dp)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = line.code,
            style = TextStyle(color = ColorProvider(Color(line.textColor)), fontWeight = FontWeight.Bold),
        )
    }
}
