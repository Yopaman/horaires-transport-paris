package town.pablo.horaires_transports.domain

import java.time.LocalDateTime

/** Impact of a disruption, from PRIM's severity. */
enum class DisruptionSeverity { BLOCKING, DISRUPTED, INFORMATION }

/** A traffic message (works, incident, information) on one or more lines. */
data class Disruption(
    val id: String,
    val title: String,
    /** HTML body. */
    val message: String,
    val shortMessage: String?,
    val severity: DisruptionSeverity,
    val isWorks: Boolean,
    /** Application periods, sorted by start (Europe/Paris local times). */
    val periods: List<ClosedRange<LocalDateTime>>,
    /** Only some stops of the line are impacted (e.g. a station closed), not the line itself. */
    val stopsOnly: Boolean = false,
) {
    /**
     * State this disruption gives its line. A closed station doesn't interrupt the line: stop-only
     * works read as works, other stop-only blocking disruptions as disrupted.
     */
    val lineStatus: TrafficStatus
        get() = when {
            severity == DisruptionSeverity.INFORMATION -> if (isWorks) TrafficStatus.WORKS else TrafficStatus.NORMAL
            stopsOnly && isWorks -> TrafficStatus.WORKS
            stopsOnly || severity == DisruptionSeverity.DISRUPTED -> TrafficStatus.DISRUPTED
            else -> TrafficStatus.BLOCKED
        }

    fun isActive(now: LocalDateTime): Boolean = periods.any { now in it }

    /** The period in progress, or else the next one; null once every period is over. */
    fun relevantPeriod(now: LocalDateTime): ClosedRange<LocalDateTime>? =
        periods.firstOrNull { now in it } ?: periods.firstOrNull { it.start > now }
}

/** Summary state of a line, drawn on its tile. */
enum class TrafficStatus {
    /** Nothing in progress or planned. */
    NORMAL,

    /** Running normally now, but works are planned. */
    WORKS,

    /** A disruption is in progress. */
    DISRUPTED,

    /** Traffic is interrupted (on all or part of the line). */
    BLOCKED,
}

data class LineTraffic(
    /** Navitia line id, "line:IDFM:C01743". */
    val lineId: String,
    val line: LineRef,
    val status: TrafficStatus,
    /** In progress now, most severe first. */
    val current: List<Disruption>,
    /** Not started yet, soonest first. */
    val upcoming: List<Disruption>,
)

data class TrafficGroup(val mode: TransportMode, val lines: List<LineTraffic>)

data class TrafficOverview(
    val groups: List<TrafficGroup>,
    val fetchedAt: LocalDateTime,
) {
    fun line(lineId: String): LineTraffic? = groups.firstNotNullOfOrNull { g -> g.lines.firstOrNull { it.lineId == lineId } }
}
