package town.pablo.horaires_transports.domain

import java.time.format.DateTimeFormatter
import java.util.Locale

/** Navitia datetime format, e.g. "20260726T144500" (Europe/Paris local time). */
val NAVITIA_DATETIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

/** IDFM's coverage timezone. */
const val PARIS_ZONE = "Europe/Paris"

/** Map Navitia physical/commercial mode strings to a [TransportMode]. */
fun transportModeOf(physicalMode: String, commercialMode: String): TransportMode {
    val s = (physicalMode + " " + commercialMode).lowercase(Locale.FRENCH)
    return when {
        "noctilien" in s -> TransportMode.NIGHT_BUS
        "métro" in s || "metro" in s -> TransportMode.METRO
        "rer" in s -> TransportMode.RER
        "tram" in s -> TransportMode.TRAM
        "transilien" in s || "train" in s || "rail" in s -> TransportMode.TRANSILIEN
        "bus" in s || "car" in s -> TransportMode.BUS
        else -> TransportMode.OTHER
    }
}

/** Parse a Navitia hex colour ("FFCD00") into an ARGB long. Falls back to [fallback]. */
fun parseArgb(hex: String, fallback: Long): Long {
    val cleaned = hex.trim().removePrefix("#")
    if (cleaned.length != 6) return fallback
    val rgb = cleaned.toLongOrNull(16) ?: return fallback
    return 0xFF000000L or rgb
}

/** Reasonable badge colour when the API doesn't provide one. */
fun defaultColorFor(mode: TransportMode): Long = when (mode) {
    TransportMode.METRO -> 0xFF0055C8
    TransportMode.RER -> 0xFFE2231A
    TransportMode.TRANSILIEN -> 0xFF67328E
    TransportMode.TRAM -> 0xFF00814F
    TransportMode.BUS -> 0xFF7BA4DB
    TransportMode.NIGHT_BUS -> 0xFF1D1D3B
    TransportMode.OTHER -> 0xFF5A5A5A
}
