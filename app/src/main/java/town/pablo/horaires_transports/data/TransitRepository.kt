package town.pablo.horaires_transports.data

import town.pablo.horaires_transports.data.remote.DisplayInformations
import town.pablo.horaires_transports.data.remote.NavitiaPlace
import town.pablo.horaires_transports.data.remote.NavitiaService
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
import town.pablo.horaires_transports.domain.transportModeOf
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class TransitRepository(
    private val navitia: NavitiaService,
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now(ZoneId.of(PARIS_ZONE)) },
) {

    suspend fun searchStations(query: String): List<Station> {
        if (query.isBlank()) return emptyList()
        return navitia.places(query = query.trim())
            .places
            .mapNotNull { it.toStation() }
            .distinctBy { it.id }
    }

    /** Live board (realtime next passages) enriched with each direction's first/last of day. */
    suspend fun getStationBoard(stationId: String): StationBoard {
        val now = clock()
        val live = navitia.stopSchedules(
            stopAreaId = stationId,
            fromDatetime = now.toLocalDateTime().format(NAVITIA_DATETIME),
            duration = LIVE_WINDOW_SECONDS,
            dataFreshness = "realtime",
            itemsPerSchedule = MAX_PER_DIRECTION + 4,
        )
        val serviceStart = serviceDayStart(now)
        val theoretical = navitia.stopSchedules(
            stopAreaId = stationId,
            fromDatetime = serviceStart.toLocalDateTime().format(NAVITIA_DATETIME),
            duration = SERVICE_DAY_SECONDS,
            dataFreshness = "base_schedule",
            itemsPerSchedule = THEORETICAL_ITEMS,
        )
        return buildStationBoard(stationId, now.toLocalDateTime(), live.stopSchedules, theoretical.stopSchedules)
    }

    /** Compact list (one soonest departure per direction) used by the widget. */
    suspend fun getWidgetLines(stationId: String, max: Int = 4): List<DirectionBoard> =
        getStationBoard(stationId).directions
            .filter { it.upcoming.isNotEmpty() }
            .take(max)

    companion object {
        const val SERVICE_DAY_START_HOUR = 3
        const val LIVE_WINDOW_SECONDS = 2 * 60 * 60
        const val SERVICE_DAY_SECONDS = 24 * 60 * 60
        const val THEORETICAL_ITEMS = 400
        const val MAX_PER_DIRECTION = 4

        fun serviceDayStart(now: ZonedDateTime): ZonedDateTime {
            val date = if (now.hour < SERVICE_DAY_START_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate()
            return ZonedDateTime.of(date, LocalTime.of(SERVICE_DAY_START_HOUR, 0), now.zone)
        }
    }
}

/* -------------------- pure mapping (unit-testable, no Android deps) -------------------- */

/**
 * Build the station board from Navitia stop_schedules responses.
 * [live] are realtime schedules, [theoretical] cover the whole service day and are used only
 * to derive the first and last passage per (line, direction).
 */
internal fun buildStationBoard(
    stationId: String,
    now: LocalDateTime,
    live: List<StopSchedule>,
    theoretical: List<StopSchedule>,
): StationBoard {
    // (lineKey, direction) -> first/last time of the service day
    val bounds: Map<Pair<String, String>, Pair<LocalTime, LocalTime>> = buildMap {
        for (schedule in theoretical) {
            val line = schedule.displayInformations.toLineRef()
            val times = schedule.dateTimes.mapNotNull { parseNavitiaTime(it.baseDateTime.ifBlank { it.dateTime }) }
            if (times.isEmpty()) continue
            val key = line.key to schedule.displayInformations.direction
            val first = times.min().toLocalTime()
            val last = times.max().toLocalTime()
            // Keep the widest window if a route appears more than once.
            val existing = get(key)
            put(key, if (existing == null) first to last else minOf(existing.first, first) to maxOf(existing.second, last))
        }
    }

    // A stop_area can expose the same line+direction through several stop points, yielding
    // duplicate stop_schedules entries. Group by (line, direction) and merge their passages so
    // each board is unique (also required for stable LazyColumn keys).
    val directions = live
        .groupBy { it.displayInformations.toLineRef().key to it.displayInformations.direction }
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
                    )
                }
                .distinctBy { it.time }
                .sortedBy { it.time }
                .take(TransitRepository.MAX_PER_DIRECTION)

            if (upcoming.isEmpty() && first == null && last == null) null
            else DirectionBoard(line, direction, upcoming, first, last)
        }
        .sortedWith(
            compareBy({ it.line.mode.sortRank }, { naturalLineKey(it.line.code) }, { it.direction })
        )

    return StationBoard(stationId, directions, now)
}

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
