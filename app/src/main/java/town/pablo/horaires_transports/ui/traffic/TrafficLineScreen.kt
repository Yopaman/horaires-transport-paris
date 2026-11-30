package town.pablo.horaires_transports.ui.traffic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import town.pablo.horaires_transports.R
import town.pablo.horaires_transports.domain.Disruption
import town.pablo.horaires_transports.domain.LineTraffic
import town.pablo.horaires_transports.domain.TrafficStatus
import town.pablo.horaires_transports.ui.components.EmptyState
import town.pablo.horaires_transports.ui.components.LineBadge
import town.pablo.horaires_transports.ui.components.LoadingState
import town.pablo.horaires_transports.ui.components.SegmentGap
import town.pablo.horaires_transports.ui.components.ShapedIcon
import town.pablo.horaires_transports.ui.components.cardColor
import town.pablo.horaires_transports.ui.components.label
import town.pablo.horaires_transports.ui.components.segmentColor
import town.pablo.horaires_transports.ui.components.segmentShape
import town.pablo.horaires_transports.ui.format.hhmm
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Traffic messages of one line: disruptions in progress, then planned ones. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrafficLineScreen(
    lineId: String,
    onBack: () -> Unit,
    viewModel: TrafficViewModel = viewModel(factory = TrafficViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val traffic = state.overview?.line(lineId)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = {
                    if (traffic != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LineBadge(traffic.line)
                            Text(
                                stringResource(R.string.traffic_line_title, traffic.line.mode.label(), traffic.line.code),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(stringResource(R.string.traffic_title))
                    }
                },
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
        val modifier = Modifier.fillMaxSize().padding(padding)
        when {
            traffic != null -> LineMessages(traffic, state.overview!!.fetchedAt, modifier)
            state.loading -> LoadingState(modifier)
            state.overview != null -> EmptyState(
                icon = Icons.Default.SearchOff,
                title = stringResource(R.string.traffic_line_unknown),
                modifier = modifier,
            )
            else -> EmptyState(
                icon = Icons.Default.CloudOff,
                title = stringResource(R.string.traffic_error),
                isError = true,
                modifier = modifier,
                action = {
                    Button(onClick = viewModel::refresh, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.retry))
                    }
                },
            )
        }
    }
}

@Composable
private fun LineMessages(traffic: LineTraffic, now: LocalDateTime, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        item(key = "status") { StatusCard(traffic) }
        disruptionSection(R.string.traffic_current, traffic.current, now, inProgress = true)
        disruptionSection(R.string.traffic_upcoming, traffic.upcoming, now, inProgress = false)
    }
}

/** Big status header: "Trafic perturbé" with its coloured shape. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusCard(traffic: LineTraffic) {
    val status = traffic.status
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = cardColor(),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ShapedIcon(
                status.icon(),
                containerColor = status.color(),
                contentColor = status.onColor(),
                size = 56.dp,
                shape = (if (status >= TrafficStatus.DISRUPTED) MaterialShapes.Clover4Leaf else MaterialShapes.Cookie9Sided).toShape(),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(status.label(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (traffic.current.isEmpty() && traffic.upcoming.isEmpty()) {
                    Text(
                        stringResource(R.string.traffic_no_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.disruptionSection(
    titleRes: Int,
    disruptions: List<Disruption>,
    now: LocalDateTime,
    inProgress: Boolean,
) {
    if (disruptions.isEmpty()) return
    item(key = "header-$titleRes") {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        )
    }
    itemsIndexed(disruptions, key = { _, it -> "$titleRes-${it.id}" }) { i, disruption ->
        DisruptionSegment(disruption, now, index = i, count = disruptions.size, inProgress)
    }
    item(key = "spacer-$titleRes") { Row(Modifier.padding(bottom = 16.dp)) {} }
}

/**
 * One message: icon, title, period, and its full text (tap to expand/collapse). Messages in
 * progress start expanded and carry the traffic colour; planned ones start collapsed, in neutral
 * colours with a works or clock icon, since they don't affect the line yet.
 */
@Composable
private fun DisruptionSegment(
    disruption: Disruption,
    now: LocalDateTime,
    index: Int,
    count: Int,
    inProgress: Boolean,
) {
    var expanded by rememberSaveable(disruption.id) { mutableStateOf(inProgress) }
    val status = disruption.lineStatus
    val colors = MaterialTheme.colorScheme
    val linkColor = colors.primary
    val body = remember(disruption.message, linkColor) {
        htmlToText(disruption.message, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)))
    }
    Surface(
        onClick = { expanded = !expanded },
        shape = segmentShape(index, count),
        color = segmentColor(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                val neutral = !inProgress || status == TrafficStatus.WORKS || status == TrafficStatus.NORMAL
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (neutral) colors.secondaryContainer else status.color(),
                    contentColor = if (neutral) colors.onSecondaryContainer else status.onColor(),
                ) {
                    val icon = when {
                        inProgress -> disruption.icon()
                        disruption.isWorks -> Icons.Default.Construction
                        else -> Icons.Default.Schedule
                    }
                    Icon(icon, contentDescription = if (inProgress) status.label() else null, modifier = Modifier.padding(6.dp).size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        disruption.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    periodLabel(disruption, now)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    disruption.shortMessage?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.show_less else R.string.show_more),
                    tint = colors.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = expanded && body.isNotEmpty()) {
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)

/** "Jusqu'à 03:00" for a disruption in progress, "À partir du lun. 14 déc. à 22:45" for a planned one. */
@Composable
private fun periodLabel(disruption: Disruption, now: LocalDateTime): String? {
    val period = disruption.relevantPeriod(now) ?: return null
    val today = now.toLocalDate()
    return if (now in period) {
        val end = period.endInclusive
        when {
            end.toLocalDate() > LocalDate.of(2100, 1, 1) -> stringResource(R.string.traffic_until_further)
            end.toLocalDate() == today -> stringResource(R.string.traffic_until_time, end.hhmm())
            else -> stringResource(R.string.traffic_until_date, end.format(DAY_FORMAT), end.hhmm())
        }
    } else {
        val start = period.start
        if (start.toLocalDate() == today) stringResource(R.string.traffic_from_time, start.hhmm())
        else stringResource(R.string.traffic_from_date, start.format(DAY_FORMAT), start.hhmm())
    }
}

/** PRIM messages are HTML paragraphs; render them with links and trim the trailing blank lines. */
private fun htmlToText(html: String, linkStyles: TextLinkStyles): AnnotatedString {
    val text = AnnotatedString.fromHtml(html.trim(), linkStyles)
    val start = text.text.indexOfFirst { !it.isWhitespace() }
    if (start < 0) return AnnotatedString("")
    val end = text.text.indexOfLast { !it.isWhitespace() } + 1
    return text.subSequence(start, end)
}
