package town.pablo.horaires_transports.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * IDFM PRIM — SIRI Lite stop-monitoring (real-time next passages, including buses which Navitia
 * only exposes as theoretical schedules).
 * Base URL: https://prim.iledefrance-mobilites.fr/marketplace/
 * Auth: header "apikey".
 */
interface SiriService {

    /**
     * [monitoringRef] is "STIF:StopArea:SP:{numericRef}:", where numericRef is the trailing number
     * of a Navitia stop_area id ("stop_area:IDFM:71718" -> "71718").
     */
    @GET("stop-monitoring")
    suspend fun stopMonitoring(
        @Query("MonitoringRef") monitoringRef: String,
    ): SiriResponse

    companion object {
        const val BASE_URL = "https://prim.iledefrance-mobilites.fr/marketplace/"

        /** Build the SIRI MonitoringRef from a Navitia stop_area id. */
        fun monitoringRef(stopAreaId: String): String =
            "STIF:StopArea:SP:${stopAreaId.substringAfterLast(':')}:"
    }
}
