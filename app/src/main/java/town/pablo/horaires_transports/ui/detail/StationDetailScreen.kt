package town.pablo.horaires_transports.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.Departure
import town.pablo.horaires_transports.domain.DirectionBoard
import town.pablo.horaires_transports.domain.LineRef
import town.pablo.horaires_transports.ui.components.EmptyState
import town.pablo.horaires_transports.ui.components.LineBadge
import town.pablo.horaires_transports.ui.components.LoadingState
import town.pablo.horaires_transports.ui.components.SegmentGap
import town.pablo.horaires_transports.ui.components.WaitPill
import town.pablo.horaires_transports.ui.components.cardColor
import town.pablo.horaires_transports.ui.components.label
import town.pablo.horaires_transports.ui.components.segmentColor
import town.pablo.horaires_transports.ui.components.stopLabel
import town.pablo.horaires_transports.ui.components.withoutCity
import town.pablo.horaires_transports.ui.components.segmentShape
import town.pablo.horaires_transports.ui.format.hhmm

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pullState = rememberPullToRefreshState()
    val board = state.board

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(state.stationName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                subtitle = board?.let { { Text(stringResource(R.string.updated_at, it.fetchedAt.hhmm())) } },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && board != null,
            onRefresh = viewModel::refresh,
            state = pullState,
            modifier = Modifier.fillMaxSize().padding(padding),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = state.loading && board != null,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            when {
                state.loading && board == null -> LoadingState()
                state.error && board == null -> EmptyState(
                    icon = Icons.Default.CloudOff,
                    title = stringResource(if (!state.apiKeyConfigured) R.string.missing_key else R.string.generic_error),
                    isError = true,
                )
                board == null || board.directions.isEmpty() -> EmptyState(
                    icon = Icons.Default.EventBusy,
                    title = stringResource(R.string.no_departures),
                )
                else -> {
                    // One card per line, its directions as segments inside.
                    val lines = board.directions.groupBy { it.line.key }.values.toList()
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(lines, key = { it.first().line.key }) { directions ->
                            LineCard(
                                line = directions.first().line,
                                directions = directions,
                                stationName = state.stationName,
                                isFavorite = { it.favKey in favoriteIds },
                                onToggleFavorite = viewModel::toggleFavorite,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LineCard(
    line: LineRef,
    directions: List<DirectionBoard>,
    stationName: String,
    isFavorite: (DirectionBoard) -> Boolean,
    onToggleFavorite: (DirectionBoard) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = cardColor(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LineBadge(line)
                Text(
                    text = line.mode.label(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                directions.forEachIndexed { i, direction ->
                    DirectionSegment(
                        board = direction,
                        stationName = stationName,
                        index = i,
                        count = directions.size,
                        isFavorite = isFavorite(direction),
                        onToggleFavorite = { onToggleFavorite(direction) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun DirectionSegment(
    board: DirectionBoard,
    stationName: String,
    index: Int,
    count: Int,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    Surface(
        shape = segmentShape(index, count),
        color = segmentColor(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = board.direction.withoutCity().ifBlank { board.line.name },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    board.stopName?.let { stop ->
                        Text(
                            text = stringResource(R.string.stop_name, stopLabel(stop, stationName)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (board.firstOfDay != null || board.lastOfDay != null) {
                        Text(
                            text = stringResource(
                                R.string.first_last_summary,
                                board.firstOfDay?.hhmm() ?: "—",
                                board.lastOfDay?.hhmm() ?: "—",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconToggleButton(
                    checked = isFavorite,
                    onCheckedChange = { onToggleFavorite() },
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.remove_favorite else R.string.add_favorite,
                        ),
                    )
                }
            }

            Row(Modifier.padding(top = 10.dp, end = 12.dp)) {
                when {
                    board.upcoming.isEmpty() -> Text(
                        stringResource(R.string.no_departures),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Mixed terminuses (e.g. Villiers vs Tournan): one row per passage.
                    board.upcoming.any { it.destination != null } -> Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        board.upcoming.forEachIndexed { i, dep -> DepartureRow(dep, emphasized = i == 0) }
                    }
                    else -> FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        board.upcoming.forEachIndexed { i, dep -> DepartureTile(dep, emphasized = i == 0) }
                    }
                }
            }
        }
    }
}

/** A passage: wait time (the next one filled with the accent colour), clock time, first/last tag. */
@Composable
private fun DepartureTile(departure: Departure, emphasized: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        WaitPill(departure, emphasized = emphasized)
        Text(
            departure.time.hhmm(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ServiceTag(departure)
    }
}

/** One passage per line, with its own terminus — used when a board mixes destinations. */
@Composable
private fun DepartureRow(departure: Departure, emphasized: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WaitPill(departure, emphasized = emphasized)
        Text(
            departure.time.hhmm(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "→ ${departure.destination.orEmpty()}",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ServiceTag(departure)
    }
}

/** "Premier"/"Dernier" marker on the day's first or last passage. */
@Composable
private fun ServiceTag(departure: Departure) {
    val text = when {
        departure.isLastOfDay -> stringResource(R.string.last_of_day)
        departure.isFirstOfDay -> stringResource(R.string.first_of_day)
        else -> return
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
