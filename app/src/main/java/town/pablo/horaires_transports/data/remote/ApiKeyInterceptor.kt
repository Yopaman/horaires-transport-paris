package town.pablo.horaires_transports.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the IDFM PRIM "apikey" header to every request. The key is read per request so a key
 * entered or changed at runtime applies immediately. A request that already carries an "apikey"
 * header (e.g. validating a candidate key) keeps it.
 */
class ApiKeyInterceptor(private val apiKey: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder().header("Accept", "application/json")
        if (original.header("apikey") == null) builder.header("apikey", apiKey())
        return chain.proceed(builder.build())
    }
}
