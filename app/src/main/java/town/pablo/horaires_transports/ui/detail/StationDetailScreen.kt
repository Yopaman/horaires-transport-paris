package town.pablo.horaires_transports.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.Departure
import town.pablo.horaires_transports.domain.DirectionBoard
import town.pablo.horaires_transports.ui.components.LineBadge
import town.pablo.horaires_transports.ui.format.hhmm

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationDetailScreen(
    stationId: String,
    stationName: String,
    stopKey: String?,
    onBack: () -> Unit,
    viewModel: StationDetailViewModel = viewModel(
        factory = StationDetailViewModel.factory(stationId, stationName, stopKey),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIdsByBoard.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.stationName, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val board = state.board
            when {
                state.loading && board == null -> Center { CircularProgressIndicator() }
                state.error && board == null -> Center {
                    Text(
                        text = stringResource(
                            if (!state.apiKeyConfigured) R.string.missing_key else R.string.generic_error
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                board == null || board.directions.isEmpty() -> Center { Text(stringResource(R.string.no_departures)) }
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        board.directions,
                        key = { index, it -> "$index|${it.favKey}" },
                    ) { _, item ->
                        DirectionCard(
                            board = item,
                            isFavorite = item.favKey in favoriteIds,
                            onToggleFavorite = { viewModel.toggleFavorite(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionCard(
    board: DirectionBoard,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineBadge(board.line)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = board.direction.ifBlank { board.line.name },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    board.stopName?.let { stop ->
                        Text(
                            text = stringResource(R.string.stop_name, stop),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val first = board.firstOfDay
                    val last = board.lastOfDay
                    if (first != null || last != null) {
                        Text(
                            text = stringResource(
                                R.string.first_last_summary,
                                first?.hhmm() ?: "—",
                                last?.hhmm() ?: "—",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.remove_favorite else R.string.add_favorite
                        ),
                        tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val hasDestinations = board.upcoming.any { it.destination != null }
            when {
                board.upcoming.isEmpty() -> Text(
                    stringResource(R.string.no_departures),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Mixed terminuses (e.g. Villiers vs Tournan): one row per passage so the
                // destination fits next to its time.
                hasDestinations -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    board.upcoming.forEach { DepartureRow(it) }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    board.upcoming.forEach { DepartureChip(it) }
                }
            }
        }
    }
}

@Composable
private fun DepartureChip(departure: Departure) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (departure.isRealtime) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary)
                )
            }
            Text(
                text = if (departure.waitMinutes <= 0) stringResource(R.string.now)
                else "${departure.waitMinutes} ${stringResource(R.string.minutes_short)}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
        Text(
            text = departure.time.hhmm(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (departure.isLastOfDay) Tag(stringResource(R.string.last_of_day), MaterialTheme.colorScheme.tertiary)
        if (departure.isFirstOfDay) Tag(stringResource(R.string.first_of_day), MaterialTheme.colorScheme.secondary)
    }
}

/** One passage per line, showing its own terminus — used when a board mixes destinations. */
@Composable
private fun DepartureRow(departure: Departure) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (departure.isRealtime) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }
        Text(
            text = if (departure.waitMinutes <= 0) stringResource(R.string.now)
            else "${departure.waitMinutes} ${stringResource(R.string.minutes_short)}",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
        Text(
            text = departure.time.hhmm(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        departure.destination?.let { dest ->
            Text(
                text = "→ $dest",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        if (departure.isLastOfDay) Tag(stringResource(R.string.last_of_day), MaterialTheme.colorScheme.tertiary)
        if (departure.isFirstOfDay) Tag(stringResource(R.string.first_of_day), MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Box(
        Modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Center(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }
}
