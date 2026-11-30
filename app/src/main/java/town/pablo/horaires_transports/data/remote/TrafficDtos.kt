package town.pablo.horaires_transports.data.remote

import kotlinx.serialization.Serializable

/* ---- PRIM "disruptions_bulk" (all current and planned disruptions of the network) ---- */

@Serializable
data class DisruptionsBulkResponse(
    val disruptions: List<BulkDisruption> = emptyList(),
    // Only lines that have at least one disruption are listed.
    val lines: List<BulkLine> = emptyList(),
    val lastUpdatedDate: String = "",
)

@Serializable
data class BulkDisruption(
    val id: String = "",
    // Europe/Paris local times, "20261207T233500" (Navitia format).
    val applicationPeriods: List<BulkPeriod> = emptyList(),
    val lastUpdate: String = "",
    /** TRAVAUX, PERTURBATION, INFORMATION. */
    val cause: String = "",
    /** BLOQUANTE, PERTURBEE, INFORMATION. */
    val severity: String = "",
    val title: String = "",
    /** HTML. */
    val message: String = "",
    val shortMessage: String? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
data class BulkPeriod(
    val begin: String = "",
    val end: String = "",
)

@Serializable
data class BulkLine(
    val id: String = "",
    val name: String = "",
    val shortName: String = "",
    val mode: String = "",
    // The line itself, its stop points, or its whole network, each with the disruptions on it.
    val impactedObjects: List<BulkImpactedObject> = emptyList(),
)

@Serializable
data class BulkImpactedObject(
    val type: String = "",
    val id: String = "",
    val name: String = "",
    val disruptionIds: List<String> = emptyList(),
)

/* ---- Navitia /physical_modes/{id}/lines ---- */

@Serializable
data class LinesResponse(
    val lines: List<NavitiaLine> = emptyList(),
)
