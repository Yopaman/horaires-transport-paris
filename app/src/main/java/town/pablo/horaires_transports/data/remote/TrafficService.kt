package town.pablo.horaires_transports.data.remote

import retrofit2.http.GET

/**
 * IDFM PRIM — "Perturbations en temps réel" bulk feed: every disruption of the network (current
 * and planned) in one ~1 MB call, with the lines they impact.
 * Base URL: https://prim.iledefrance-mobilites.fr/marketplace/  Auth: header "apikey".
 */
interface TrafficService {

    @GET("disruptions_bulk/disruptions/v2")
    suspend fun disruptions(): DisruptionsBulkResponse

    companion object {
        const val BASE_URL = "https://prim.iledefrance-mobilites.fr/marketplace/"
    }
}
