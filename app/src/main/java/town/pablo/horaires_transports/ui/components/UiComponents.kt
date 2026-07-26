package town.pablo.horaires_transports.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import town.pablo.horaires_transports.domain.LineRef
import town.pablo.horaires_transports.domain.TransportMode

/** Coloured line badge, e.g. the "1", "A" or "T3a" chip. */
@Composable
fun LineBadge(line: LineRef, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(line.color))
            .defaultMinSize(minWidth = 30.dp, minHeight = 26.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = line.code,
            color = Color(line.textColor),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Small textual chip summarising a transport mode. */
@Composable
fun ModeChip(mode: TransportMode, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = mode.label(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
    }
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
