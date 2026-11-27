package town.pablo.horaires_transports.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MediumFloatingActionButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.DirectionBoard
import town.pablo.horaires_transports.ui.components.EmptyState
import town.pablo.horaires_transports.ui.components.LineBadge
import town.pablo.horaires_transports.ui.components.LoadingState
import town.pablo.horaires_transports.ui.components.SegmentGap
import town.pablo.horaires_transports.ui.components.ShapedIcon
import town.pablo.horaires_transports.ui.components.WaitPill
import town.pablo.horaires_transports.ui.components.accentContainer
import town.pablo.horaires_transports.ui.components.cardColor
import town.pablo.horaires_transports.ui.components.segmentColor
import town.pablo.horaires_transports.ui.components.stopLabel
import town.pablo.horaires_transports.ui.components.withoutCity
import town.pablo.horaires_transports.ui.components.segmentShape

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onOpenStation: (id: String, name: String) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val refreshing = state.items.any { it.board is BoardState.Loading }
    val pullState = rememberPullToRefreshState()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                subtitle = { Text(stringResource(R.string.home_subtitle)) },
                actions = {
                    IconButton(onClick = viewModel::refresh, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                    IconButton(onClick = onSettings, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.api_key_title))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            MediumFloatingActionButton(onClick = onSearch) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = stringResource(R.string.search_action),
                    modifier = Modifier.size(FloatingActionButtonDefaults.MediumIconSize),
                )
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = viewModel::refresh,
            state = pullState,
            modifier = Modifier.fillMaxSize().padding(padding),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            when {
                !state.apiKeyConfigured -> EmptyState(
                    icon = Icons.Default.Key,
                    title = stringResource(R.string.missing_key),
                    isError = true,
                    action = {
                        Button(onClick = onSettings, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.api_key_title))
                        }
                    },
                )
                state.loading -> LoadingState()
                state.items.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.StarOutline,
                    title = stringResource(R.string.home_empty_title),
                    message = stringResource(R.string.home_empty_subtitle),
                    action = {
                        Button(onClick = onSearch, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.search_action))
                        }
                    },
                )
                else -> LazyColumn(
                    state = listState,
                    // Bottom padding keeps the last card clear of the FAB.
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(state.items, key = { _, it -> it.stationId }) { index, item ->
                        StationCard(
                            item = item,
                            accentIndex = index,
                            onClick = { onOpenStation(item.stationId, item.stationName) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One favourite station: a tonal, extra-large-rounded card standing out from the page, with a
 * coloured station icon and its favourite lines as a segmented group inside.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StationCard(item: HomeItem, accentIndex: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (accent, onAccent) = accentContainer(accentIndex)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = cardColor(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.padding(start = 4.dp, top = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShapedIcon(Icons.Default.Place, containerColor = accent, contentColor = onAccent)
                Text(
                    item.stationName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (val board = item.board) {
                is BoardState.Loading -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { LoadingIndicator(Modifier.size(40.dp)) }
                is BoardState.Error -> InfoSegment(
                    icon = Icons.Default.CloudOff,
                    text = stringResource(R.string.generic_error),
                    isError = true,
                )
                is BoardState.Ready -> if (board.directions.isEmpty()) {
                    InfoSegment(icon = null, text = stringResource(R.string.no_departures))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                        board.directions.forEachIndexed { i, direction ->
                            DirectionSegment(direction, item.stationName, index = i, count = board.directions.size)
                        }
                    }
                }
            }
        }
    }
}

/** One favourite line+direction, as a segment of its station card. */
@Composable
private fun DirectionSegment(board: DirectionBoard, stationName: String, index: Int, count: Int) {
    Surface(
        shape = segmentShape(index, count),
        color = segmentColor(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LineBadge(board.line)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = board.direction.withoutCity().ifBlank { board.line.name },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                board.stopName?.let { stop ->
                    Text(
                        text = stringResource(R.string.stop_name, stopLabel(stop, stationName)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                NextDepartures(board)
            }
        }
    }
}

/**
 * The next passages as pills, the first one highlighted: at least the next two are always shown
 * when there are two. When the passages go to different terminuses, one row per passage with its
 * destination.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextDepartures(board: DirectionBoard) {
    val upcoming = board.upcoming
    when {
        upcoming.isEmpty() -> Text(
            stringResource(R.string.no_departures),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        upcoming.any { it.destination != null } -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            upcoming.take(MIXED_ROWS).forEachIndexed { i, dep ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WaitPill(dep, emphasized = i == 0)
                    Text(
                        "→ ${dep.destination ?: board.direction.withoutCity()}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        else -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            upcoming.forEachIndexed { i, dep -> WaitPill(dep, emphasized = i == 0) }
        }
    }
}

/** Passages shown when a board mixes terminuses (one row each). */
private const val MIXED_ROWS = 2

@Composable
private fun InfoSegment(icon: ImageVector?, text: String, isError: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = segmentShape(0, 1),
        color = if (isError) c.errorContainer else segmentColor(),
        contentColor = if (isError) c.onErrorContainer else c.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
