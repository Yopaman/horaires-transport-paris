package town.pablo.horaires_transports.ui.traffic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.Disruption
import town.pablo.horaires_transports.domain.LineTraffic
import town.pablo.horaires_transports.domain.TrafficStatus
import town.pablo.horaires_transports.ui.components.LineBadge
import town.pablo.horaires_transports.ui.components.cardColor
import town.pablo.horaires_transports.ui.components.segmentColor

private val isDark: Boolean @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Green / orange / red traffic colours, readable in both themes. */
@Composable
fun TrafficStatus.color(): Color = when (this) {
    TrafficStatus.NORMAL, TrafficStatus.WORKS -> if (isDark) Color(0xFF6DD58C) else Color(0xFF1B873F)
    TrafficStatus.DISRUPTED -> if (isDark) Color(0xFFFFB960) else Color(0xFFE8710A)
    TrafficStatus.BLOCKED -> MaterialTheme.colorScheme.error
}

/** Content colour drawn on [color]. */
@Composable
fun TrafficStatus.onColor(): Color = when (this) {
    TrafficStatus.BLOCKED -> MaterialTheme.colorScheme.onError
    else -> if (isDark) Color(0xFF1B1B1F) else Color.White
}

fun TrafficStatus.icon(): ImageVector = when (this) {
    TrafficStatus.NORMAL -> Icons.Filled.CheckCircle
    TrafficStatus.WORKS -> Icons.Filled.Construction
    TrafficStatus.DISRUPTED -> Icons.Filled.PriorityHigh
    TrafficStatus.BLOCKED -> Icons.Filled.Block
}

@Composable
fun TrafficStatus.label(): String = stringResource(
    when (this) {
        TrafficStatus.NORMAL -> R.string.traffic_status_normal
        TrafficStatus.WORKS -> R.string.traffic_status_works
        TrafficStatus.DISRUPTED -> R.string.traffic_status_disrupted
        TrafficStatus.BLOCKED -> R.string.traffic_status_blocked
    }
)

fun Disruption.icon(): ImageVector =
    if (lineStatus == TrafficStatus.NORMAL) Icons.Filled.Info else lineStatus.icon()

/**
 * A line as on the Bonjour RATP traffic board: its badge in a tile outlined with the traffic
 * colour, plus a corner marker for disruptions ("!", interrupted) or planned works.
 */
@Composable
fun LineTrafficTile(traffic: LineTraffic, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val status = traffic.status
    val description = stringResource(R.string.traffic_line_cd, traffic.line.code, status.label())
    Box(modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            color = segmentColor(),
            border = BorderStroke(2.5.dp, status.color()),
            modifier = Modifier.size(TileSize),
        ) {
            Box(contentAlignment = Alignment.Center) { LineBadge(traffic.line) }
        }
        if (status != TrafficStatus.NORMAL) {
            StatusMarker(
                status = status,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp),
            )
        }
    }
}

/** Small round marker overlapping a tile's corner. */
@Composable
private fun StatusMarker(status: TrafficStatus, modifier: Modifier = Modifier) {
    val works = status == TrafficStatus.WORKS
    val container = if (works) cardColor() else status.color()
    Box(
        modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(container)
            .border(2.dp, cardColor(), CircleShape)
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            status.icon(),
            contentDescription = null,
            tint = if (works) MaterialTheme.colorScheme.onSurfaceVariant else status.onColor(),
        )
    }
}

val TileSize = 60.dp
