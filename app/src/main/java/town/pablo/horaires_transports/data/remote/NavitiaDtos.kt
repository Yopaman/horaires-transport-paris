package town.pablo.horaires_transports.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* ---- /places (stop search / autocomplete) ---- */

@Serializable
data class PlacesResponse(
    val places: List<NavitiaPlace> = emptyList(),
)

@Serializable
data class NavitiaPlace(
    val id: String = "",
    val name: String = "",
    @SerialName("embedded_type") val embeddedType: String = "",
    val quality: Int = 0,
    @SerialName("stop_area") val stopArea: NavitiaStopArea? = null,
)

@Serializable
data class NavitiaStopArea(
    val id: String = "",
    val name: String = "",
    val label: String = "",
    @SerialName("administrative_regions") val administrativeRegions: List<AdminRegion> = emptyList(),
    val lines: List<NavitiaLine> = emptyList(),
)

@Serializable
data class AdminRegion(
    val name: String = "",
    val label: String = "",
    @SerialName("zip_code") val zipCode: String = "",
    val level: Int = 0,
)

@Serializable
data class NavitiaLine(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val color: String = "",
    @SerialName("text_color") val textColor: String = "",
    @SerialName("physical_modes") val physicalModes: List<NavitiaMode> = emptyList(),
    @SerialName("commercial_mode") val commercialMode: NavitiaMode? = null,
)

@Serializable
data class NavitiaMode(
    val id: String = "",
    val name: String = "",
)

/* ---- /stop_schedules (per-route timetable, realtime or theoretical) ---- */

@Serializable
data class StopSchedulesResponse(
    @SerialName("stop_schedules") val stopSchedules: List<StopSchedule> = emptyList(),
    // Terminus stop_areas referenced by each passage's "terminus" link (id -> object with a name).
    val terminus: List<NavitiaTerminus> = emptyList(),
    // Headsign overrides ("Tournan") referenced by a passage's "notes" link.
    val notes: List<NavitiaNote> = emptyList(),
    val pagination: NavitiaPagination = NavitiaPagination(),
)

@Serializable
data class NavitiaPagination(
    @SerialName("total_result") val totalResult: Int = 0,
    @SerialName("items_on_page") val itemsOnPage: Int = 0,
)

@Serializable
data class StopSchedule(
    @SerialName("display_informations") val displayInformations: DisplayInformations = DisplayInformations(),
    @SerialName("date_times") val dateTimes: List<NavitiaDateTime> = emptyList(),
    @SerialName("additional_informations") val additionalInformations: String? = null,
    // Carries the line link ("line:IDFM:C01145") used to match SIRI realtime.
    val links: List<NavitiaLink> = emptyList(),
    // The physical stop (quay) served. A stop_area can hold several distinct bus stops, e.g.
    // "Val de Fontenay RER" and "Val de Fontenay - Louison Bobet" for the same 116 direction.
    @SerialName("stop_point") val stopPoint: NavitiaStopPointRef = NavitiaStopPointRef(),
)

@Serializable
data class NavitiaStopPointRef(
    val id: String = "",
    val name: String = "",
    val label: String = "",
    // Includes "netex_monomodal_stopplace": the physical stop the quay belongs to. More reliable
    // than the name: at Gare de Lyon the 63's quay is named "Gare de Lyon" but belongs to the
    // "Gare de Lyon - Maison de la RATP" stop place.
    val codes: List<NavitiaCode> = emptyList(),
    @SerialName("stop_area") val stopArea: NavitiaStopArea? = null,
    @SerialName("administrative_regions") val administrativeRegions: List<AdminRegion> = emptyList(),
)

@Serializable
data class NavitiaCode(
    val type: String = "",
    val value: String = "",
)

/* ---- /pt_objects (stop point search) ---- */

@Serializable
data class PtObjectsResponse(
    @SerialName("pt_objects") val ptObjects: List<NavitiaPtObject> = emptyList(),
)

@Serializable
data class NavitiaPtObject(
    val id: String = "",
    val name: String = "",
    @SerialName("embedded_type") val embeddedType: String = "",
    @SerialName("stop_point") val stopPoint: NavitiaStopPointRef? = null,
)

@Serializable
data class NavitiaTerminus(
    val id: String = "",
    val name: String = "",
)

@Serializable
data class NavitiaNote(
    val id: String = "",
    val value: String = "",
    val category: String = "",
)

@Serializable
data class NavitiaLink(
    val type: String = "",
    val rel: String = "",
    val id: String = "",
    val category: String = "",
    val value: String = "",
)

@Serializable
data class DisplayInformations(
    val direction: String = "",
    val code: String = "",
    val label: String = "",
    val name: String = "",
    val network: String = "",
    val color: String = "",
    @SerialName("text_color") val textColor: String = "",
    @SerialName("physical_mode") val physicalMode: String = "",
    @SerialName("commercial_mode") val commercialMode: String = "",
)

@Serializable
data class NavitiaDateTime(
    @SerialName("date_time") val dateTime: String = "",
    @SerialName("base_date_time") val baseDateTime: String = "",
    @SerialName("data_freshness") val dataFreshness: String = "",
    // Per-passage links: rel="terminus" -> a NavitiaTerminus id; type="notes" -> a NavitiaNote id.
    val links: List<NavitiaLink> = emptyList(),
)
