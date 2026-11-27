package town.pablo.horaires_transports.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Minimal model of IDFM PRIM's SIRI Lite "stop-monitoring" response (real-time next passages).
 * Only the fields we need are mapped; everything else is ignored.
 * Times are ISO-8601 UTC, e.g. "2026-07-30T18:36:26.000Z".
 */
@Serializable
data class SiriResponse(
    @SerialName("Siri") val siri: SiriBody = SiriBody(),
)

@Serializable
data class SiriBody(
    @SerialName("ServiceDelivery") val serviceDelivery: SiriServiceDelivery = SiriServiceDelivery(),
)

@Serializable
data class SiriServiceDelivery(
    @SerialName("StopMonitoringDelivery") val stopMonitoringDelivery: List<SiriStopMonitoringDelivery> = emptyList(),
)

@Serializable
data class SiriStopMonitoringDelivery(
    @SerialName("MonitoredStopVisit") val monitoredStopVisit: List<SiriMonitoredStopVisit> = emptyList(),
)

@Serializable
data class SiriMonitoredStopVisit(
    // The quay of this passage, e.g. "STIF:StopPoint:Q:21175:" (↔ Navitia "stop_point:IDFM:21175").
    @SerialName("MonitoringRef") val monitoringRef: SiriValue = SiriValue(),
    @SerialName("MonitoredVehicleJourney") val vehicleJourney: SiriVehicleJourney = SiriVehicleJourney(),
)

@Serializable
data class SiriVehicleJourney(
    @SerialName("LineRef") val lineRef: SiriValue = SiriValue(),
    @SerialName("DestinationName") val destinationName: List<SiriValue> = emptyList(),
    @SerialName("MonitoredCall") val monitoredCall: SiriMonitoredCall = SiriMonitoredCall(),
)

@Serializable
data class SiriMonitoredCall(
    @SerialName("DestinationDisplay") val destinationDisplay: List<SiriValue> = emptyList(),
    @SerialName("ExpectedDepartureTime") val expectedDepartureTime: String? = null,
    @SerialName("AimedDepartureTime") val aimedDepartureTime: String? = null,
    @SerialName("ExpectedArrivalTime") val expectedArrivalTime: String? = null,
    @SerialName("AimedArrivalTime") val aimedArrivalTime: String? = null,
)

@Serializable
data class SiriValue(
    val value: String = "",
)
