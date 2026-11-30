package town.pablo.horaires_transports.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import town.pablo.horaires_transports.data.remote.BulkDisruption
import town.pablo.horaires_transports.data.remote.DisruptionsBulkResponse
import town.pablo.horaires_transports.data.remote.NavitiaLine
import town.pablo.horaires_transports.data.remote.NavitiaService
import town.pablo.horaires_transports.data.remote.TrafficService
import town.pablo.horaires_transports.domain.Disruption
import town.pablo.horaires_transports.domain.DisruptionSeverity
import town.pablo.horaires_transports.domain.LineRef
import town.pablo.horaires_transports.domain.LineTraffic
import town.pablo.horaires_transports.domain.PARIS_ZONE
import town.pablo.horaires_transports.domain.TrafficGroup
import town.pablo.horaires_transports.domain.TrafficOverview
import town.pablo.horaires_transports.domain.TrafficStatus
import town.pablo.horaires_transports.domain.TransportMode
import town.pablo.horaires_transports.domain.defaultColorFor
import town.pablo.horaires_transports.domain.parseArgb
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Traffic state of the rail network (RER, Transilien, metro, tram), like the "Trafic" tab of
 * Bonjour RATP. The bulk disruption feed is large, so the last result is kept for a minute and
 * shared between the overview and the line screens.
 */
class TrafficRepository(
    private val navitia: NavitiaService,
    private val traffic: TrafficService,
) {
    private val mutex = Mutex()
    private var cached: TrafficOverview? = null

    /** Lines of each mode change a few times a year: fetched once per process. */
    private var lines: Map<TransportMode, List<NavitiaLine>>? = null

    suspend fun getOverview(force: Boolean = false): TrafficOverview = mutex.withLock {
        val now = LocalDateTime.now(ZoneId.of(PARIS_ZONE))
        cached?.takeIf { !force && Duration.between(it.fetchedAt, now) < CACHE_TTL }?.let { return it }
        coroutineScope {
            val bulk = async { traffic.disruptions() }
            val modeLines = lines ?: TRAFFIC_MODES.map { (mode, physical) ->
                async { mode to navitia.linesOfMode(physical).lines }
            }.awaitAll().toMap().also { lines = it }
            buildTrafficOverview(modeLines, bulk.await(), now).also { cached = it }
        }
    }

    companion object {
        private val CACHE_TTL: Duration = Duration.ofSeconds(60)

        /** Modes shown, in display order, with their Navitia physical mode. */
        val TRAFFIC_MODES = listOf(
            TransportMode.RER to "physical_mode:RapidTransit",
            TransportMode.TRANSILIEN to "physical_mode:LocalTrain",
            TransportMode.METRO to "physical_mode:Metro",
            TransportMode.TRAM to "physical_mode:Tramway",
        )
    }
}

/**
 * Joins the lines of each mode with the disruptions on them. A line's disruptions are those on the
 * line itself, on its stops and on its whole network; ended ones are dropped.
 */
internal fun buildTrafficOverview(
    modeLines: Map<TransportMode, List<NavitiaLine>>,
    bulk: DisruptionsBulkResponse,
    now: LocalDateTime,
): TrafficOverview {
    val disruptions = bulk.disruptions.mapNotNull { it.toDisruption() }.associateBy { it.id }
    // Per line: disruption id -> whether it impacts the line (or its network) as a whole.
    val idsByLine: Map<String, Map<String, Boolean>> = bulk.lines.groupBy { it.id }.mapValues { (_, entries) ->
        val objects = entries.flatMap { it.impactedObjects }
        objects.flatMap { it.disruptionIds }.distinct().associateWith { id ->
            objects.any { it.type != "stop_point" && id in it.disruptionIds }
        }
    }
    val groups = TrafficRepository.TRAFFIC_MODES.mapNotNull { (mode, _) ->
        val lines = modeLines[mode].orEmpty()
            .distinctBy { it.id }
            .sortedBy { lineSortKey(it.code) }
            .map { line ->
                val all = idsByLine[line.id].orEmpty()
                    .mapNotNull { (id, lineWide) -> disruptions[id]?.copy(stopsOnly = !lineWide) }
                    .filter { it.relevantPeriod(now) != null }
                val (current, upcoming) = all.partition { it.isActive(now) }
                LineTraffic(
                    lineId = line.id,
                    line = line.toLineRef(mode),
                    status = trafficStatus(current, upcoming),
                    current = current.sortedWith(
                        compareByDescending<Disruption> { it.lineStatus }.thenBy { it.relevantPeriod(now)!!.start },
                    ),
                    upcoming = upcoming.sortedBy { it.relevantPeriod(now)!!.start },
                )
            }
        if (lines.isEmpty()) null else TrafficGroup(mode, lines)
    }
    return TrafficOverview(groups, now)
}

/** Worst state among disruptions in progress; planned works show as works. */
internal fun trafficStatus(current: List<Disruption>, upcoming: List<Disruption>): TrafficStatus =
    maxOf(
        current.maxOfOrNull { it.lineStatus } ?: TrafficStatus.NORMAL,
        if (upcoming.any { it.isWorks }) TrafficStatus.WORKS else TrafficStatus.NORMAL,
    )

internal fun BulkDisruption.toDisruption(): Disruption? {
    if (id.isBlank()) return null
    val periods = applicationPeriods.mapNotNull { p ->
        val begin = parseNavitiaTime(p.begin) ?: return@mapNotNull null
        val end = parseNavitiaTime(p.end) ?: LocalDateTime.MAX
        if (end < begin) null else begin..end
    }.sortedBy { it.start }
    return Disruption(
        id = id,
        title = title.trim(),
        message = message,
        shortMessage = shortMessage?.trim()?.ifBlank { null },
        severity = when (severity.uppercase()) {
            "BLOQUANTE" -> DisruptionSeverity.BLOCKING
            "PERTURBEE" -> DisruptionSeverity.DISRUPTED
            else -> DisruptionSeverity.INFORMATION
        },
        isWorks = cause.equals("TRAVAUX", ignoreCase = true),
        periods = periods,
    )
}

private fun NavitiaLine.toLineRef(mode: TransportMode): LineRef {
    val color = parseArgb(color, defaultColorFor(mode))
    val displayCode = code.ifBlank { name }
    return LineRef(
        key = id,
        code = displayCode,
        name = name.ifBlank { displayCode },
        color = color,
        textColor = parseArgb(textColor, if (isLightColor(color)) 0xFF000000 else 0xFFFFFFFF),
        mode = mode,
    )
}

/** "3" < "3B" < "4" < "10"; "T3a" < "T3b" < "T4" < "T10"; letters alphabetically. */
internal fun lineSortKey(code: String): String {
    val m = Regex("""^([A-Za-z]*?)(\d+)(.*)$""").find(code) ?: return "1$code"
    val (prefix, number, suffix) = m.destructured
    return "0${prefix.uppercase()}|%04d|${suffix.lowercase()}".format(number.toInt())
}
