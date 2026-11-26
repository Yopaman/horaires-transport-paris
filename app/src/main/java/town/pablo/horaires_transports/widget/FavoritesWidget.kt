package town.pablo.horaires_transports.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
 */
class FavoritesWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id)
        val snapshot = prefs.snapshot()
        val fresh = snapshot != null &&
            System.currentTimeMillis() - snapshot.fetchedAt < FRESH_SNAPSHOT_MILLIS
        // Initial load (or restart after the session died): fetch before the first composition so
        // the widget never shows only dashes. Skipped when a refresh has just written a snapshot.
        if (!fresh) storeSnapshot(context, id, loadSnapshot(context, previous = snapshot))

        provideContent {
            val state = currentState<Preferences>()
            GlanceTheme {
                WidgetContent(
                    snapshot = state.snapshot(),
                    loading = state[LOADING_KEY] == true,
                )
            }
        }
    }

    companion object {
        private val SNAPSHOT_KEY = stringPreferencesKey("snapshot")
        private val LOADING_KEY = booleanPreferencesKey("loading")
        private const val FRESH_SNAPSHOT_MILLIS = 60_000L
        private val json = Json { ignoreUnknownKeys = true }

        private fun Preferences.snapshot(): WidgetSnapshot? =
            this[SNAPSHOT_KEY]?.let { runCatching { json.decodeFromString<WidgetSnapshot>(it) }.getOrNull() }

        /** Fetch fresh departures for one widget instance and redraw it. */
        suspend fun refresh(context: Context, id: GlanceId) {
            updateAppWidgetState(context, id) { it[LOADING_KEY] = true }
            FavoritesWidget().update(context, id)
            val previous = getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id).snapshot()
            storeSnapshot(context, id, loadSnapshot(context, previous))
            FavoritesWidget().update(context, id)
        }

        /** Refresh every placed instance (e.g. after favourites changed). */
        suspend fun refreshAll(context: Context) {
            GlanceAppWidgetManager(context).getGlanceIds(FavoritesWidget::class.java)
                .forEach { refresh(context, it) }
        }

        private suspend fun storeSnapshot(context: Context, id: GlanceId, snapshot: WidgetSnapshot) {
            updateAppWidgetState(context, id) {
                it[SNAPSHOT_KEY] = json.encodeToString(snapshot)
                it[LOADING_KEY] = false
            }
        }

        /**
         * Build the widget content from favourites + live boards. A station whose fetch fails keeps
         * its previous departures rather than falling back to dashes.
         */
        private suspend fun loadSnapshot(context: Context, previous: WidgetSnapshot?): WidgetSnapshot {
            val container = context.appContainer
            val favLines = runCatching { container.favoritesRepository.getAll() }
                .onFailure { Log.e("Horaires", "widget: loading favourites failed", it) }
                .getOrDefault(emptyList())
            val previousLines = previous?.stations.orEmpty()
                .flatMap { st -> st.lines.map { "${st.id}|${it.code}|${it.direction}" to it } }
                .toMap()

            val stations = coroutineScope {
                favLines.groupBy { it.stationId }.map { (stationId, lines) ->
                    async {
                        val boards = if (container.apiKeyConfigured) {
                            runCatching { container.transitRepository.getWidgetBoard(stationId) }
                                .onFailure { Log.e("Horaires", "widget: getWidgetBoard failed for $stationId", it) }
                                .getOrNull()
                                ?.associateBy { FavoritesRepository.keyOf(it.line.key, it.direction) }
                        } else emptyMap()

                        WidgetStation(
                            id = stationId,
                            name = lines.first().stationName,
                            lines = lines.map { fav ->
                                val departures = if (boards != null) {
                                    boards[FavoritesRepository.keyOf(fav.lineKey, fav.direction)]
                                        ?.upcoming?.take(3)
                                        ?.map { WidgetDeparture(it.waitMinutes, it.destination) }
                                        ?: emptyList()
                                } else {
                                    previousLines["$stationId|${fav.lineCode}|${fav.direction}"]?.departures
                                        ?: emptyList()
                                }
                                WidgetLine(
                                    code = fav.lineCode,
                                    color = fav.lineColor,
                                    textColor = fav.lineTextColor,
                                    direction = fav.direction,
                                    departures = departures,
                                )
                            },
                        )
                    }
                }.awaitAll()
            }
            return WidgetSnapshot(
                stations = stations,
                updatedAt = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                fetchedAt = System.currentTimeMillis(),
            )
        }
    }
}

/** Fetches fresh data for the tapped widget, then redraws it. */
class RefreshFavoritesWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        FavoritesWidget.refresh(context, glanceId)
    }
}

@Serializable
data class WidgetSnapshot(val stations: List<WidgetStation>, val updatedAt: String, val fetchedAt: Long)

@Serializable
data class WidgetStation(val id: String, val name: String, val lines: List<WidgetLine>)
@Serializable
data class WidgetLine(
    val code: String,
    val color: Long,
    val textColor: Long,
    val direction: String,
    val departures: List<WidgetDeparture>,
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
            .background(GlanceTheme.colors.background)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "Favoris — ${snapshot?.updatedAt ?: "…"}",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = if (loading) "↻ …" else "↻ Actualiser",
                style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier
                    .cornerRadius(8.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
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

@Composable
private fun StationBlock(station: WidgetStation) {
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(actionStartActivity(openStationIntentHolder(station))),
    ) {
        Text(
            text = station.name,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold),
        )
        station.lines.forEach { WidgetLineRow(it) }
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
        if (mixed) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                line.departures.forEach { dep ->
                    Text(
                        text = "${if (dep.waitMinutes <= 0) "0" else dep.waitMinutes} min → ${dep.destination ?: line.direction}",
                        style = TextStyle(color = GlanceTheme.colors.onSurface),
                        maxLines = 1,
                    )
                }
            }
        } else {
            val waits = line.departures.joinToString(" · ") { if (it.waitMinutes <= 0) "0" else it.waitMinutes.toString() }
            Text(
                text = if (waits.isBlank()) "—" else "$waits min",
                style = TextStyle(color = GlanceTheme.colors.onSurface),
                modifier = GlanceModifier.defaultWeight(),
            )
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
