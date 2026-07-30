package town.pablo.horaires_transports.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.appwidget.updateAll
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
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Home-screen widget listing favourited lines per station. Refreshes only on button tap. */
class FavoritesWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = context.appContainer
        val favLines = runCatching { container.favoritesRepository.getAll() }.getOrDefault(emptyList())

        val stations: List<WidgetStation> = favLines.groupBy { it.stationId }.map { (stationId, lines) ->
            val boardsByKey = if (container.apiKeyConfigured) {
                runCatching { container.transitRepository.getWidgetBoard(stationId) }
                    .getOrDefault(emptyList())
                    .associateBy { FavoritesRepository.keyOf(it.line.key, it.direction) }
            } else emptyMap()

            WidgetStation(
                id = stationId,
                name = lines.first().stationName,
                lines = lines.map { fav ->
                    val board = boardsByKey[FavoritesRepository.keyOf(fav.lineKey, fav.direction)]
                    WidgetLine(
                        code = fav.lineCode,
                        color = fav.lineColor,
                        textColor = fav.lineTextColor,
                        direction = fav.direction,
                        departures = board?.upcoming?.take(3)
                            ?.map { WidgetDeparture(it.waitMinutes, it.destination) } ?: emptyList(),
                    )
                },
            )
        }
        val updatedAt = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))

        provideContent {
            GlanceTheme {
                WidgetContent(stations, updatedAt)
            }
        }
    }
}

/** Re-runs provideGlance for the tapped widget. */
class RefreshFavoritesWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        FavoritesWidget().updateAll(context)
    }
}

data class WidgetStation(val id: String, val name: String, val lines: List<WidgetLine>)
data class WidgetLine(
    val code: String,
    val color: Long,
    val textColor: Long,
    val direction: String,
    val departures: List<WidgetDeparture>,
)
data class WidgetDeparture(val waitMinutes: Long, val destination: String?)

private fun openStationIntent(context: Context, id: String, name: String): Intent =
    Intent(
        Intent.ACTION_VIEW,
        Uri.parse("horaires://station/${Uri.encode(id)}?name=${Uri.encode(name)}"),
        context,
        MainActivity::class.java,
    )

@Composable
private fun WidgetContent(stations: List<WidgetStation>, updatedAt: String) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.background)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "Favoris — $updatedAt",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = "↻ Actualiser",
                style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier
                    .cornerRadius(8.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clickable(actionRunCallback<RefreshFavoritesWidget>()),
            )
        }
        Spacer(GlanceModifier.height(6.dp))

        if (stations.isEmpty()) {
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
