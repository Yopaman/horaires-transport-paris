package town.pablo.horaires_transports.ui.traffic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.TrafficGroup
import town.pablo.horaires_transports.domain.TrafficStatus
import town.pablo.horaires_transports.ui.components.EmptyState
import town.pablo.horaires_transports.ui.components.LoadingState
import town.pablo.horaires_transports.ui.components.ShapedIcon
import town.pablo.horaires_transports.ui.components.accentContainer
import town.pablo.horaires_transports.ui.components.cardColor
import town.pablo.horaires_transports.ui.components.icon
import town.pablo.horaires_transports.ui.components.label
import town.pablo.horaires_transports.ui.format.hhmm

/** "Trafic" tab: every RER, Transilien, metro and tram line with its traffic state. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrafficScreen(
    onOpenLine: (lineId: String) -> Unit,
    onSettings: () -> Unit,
    viewModel: TrafficViewModel = viewModel(factory = TrafficViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pullState = rememberPullToRefreshState()
    val overview = state.overview

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.traffic_title)) },
                subtitle = {
                    Text(
                        overview?.let { stringResource(R.string.updated_at, it.fetchedAt.hhmm()) }
                            ?: stringResource(R.string.traffic_subtitle)
                    )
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
            isRefreshing = state.loading && overview != null,
            onRefresh = viewModel::refresh,
            state = pullState,
            modifier = Modifier.fillMaxSize().padding(padding),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = state.loading && overview != null,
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
                overview != null -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(overview.groups, key = { it.mode.name }) { group ->
                        ModeCard(group, accentIndex = overview.groups.indexOf(group), onOpenLine = onOpenLine)
                    }
                    item(key = "legend") { Legend() }
                }
                state.loading -> LoadingState()
                else -> EmptyState(
                    icon = Icons.Default.CloudOff,
                    title = stringResource(R.string.traffic_error),
                    isError = true,
                    action = {
                        Button(onClick = viewModel::refresh, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.retry))
                        }
                    },
                )
            }
        }
    }
}

/** One mode (RER, Métro…): header and its lines as a grid of tiles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeCard(group: TrafficGroup, accentIndex: Int, onOpenLine: (String) -> Unit) {
    val (accent, onAccent) = accentContainer(accentIndex)
    val affected = group.lines.count { it.status >= TrafficStatus.DISRUPTED }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = cardColor(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShapedIcon(group.mode.icon(), containerColor = accent, contentColor = onAccent, size = 40.dp)
                Text(
                    group.mode.label(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (affected > 0) {
                    Text(
                        pluralStringResource(R.plurals.traffic_affected_count, affected, affected),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TrafficStatus.DISRUPTED.color(),
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                group.lines.forEach { line ->
                    LineTrafficTile(line, onClick = { onOpenLine(line.lineId) })
                }
            }
        }
    }
}

/** What the tile colours and markers mean. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TrafficStatus.entries.forEach { status ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    status.icon(),
                    contentDescription = null,
                    tint = if (status == TrafficStatus.WORKS) MaterialTheme.colorScheme.onSurfaceVariant else status.color(),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    status.label(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
