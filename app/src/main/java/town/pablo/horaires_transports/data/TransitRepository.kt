package town.pablo.horaires_transports.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException
import town.pablo.horaires_transports.data.remote.DisplayInformations
import town.pablo.horaires_transports.data.remote.NavitiaDateTime
import town.pablo.horaires_transports.data.remote.NavitiaPlace
import town.pablo.horaires_transports.data.remote.NavitiaService
import town.pablo.horaires_transports.data.remote.NavitiaStopPointRef
import town.pablo.horaires_transports.data.remote.StopSchedulesResponse
import town.pablo.horaires_transports.data.remote.SiriResponse
import town.pablo.horaires_transports.data.remote.SiriService
import town.pablo.horaires_transports.data.remote.StopSchedule
import town.pablo.horaires_transports.domain.DirectionBoard
import town.pablo.horaires_transports.domain.Departure
import town.pablo.horaires_transports.domain.LineRef
import town.pablo.horaires_transports.domain.NAVITIA_DATETIME
import town.pablo.horaires_transports.domain.PARIS_ZONE
import town.pablo.horaires_transports.domain.Station
import town.pablo.horaires_transports.domain.StationBoard
import town.pablo.horaires_transports.domain.TransportMode
import town.pablo.horaires_transports.domain.defaultColorFor
import town.pablo.horaires_transports.domain.parseArgb
import town.pablo.horaires_transports.domain.stopKeyOf
import town.pablo.horaires_transports.domain.transportModeOf
import java.text.Normalizer
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class TransitRepository(
    private val navitia: NavitiaService,
    private val siri: SiriService,
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now(ZoneId.of(PARIS_ZONE)) },
) {

    /**
     * Stations (stop_areas) from `places`, plus individual stops found by `pt_objects` whose name
     * differs from their station's (e.g. "Gare de Lyon - Maison de la RATP"): `places` doesn't
     * index those. A stop hit opens its station filtered to that stop.
     */
    suspend fun searchStations(query: String): List<Station> = coroutineScope {
        val q = query.trim()
        if (q.isEmpty()) return@coroutineScope emptyList()
        val areas = async { navitia.places(query = q).places.mapNotNull { it.toStation() } }
        val stops = async {
            // Optional extra: a failure here must not break the main search.
            runCatching { navitia.stopPointObjects(query = q).ptObjects }.getOrDefault(emptyList())
                .mapNotNull { it.stopPoint?.toStopStation() }
        }
        mergeSearchResults(q, areas.await(), stops.await())
    }

    /**
     * Checks a candidate PRIM key with a tiny search. [ApiKeyCheck.Invalid] only on an explicit
     * auth refusal (401/403); any other error (offline, server down) is returned as a failure so
     * the caller can still accept the key.
     */
    suspend fun checkApiKey(key: String): Result<ApiKeyCheck> =
        runCatching { navitia.places(query = "Châtelet", count = 1, apiKey = key) }.fold(
            onSuccess = { Result.success(ApiKeyCheck.Valid) },
            onFailure = { e ->
                if (e is HttpException && (e.code() == 401 || e.code() == 403)) Result.success(ApiKeyCheck.Invalid)
                else Result.failure(e)
            },
        )

    /** Live board (realtime next passages) enriched with each direction's first/last of day. */
    suspend fun getStationBoard(stationId: String): StationBoard = coroutineScope {
        val now = clock()
        val liveAsync = async { liveSchedules(stationId, now) }
        val theoreticalAsync = async {
            allStopSchedules(
                stationId = stationId,
                from = serviceDayStart(now),
                duration = SERVICE_DAY_SECONDS,
                dataFreshness = "base_schedule",
                itemsPerSchedule = THEORETICAL_ITEMS,
            )
        }
        val live = liveAsync.await()
        val theoretical = theoreticalAsync.await()
        val siriByLine = fetchSiri(stationId, now.toLocalDateTime())
        buildStationBoard(
            stationId = stationId,
            now = now.toLocalDateTime(),
            live = live.stopSchedules,
            theoretical = theoretical.stopSchedules,
            terminusNames = live.terminus.associate { it.id to it.name },
            noteValues = live.notes.associate { it.id to it.value },
            siriByLine = siriByLine,
        )
    }

    private suspend fun liveSchedules(stationId: String, now: ZonedDateTime): StopSchedulesResponse =
        allStopSchedules(
            stationId = stationId,
            from = now,
            duration = LIVE_WINDOW_SECONDS,
            dataFreshness = "realtime",
            itemsPerSchedule = MAX_PER_DIRECTION + 4,
        )

    /**
     * All pages of a station's stop_schedules (merged). Navitia returns at most 100 per page and
     * big hubs have more (Gare de Lyon: 155) — reading only the first page hid lines like the 63.
     */
    private suspend fun allStopSchedules(
        stationId: String,
        from: ZonedDateTime,
        duration: Int,
        dataFreshness: String,
        itemsPerSchedule: Int,
    ): StopSchedulesResponse {
        suspend fun page(n: Int) = navitia.stopSchedules(
            stopAreaId = stationId,
            fromDatetime = from.toLocalDateTime().format(NAVITIA_DATETIME),
            duration = duration,
            dataFreshness = dataFreshness,
            itemsPerSchedule = itemsPerSchedule,
            count = SCHEDULES_COUNT,
            startPage = n,
        )
        val first = page(0)
        val total = first.pagination.totalResult
        val pageCount = if (total <= SCHEDULES_COUNT) 1 else minOf((total + SCHEDULES_COUNT - 1) / SCHEDULES_COUNT, MAX_PAGES)
        if (pageCount == 1) return first
        val rest = coroutineScope { (1 until pageCount).map { n -> async { page(n) } }.awaitAll() }
        val pages = listOf(first) + rest
        return StopSchedulesResponse(
            stopSchedules = pages.flatMap { it.stopSchedules },
            terminus = pages.flatMap { it.terminus }.distinctBy { it.id },
            notes = pages.flatMap { it.notes }.distinctBy { it.id },
            pagination = first.pagination,
        )
    }

    /**
     * Lightweight board for the widget: realtime passages only, skipping the heavy theoretical day
     * query (first/last aren't shown on the widget) so it stays fast and reliable to refresh.
     */
    suspend fun getWidgetBoard(stationId: String): List<DirectionBoard> {
        val now = clock()
        val live = liveSchedules(stationId, now)
        val siriByLine = fetchSiri(stationId, now.toLocalDateTime())
        return buildStationBoard(
            stationId = stationId,
            now = now.toLocalDateTime(),
            live = live.stopSchedules,
            theoretical = emptyList(),
            terminusNames = live.terminus.associate { it.id to it.name },
            noteValues = live.notes.associate { it.id to it.value },
            siriByLine = siriByLine,
        ).directions
    }

    /** SIRI realtime passages grouped by line C-code; empty if the feed is unavailable. */
    private suspend fun fetchSiri(stationId: String, now: LocalDateTime): Map<String, List<SiriDeparture>> =
        runCatching { siri.stopMonitoring(SiriService.monitoringRef(stationId)) }
            .map { parseSiri(it, now) }
            .getOrDefault(emptyMap())

    companion object {
        const val SERVICE_DAY_START_HOUR = 3
        const val LIVE_WINDOW_SECONDS = 2 * 60 * 60
        const val SERVICE_DAY_SECONDS = 24 * 60 * 60
        const val THEORETICAL_ITEMS = 400
        const val MAX_PER_DIRECTION = 4

        /** Route schedules per page (Navitia caps at 100; default is only 10). */
        const val SCHEDULES_COUNT = 100

        /** Safety cap on stop_schedules pages per station (the biggest hubs need 2). */
        const val MAX_PAGES = 5

        fun serviceDayStart(now: ZonedDateTime): ZonedDateTime {
            val date = if (now.hour < SERVICE_DAY_START_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate()
            return ZonedDateTime.of(date, LocalTime.of(SERVICE_DAY_START_HOUR, 0), now.zone)
        }
    }
}

/* -------------------- pure mapping (unit-testable, no Android deps) -------------------- */

/** A realtime passage parsed from the SIRI stop-monitoring feed. */
internal data class SiriDeparture(
    val lineCode: String,     // Navitia-style C-code, e.g. "C01145"
    val destination: String,  // headsign, e.g. "Nogent-le-Perreux <RER>"
    val time: LocalDateTime,  // in Europe/Paris local time
    val quayId: String? = null, // numeric quay ("21175") from MonitoringRef, null if not a quay
)

enum class ApiKeyCheck { Valid, Invalid }

/** Modes for which Navitia has no realtime data and we rely on SIRI instead. */
private val SIRI_MODES = setOf(TransportMode.BUS, TransportMode.NIGHT_BUS)

/**
 * Bus boards are split per physical stop (one stop_area can hold several distinct bus stops served
 * by the same line+direction, ~2 min apart, e.g. the 116 at Val de Fontenay); rail platforms of a
 * line+direction are merged.
 */
private fun StopSchedule.stopGroupKey(line: LineRef): String =
    if (line.mode in SIRI_MODES) stopPoint.stopPlaceKey() else ""

/**
 * The physical stop a quay belongs to: its IDFM monomodal stop place, else its normalised name.
 * Names alone are unreliable (the 63's quay at Gare de Lyon is named "Gare de Lyon" but belongs to
 * the "Gare de Lyon - Maison de la RATP" stop place).
 */
internal fun NavitiaStopPointRef.stopPlaceKey(): String =
    codes.firstOrNull { it.type == "netex_monomodal_stopplace" && it.value.isNotBlank() }?.value
        ?: "name:${stopKeyOf(name)}"

/** Display name of each stop place: its most specific (longest) quay name. */
private fun stopPlaceNames(schedules: List<StopSchedule>): Map<String, String> =
    schedules.map { it.stopPoint }
        .filter { it.name.isNotBlank() }
        .groupBy { it.stopPlaceKey() }
        .mapValues { (_, points) -> points.maxBy { it.name.length }.name }

/** "stop_point:IDFM:21175" -> "21175". */
private fun quayIdOf(stopPointId: String): String? =
    stopPointId.substringAfterLast(':').takeIf { it.isNotBlank() }

/**
 * Build the station board from Navitia stop_schedules responses.
 * [live] are realtime schedules; [theoretical] cover the whole service day and are used only to
 * derive first/last per (line, direction, stop). [terminusNames]/[noteValues] resolve each
 * passage's terminus. [siriByLine] provides realtime passages for bus lines (Navitia has none).
 */
internal fun buildStationBoard(
    stationId: String,
    now: LocalDateTime,
    live: List<StopSchedule>,
    theoretical: List<StopSchedule>,
    terminusNames: Map<String, String> = emptyMap(),
    noteValues: Map<String, String> = emptyMap(),
    siriByLine: Map<String, List<SiriDeparture>> = emptyMap(),
): StationBoard {
    // (lineKey, direction, stopKey) -> first/last time of the service day.
    val bounds: Map<Triple<String, String, String>, Pair<LocalTime, LocalTime>> = buildMap {
        for (schedule in theoretical) {
            val line = schedule.displayInformations.toLineRef()
            val times = schedule.dateTimes.mapNotNull { parseNavitiaTime(it.baseDateTime.ifBlank { it.dateTime }) }
            if (times.isEmpty()) continue
            val key = Triple(line.key, schedule.displayInformations.direction, schedule.stopGroupKey(line))
            val first = times.min().toLocalTime()
            val last = times.max().toLocalTime()
            val existing = get(key)
            put(key, if (existing == null) first to last else minOf(existing.first, first) to maxOf(existing.second, last))
        }
    }

    // line.key -> Navitia line C-code (from the "line:IDFM:Cxxxx" link) for SIRI matching.
    val lineCodeByKey: Map<String, String> = buildMap {
        for (schedule in live) {
            val key = schedule.displayInformations.toLineRef().key
            if (key in this) continue
            schedule.links.firstOrNull { it.type == "line" }?.id
                ?.substringAfterLast(':')
                ?.takeIf { it.isNotBlank() }
                ?.let { put(key, it) }
        }
    }

    fun destinationOf(dt: NavitiaDateTime): String? {
        dt.links.firstOrNull { it.type == "notes" }?.id?.let { noteValues[it] }?.let { return it }
        dt.links.firstOrNull { it.rel == "terminus" }?.id?.let { terminusNames[it] }?.let { return it }
        return null
    }

    val stopNames = stopPlaceNames(live + theoretical)

    // A stop_area can expose the same line+direction through several stop points, yielding
    // several stop_schedules entries. Group by (line, direction, physical stop) and merge their
    // passages: rail platforms merge, distinct bus stops stay separate.
    val directions = live
        .groupBy {
            val line = it.displayInformations.toLineRef()
            Triple(line.key, it.displayInformations.direction, it.stopGroupKey(line))
        }
        .mapNotNull { (key, schedules) ->
            val info = schedules.first().displayInformations
            val line = info.toLineRef()
            val direction = info.direction
            val (first, last) = bounds[key] ?: (null to null)

            val upcoming = schedules
                .flatMap { it.dateTimes }
                .mapNotNull { dt ->
                    val effective = parseNavitiaTime(dt.dateTime.ifBlank { dt.baseDateTime }) ?: return@mapNotNull null
                    val base = parseNavitiaTime(dt.baseDateTime.ifBlank { dt.dateTime })
                    val wait = Duration.between(now, effective).toMinutes()
                    if (wait < 0) return@mapNotNull null
                    Departure(
                        time = effective,
                        waitMinutes = wait,
                        isRealtime = dt.dataFreshness.equals("realtime", ignoreCase = true),
                        isFirstOfDay = first != null && base?.toLocalTime() == first,
                        isLastOfDay = last != null && base?.toLocalTime() == last,
                        destination = destinationOf(dt),
                    )
                }
                .distinctBy { it.time }
                .sortedBy { it.time }
                .take(TransitRepository.MAX_PER_DIRECTION)

            if (upcoming.isEmpty() && first == null && last == null) null
            else DirectionBoard(
                line = line,
                direction = direction,
                upcoming = upcoming,
                firstOfDay = first,
                lastOfDay = last,
                stopKey = key.third,
                stopName = stopNames[key.third]?.takeIf { key.third.isNotEmpty() },
                quayIds = schedules.mapNotNull { quayIdOf(it.stopPoint.id) }.toSet(),
            )
        }
        .let { boards ->
            // Only label boards with their stop when the station actually has several bus stops.
            val busStops = boards.mapNotNull { it.stopKey.ifEmpty { null } }.distinct()
            if (busStops.size > 1) boards else boards.map { it.copy(stopName = null) }
        }

    val withRealtime = applySiriRealtime(directions, lineCodeByKey, siriByLine, now)
        .map { it.withCleanDestinations() }
        .sortedWith(
            compareBy({ it.line.mode.sortRank }, { naturalLineKey(it.line.code) }, { it.direction }, { it.stopKey }),
        )

    return StationBoard(stationId, withRealtime, now)
}

/**
 * Replace the (theoretical) passages of bus boards with SIRI realtime ones. Each SIRI passage goes
 * to a board of the same line: first narrowed to the boards serving its quay (so a bus isn't shown
 * at both stops of a station), then the one whose direction best matches its headsign. Boards with
 * no SIRI match keep their Navitia data.
 */
internal fun applySiriRealtime(
    directions: List<DirectionBoard>,
    lineCodeByKey: Map<String, String>,
    siriByLine: Map<String, List<SiriDeparture>>,
    now: LocalDateTime,
): List<DirectionBoard> {
    if (siriByLine.isEmpty()) return directions

    // Distribute each line's SIRI passages across that line's boards (best destination match wins).
    val assigned: MutableMap<DirectionBoard, MutableList<SiriDeparture>> = mutableMapOf()
    val busBoardsByLineCode = directions
        .filter { it.line.mode in SIRI_MODES }
        .groupBy { lineCodeByKey[it.line.key] }

    for ((lineCode, boards) in busBoardsByLineCode) {
        val visits = siriByLine[lineCode] ?: continue
        for (visit in visits) {
            val visitTokens = destinationTokens(visit.destination)
            val atQuay = visit.quayId?.let { q -> boards.filter { q in it.quayIds } }.orEmpty()
            val best = if (atQuay.size == 1) {
                atQuay.single() // a quay serving one direction of the line: no guessing needed
            } else {
                val candidates = atQuay.ifEmpty { boards }
                candidates.maxByOrNull { board -> board.matchScore(visitTokens) }
                    ?.takeIf { it.matchScore(visitTokens) > 0 }
            } ?: continue
            assigned.getOrPut(best) { mutableListOf() }.add(visit)
        }
    }

    if (assigned.isEmpty()) return directions

    return directions.map { board ->
        val visits = assigned[board] ?: return@map board
        val upcoming = visits
            .sortedBy { it.time }
            .mapNotNull { v ->
                val wait = Duration.between(now, v.time).toMinutes()
                if (wait < 0) null
                else Departure(
                    time = v.time,
                    waitMinutes = wait,
                    isRealtime = true,
                    destination = v.destination,
                )
            }
            .distinctBy { it.time }
            .take(TransitRepository.MAX_PER_DIRECTION)
        if (upcoming.isEmpty()) board else board.copy(upcoming = upcoming)
    }
}

/** Only surface per-passage destinations when a board actually mixes several terminuses. */
private fun DirectionBoard.withCleanDestinations(): DirectionBoard {
    val distinct = upcoming.mapNotNull { it.destination?.takeIf { d -> d.isNotBlank() } }.distinct()
    return if (distinct.size > 1) this
    else copy(upcoming = upcoming.map { if (it.destination == null) it else it.copy(destination = null) })
}

private fun DirectionBoard.matchScore(visitTokens: Set<String>): Int {
    val boardTokens = destinationTokens(direction) +
        upcoming.flatMap { destinationTokens(it.destination ?: "") }
    return boardTokens.intersect(visitTokens).size
}

private val DESTINATION_STOPWORDS = setOf(
    "rer", "gare", "sur", "sous", "les", "des", "aux", "saint", "sainte",
    "metro", "tram", "train", "transilien", "bus", "pole", "gonesse",
)

/** Significant lowercase, accent-free tokens of a destination string, for fuzzy matching. */
internal fun destinationTokens(raw: String): Set<String> {
    if (raw.isBlank()) return emptySet()
    val stripped = Normalizer.normalize(raw.lowercase(Locale.FRENCH), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
    return stripped.split(' ')
        .filter { it.length > 2 && it !in DESTINATION_STOPWORDS }
        .toSet()
}

/** Parse a SIRI stop-monitoring response into realtime passages grouped by line C-code. */
internal fun parseSiri(response: SiriResponse, now: LocalDateTime): Map<String, List<SiriDeparture>> {
    val visits = response.siri.serviceDelivery.stopMonitoringDelivery.flatMap { it.monitoredStopVisit }
    val out = mutableMapOf<String, MutableList<SiriDeparture>>()
    for (visit in visits) {
        val vj = visit.vehicleJourney
        val lineCode = vj.lineRef.value.removePrefix("STIF:Line::").removeSuffix(":")
            .ifBlank { continue }
        val call = vj.monitoredCall
        val iso = call.expectedDepartureTime ?: call.aimedDepartureTime
            ?: call.expectedArrivalTime ?: call.aimedArrivalTime ?: continue
        val time = parseSiriTime(iso) ?: continue
        val destination = (vj.destinationName.firstOrNull()?.value
            ?: call.destinationDisplay.firstOrNull()?.value ?: "").trim()
        val quayId = visit.monitoringRef.value.takeIf { it.startsWith("STIF:StopPoint:Q:") }
            ?.removePrefix("STIF:StopPoint:Q:")?.removeSuffix(":")?.ifBlank { null }
        out.getOrPut(lineCode) { mutableListOf() }.add(SiriDeparture(lineCode, destination, time, quayId))
    }
    return out
}

/** SIRI times are ISO-8601 UTC ("…Z"); convert to Europe/Paris local time. */
internal fun parseSiriTime(iso: String): LocalDateTime? =
    runCatching {
        OffsetDateTime.parse(iso).toInstant().atZone(ZoneId.of(PARIS_ZONE)).toLocalDateTime()
    }.getOrNull()

internal fun parseNavitiaTime(value: String): LocalDateTime? =
    if (value.isBlank()) null
    else runCatching { LocalDateTime.parse(value, NAVITIA_DATETIME) }.getOrNull()

/** Sort "1".."14" numerically before lettered lines ("A", "T3a"). */
internal fun naturalLineKey(code: String): String {
    val n = code.toIntOrNull()
    return if (n != null) "0%04d".format(n) else "1$code"
}

internal fun DisplayInformations.toLineRef(): LineRef {
    val mode = transportModeOf(physicalMode, commercialMode)
    val color = parseArgb(color, defaultColorFor(mode))
    val textColor = parseArgb(textColor, if (isLightColor(color)) 0xFF000000 else 0xFFFFFFFF)
    val displayCode = code.ifBlank { name.ifBlank { label } }
    return LineRef(
        key = "$displayCode|$commercialMode",
        code = displayCode,
        name = name.ifBlank { displayCode },
        color = color,
        textColor = textColor,
        mode = mode,
    )
}

/**
 * A search hit on one stop point, as its station filtered to that stop. Null when the stop is just
 * named like its station (the station result already covers it).
 */
internal fun NavitiaStopPointRef.toStopStation(): Station? {
    val area = stopArea ?: return null
    if (area.id.isBlank() || name.isBlank() || stopKeyOf(name) == stopKeyOf(area.name)) return null
    return Station(
        id = area.id,
        name = name,
        city = cityFromLabel(label) ?: administrativeRegions.firstOrNull { it.level == 8 }?.name,
        modes = listOf(TransportMode.BUS),
        stopKey = stopPlaceKey(),
    )
}

/**
 * Stations first, then individual stop hits (one per stop place). A stop whose name contains the
 * whole query (searching "maison de la ratp") is listed before the stations, since `places` then
 * only returns loose matches.
 */
internal fun mergeSearchResults(query: String, areas: List<Station>, stops: List<Station>): List<Station> {
    val stations = areas.distinctBy { it.id }
    val stopHits = stops.distinctBy { it.id to it.stopKey }
    val q = stopKeyOf(query)
    val (exact, loose) = stopHits.partition { q.isNotEmpty() && q in stopKeyOf(it.name) }
    return exact + stations + loose
}

internal fun NavitiaPlace.toStation(): Station? {
    val area = stopArea ?: return null
    if (embeddedType.isNotBlank() && embeddedType != "stop_area") return null
    val label = area.label.ifBlank { name }
    val city = cityFromLabel(label)
        ?: area.administrativeRegions.firstOrNull { it.level == 8 }?.name
        ?: area.administrativeRegions.firstOrNull()?.name
    val modes: List<TransportMode> = area.lines
        .map { transportModeOf(it.physicalModes.joinToString(" ") { m -> m.name }, it.commercialMode?.name ?: "") }
        .distinct()
        .sortedBy { it.sortRank }
    return Station(
        id = area.id.ifBlank { id },
        name = area.name.ifBlank { name },
        city = city,
        modes = modes,
    )
}

private fun cityFromLabel(label: String): String? {
    val open = label.lastIndexOf('(')
    val close = label.lastIndexOf(')')
    return if (open in 0 until close) label.substring(open + 1, close).trim().ifBlank { null } else null
}

/** Perceived-luminance test to pick black/white text over a badge colour. */
internal fun isLightColor(argb: Long): Boolean {
    val r = (argb shr 16 and 0xFF).toDouble()
    val g = (argb shr 8 and 0xFF).toDouble()
    val b = (argb and 0xFF).toDouble()
    return (0.299 * r + 0.587 * g + 0.114 * b) > 150.0
}
