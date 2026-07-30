package town.pablo.horaires_transports.domain

import java.time.LocalDateTime
import java.time.LocalTime

/** High-level transport categories, mapped from Navitia physical/commercial modes. */
enum class TransportMode {
    METRO, RER, TRANSILIEN, TRAM, BUS, NIGHT_BUS, OTHER;

    /** Ordering used to sort a station's lines the way transit apps usually do. */
    val sortRank: Int get() = ordinal
}

/** A searchable stop (Navitia stop_area). [id] looks like "stop_area:IDFM:71517". */
data class Station(
    val id: String,
    val name: String,
    val city: String? = null,
    val modes: List<TransportMode> = emptyList(),
)

/** A transit line as presented on a board (colours come straight from the API). */
data class LineRef(
    val key: String,          // stable grouping key (code + commercial mode)
    val code: String,         // "1", "A", "T3a", "72"…
    val name: String,
    val color: Long,          // ARGB, e.g. 0xFFFFCD00
    val textColor: Long,      // ARGB for text drawn on [color]
    val mode: TransportMode,
)

/** A single upcoming passage at a stop. */
data class Departure(
    val time: LocalDateTime,      // best-known departure time (realtime if available)
    val waitMinutes: Long,        // whole minutes from "now"
    val isRealtime: Boolean,
    val isFirstOfDay: Boolean = false,
    val isLastOfDay: Boolean = false,
    // Terminus of this specific passage; set when a board mixes several terminuses
    // (e.g. RER E to Villiers-sur-Marne vs Tournan). Null when it equals the board direction.
    val destination: String? = null,
)

/** Next passages for one line in one direction, plus the day's service bounds. */
data class DirectionBoard(
    val line: LineRef,
    val direction: String,        // destination/headsign, e.g. "La Défense"
    val upcoming: List<Departure>,
    val firstOfDay: LocalTime? = null,
    val lastOfDay: LocalTime? = null,
)

/** Everything shown on the station detail screen. */
data class StationBoard(
    val stationId: String,
    val directions: List<DirectionBoard>,
    val fetchedAt: LocalDateTime,
)
