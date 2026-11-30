package town.pablo.horaires_transports.data.remote

import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * IDFM PRIM — Navitia general v2.
 * Base URL: https://prim.iledefrance-mobilites.fr/marketplace/v2/navitia/
 * Auth: header "apikey".
 */
interface NavitiaService {

    /** Autocomplete stops by name. */
    @GET("places")
    suspend fun places(
        @Query("q") query: String,
        @Query("type[]") type: String = "stop_area",
        @Query("count") count: Int = 20,
        @Query("depth") depth: Int = 2,
        @Query("disable_geojson") disableGeojson: Boolean = true,
        /** Overrides the stored key (used to validate a candidate key); null = stored key. */
        @Header("apikey") apiKey: String? = null,
    ): PlacesResponse

    /**
     * Per-route timetable at a stop_area.
     * Use data_freshness="realtime" for live next passages, "base_schedule" for the
     * theoretical day used to derive first/last of service.
     */
    @GET("stop_areas/{id}/stop_schedules")
    suspend fun stopSchedules(
        @Path("id", encoded = true) stopAreaId: String,
        @Query("from_datetime") fromDatetime: String,
        @Query("duration") duration: Int,
        @Query("data_freshness") dataFreshness: String,
        @Query("items_per_schedule") itemsPerSchedule: Int,
        // Number of route schedules returned. Navitia defaults to 10, which at a multi-mode hub
        // returns only the buses (they sort first) and hides metro/RER/tram. 100 is the max per
        // page: big hubs have more (Gare de Lyon: 155), so callers must page with [startPage].
        @Query("count") count: Int,
        @Query("start_page") startPage: Int = 0,
        @Query("disable_geojson") disableGeojson: Boolean = true,
    ): StopSchedulesResponse

    /**
     * Search individual stop points (quays) by name. `places` only indexes stop_areas, so a stop
     * like "Gare de Lyon - Maison de la RATP" (a stop point of stop_area "Gare de Lyon") is only
     * found here.
     */
    @GET("pt_objects")
    suspend fun stopPointObjects(
        @Query("q") query: String,
        @Query("type[]") type: String = "stop_point",
        @Query("count") count: Int = 10,
        @Query("depth") depth: Int = 2,
        @Query("disable_geojson") disableGeojson: Boolean = true,
    ): PtObjectsResponse

    /** Every line of a physical mode ("physical_mode:Metro"), with its colours. */
    @GET("physical_modes/{mode}/lines")
    suspend fun linesOfMode(
        @Path("mode", encoded = true) physicalModeId: String,
        @Query("count") count: Int = 200,
        @Query("depth") depth: Int = 0,
        @Query("disable_geojson") disableGeojson: Boolean = true,
    ): LinesResponse

    companion object {
        const val BASE_URL = "https://prim.iledefrance-mobilites.fr/marketplace/v2/navitia/"
    }
}
