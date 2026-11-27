package town.pablo.horaires_transports.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.Station
import town.pablo.horaires_transports.domain.TransportMode
import town.pablo.horaires_transports.ui.components.EmptyState
import town.pablo.horaires_transports.ui.components.LoadingState
import town.pablo.horaires_transports.ui.components.ModeChip
import town.pablo.horaires_transports.ui.components.ShapedIcon
import town.pablo.horaires_transports.ui.components.accentContainer
import town.pablo.horaires_transports.ui.components.cardColor
import town.pablo.horaires_transports.ui.components.icon

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenStation: (id: String, name: String, stopKey: String?) -> Unit,
    viewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    // Local text state is the field's source of truth so keystrokes register immediately;
    // the ViewModel's debounced flow only drives the results below.
    var text by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.search_action)) },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Pill-shaped filled search field, no underline (expressive search style).
            TextField(
                value = text,
                onValueChange = {
                    text = it
                    viewModel.onQueryChange(it)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(focusRequester),
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                text = ""
                                viewModel.onQueryChange("")
                            },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.clear))
                        }
                    }
                },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )

            when {
                state.loading -> LoadingState()
                state.error -> EmptyState(
                    icon = Icons.Default.CloudOff,
                    title = stringResource(R.string.generic_error),
                    isError = true,
                )
                state.searched && state.results.isEmpty() -> EmptyState(
                    icon = Icons.Default.SearchOff,
                    title = stringResource(R.string.search_no_results),
                )
                state.results.isEmpty() -> EmptyState(
                    icon = Icons.Default.Search,
                    title = stringResource(R.string.search_empty),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    // A station and one of its stops share the stop_area id: key on both.
                    itemsIndexed(
                        state.results,
                        key = { _, it -> "${it.id}|${it.stopKey.orEmpty()}" },
                    ) { index, station ->
                        StationResult(
                            station = station,
                            index = index,
                            count = state.results.size,
                            onClick = { onOpenStation(station.id, station.name, station.stopKey) },
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
}

/** One result, as a segment of the grouped result list. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StationResult(station: Station, index: Int, count: Int, onClick: () -> Unit) {
    val mainMode = station.modes.firstOrNull() ?: TransportMode.BUS
    val (accent, onAccent) = accentContainer(mainMode.ordinal)
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = cardColor()),
        leadingContent = {
            ShapedIcon(
                // A single stop gets a signpost; a station its main mode.
                icon = if (station.stopKey != null) Icons.Filled.Signpost else mainMode.icon(),
                containerColor = accent,
                contentColor = onAccent,
                size = 40.dp,
            )
        },
        overlineContent = station.stopKey?.let { { Text(stringResource(R.string.search_stop_overline)) } },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                station.city?.let { Text(it) }
                if (station.modes.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        station.modes.forEach { ModeChip(it) }
                    }
                }
            }
        },
    ) {
        Text(station.name, fontWeight = FontWeight.SemiBold)
    }
}
