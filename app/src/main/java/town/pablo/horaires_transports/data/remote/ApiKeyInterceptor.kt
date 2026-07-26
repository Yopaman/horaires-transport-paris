package town.pablo.horaires_transports.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/** Adds the IDFM PRIM "apikey" header to every request. */
class ApiKeyInterceptor(private val apiKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("apikey", apiKey)
            .header("Accept", "application/json")
            .build()
        return chain.proceed(request)
    }
}
