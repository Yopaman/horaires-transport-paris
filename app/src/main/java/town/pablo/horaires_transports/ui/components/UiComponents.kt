package town.pablo.horaires_transports.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsSubway
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.Departure
import town.pablo.horaires_transports.domain.LineRef
import town.pablo.horaires_transports.domain.TransportMode

/**
 * Coloured line badge ("1", "A", "T3a", "72"), shaped like IDFM signage so modes read at a glance:
 * metro in a circle, RER/train in a rounded square, tram and bus in a flatter rectangle.
 */
@Composable
fun LineBadge(line: LineRef, modifier: Modifier = Modifier) {
    val shape: Shape = when (line.mode) {
        TransportMode.METRO -> CircleShape
        TransportMode.RER, TransportMode.TRANSILIEN -> RoundedCornerShape(10.dp)
        else -> RoundedCornerShape(6.dp)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(line.color))
            .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = line.code,
            color = Color(line.textColor),
            fontWeight = FontWeight.Black,
            fontSize = if (line.code.length > 3) 13.sp else 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

fun TransportMode.icon(): ImageVector = when (this) {
    TransportMode.METRO -> Icons.Filled.DirectionsSubway
    TransportMode.RER, TransportMode.TRANSILIEN -> Icons.Filled.Train
    TransportMode.TRAM -> Icons.Filled.Tram
    TransportMode.BUS, TransportMode.OTHER -> Icons.Filled.DirectionsBus
    TransportMode.NIGHT_BUS -> Icons.Filled.NightsStay
}

fun TransportMode.label(): String = when (this) {
    TransportMode.METRO -> "Métro"
    TransportMode.RER -> "RER"
    TransportMode.TRANSILIEN -> "Transilien"
    TransportMode.TRAM -> "Tram"
    TransportMode.BUS -> "Bus"
    TransportMode.NIGHT_BUS -> "Noctilien"
    TransportMode.OTHER -> "Autre"
}

/** Small tonal chip naming a transport mode, with its icon. */
@Composable
fun ModeChip(mode: TransportMode, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(mode.icon(), contentDescription = null, modifier = Modifier.size(14.dp))
            Text(mode.label(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The three accent container pairs, cycled so neighbouring stations get different colours. */
@Composable
fun accentContainer(index: Int): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (index % 3) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        else -> c.tertiaryContainer to c.onTertiaryContainer
    }
}

/** An icon inside one of the expressive Material shapes (cookie, clover…). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShapedIcon(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    shape: Shape = MaterialShapes.Cookie9Sided.toShape(),
) {
    Box(
        modifier = modifier.size(size).clip(shape).background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(size * 0.5f))
    }
}

/**
 * Shape of item [index] of [count] in a segmented group: big outer corners, tight inner ones, so
 * the items read as one group made of separate parts (Material 3 Expressive lists).
 */
fun segmentShape(index: Int, count: Int, outer: Dp = 20.dp, inner: Dp = 6.dp): Shape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Gap between segments of a group. */
val SegmentGap: Dp = 3.dp

private val ColorScheme.isDark: Boolean get() = surface.luminance() < 0.5f

/** Container of a station/line card: a step above the page background in both themes. */
@Composable
fun cardColor(): Color = MaterialTheme.colorScheme.let { if (it.isDark) it.surfaceContainer else it.surfaceContainerHigh }

/**
 * Container of a segment inside a card: lighter than the card in dark mode, white in light mode —
 * never pure black, so rows read as raised parts of the card.
 */
@Composable
fun segmentColor(): Color =
    MaterialTheme.colorScheme.let { if (it.isDark) it.surfaceContainerHighest else it.surfaceContainerLowest }

/** "Champigny (Saint-Maur-des-Fossés)" -> "Champigny": the city suffix only adds noise on boards. */
fun String.withoutCity(): String = replace(Regex("""\s*\([^()]*\)\s*$"""), "").ifBlank { this }

/** "Val de Fontenay - Louison Bobet" at "Val de Fontenay" -> "Louison Bobet". */
fun stopLabel(stopName: String, stationName: String): String =
    stopName.removePrefix("$stationName - ").ifBlank { stopName }

/** "à l'approche" or "N min". */
@Composable
fun waitLabel(departure: Departure): String =
    if (departure.waitMinutes <= 0) stringResource(R.string.now)
    else "${departure.waitMinutes} ${stringResource(R.string.minutes_short)}"

/** Wait time in a pill; the [emphasized] one (next departure) is filled with the primary colour. */
@Composable
fun WaitPill(departure: Departure, emphasized: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (emphasized) colors.primary else colors.secondaryContainer,
        contentColor = if (emphasized) colors.onPrimary else colors.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (departure.isRealtime) RealtimeDot(if (emphasized) colors.onPrimary else colors.tertiary)
            Text(
                text = waitLabel(departure),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** Marks a realtime (vs. theoretical) time. */
@Composable
fun RealtimeDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(6.dp).clip(CircleShape).background(color))
}

/** Full-area expressive loading indicator. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator(Modifier.size(64.dp))
    }
}

/** Centred empty/error state: a shaped icon, a title, an optional message and action. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    isError: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShapedIcon(
            icon = icon,
            containerColor = if (isError) c.errorContainer else c.primaryContainer,
            contentColor = if (isError) c.onErrorContainer else c.onPrimaryContainer,
            size = 112.dp,
            shape = (if (isError) MaterialShapes.Clover4Leaf else MaterialShapes.Cookie9Sided).toShape(),
        )
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (!message.isNullOrBlank()) {
            Text(
                message,
                style = MaterialTheme.typography.bodyLarge,
                color = c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.invoke()
    }
}
