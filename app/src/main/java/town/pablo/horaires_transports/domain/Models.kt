package town.pablo.horaires_transports.domain

import java.time.LocalDateTime
import java.time.LocalTime

/** High-level transport categories, mapped from Navitia physical/commercial modes. */
enum class TransportMode {
    METRO, RER, TRANSILIEN, TRAM, BUS, NIGHT_BUS, OTHER;

    /** Ordering used to sort a station's lines the way transit apps usually do. */
    val sortRank: Int get() = ordinal
}

/**
 * A searchable stop. [id] is always a Navitia stop_area ("stop_area:IDFM:71517"). A search hit on
 * one physical stop inside it (e.g. "Gare de Lyon - Maison de la RATP") carries that stop's
 * [stopKey], so the board is filtered to it.
 */
data class Station(
    val id: String,
    val name: String,
    val city: String? = null,
    val modes: List<TransportMode> = emptyList(),
    val stopKey: String? = null,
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
    /**
     * Buses only: the physical stop this board departs from — its IDFM stop place
     * ("monomodalStopPlace:473219"), or "name:<normalised name>" when the data has none. "" for
     * rail, whose platforms are merged. Part of the favourite key.
     */
    val stopKey: String = "",
    /** Stop name to display, set only when the station has several bus stops. */
    val stopName: String? = null,
    /** Numeric quay ids ("21175") of this board's stop points, to place SIRI passages. */
    val quayIds: Set<String> = emptySet(),
) {
    /** Identity used for favourites: line + direction + physical stop. */
    val favKey: String get() = "${line.key}|$direction|$stopKey"
}

/** Normalised stop name: lowercase, no accents, punctuation folded to spaces. */
fun stopKeyOf(name: String): String =
    java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

/** Everything shown on the station detail screen. */
data class StationBoard(
    val stationId: String,
    val directions: List<DirectionBoard>,
    val fetchedAt: LocalDateTime,
)
