package town.pablo.horaires_transports.data

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import town.pablo.horaires_transports.data.remote.ApiKeyInterceptor
import town.pablo.horaires_transports.data.remote.NavitiaService
import town.pablo.horaires_transports.data.remote.SiriService
import town.pablo.horaires_transports.data.remote.TrafficService
import town.pablo.horaires_transports.domain.DirectionBoard
import town.pablo.horaires_transports.domain.TransportMode

/**
 * Checks against the live PRIM API. Skipped unless the PRIM_API_KEY environment variable is set:
 *
 *     PRIM_API_KEY=… nix develop --command ./gradlew :app:testDebugUnitTest --tests '*LiveApiTest*' -i
 */
class LiveApiTest {

    private lateinit var repo: TransitRepository
    private lateinit var traffic: TrafficRepository

    @Before
    fun setUp() {
        val key = System.getenv("PRIM_API_KEY").orEmpty()
        assumeTrue("PRIM_API_KEY not set: live API tests skipped", key.isNotBlank())
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }
        val client = OkHttpClient.Builder().addInterceptor(ApiKeyInterceptor { key }).build()
        fun <T> service(base: String, type: Class<T>): T = Retrofit.Builder()
            .baseUrl(base)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(type)
        repo = TransitRepository(
            service(NavitiaService.BASE_URL, NavitiaService::class.java),
            service(SiriService.BASE_URL, SiriService::class.java),
        )
        traffic = TrafficRepository(
            service(NavitiaService.BASE_URL, NavitiaService::class.java),
            service(TrafficService.BASE_URL, TrafficService::class.java),
        )
    }

    private fun DirectionBoard.describe() =
        "${line.code} → $direction @ ${stopName ?: stopKey.ifEmpty { "-" }}: " +
            upcoming.joinToString { "${it.time.toLocalTime()}${if (it.isRealtime) "*" else ""}" }

    @Test
    fun `Val de Fontenay splits the 116 per bus stop`() = runBlocking {
        val boards = repo.getStationBoard("stop_area:IDFM:71718").directions.filter { it.line.code == "116" }
        boards.forEach { println(it.describe()) }
        // Two directions × two stops (Val de Fontenay RER / Louison Bobet).
        assertTrue("expected 116 boards split per stop", boards.map { it.stopKey }.distinct().size >= 2)
        boards.groupBy { it.direction }.forEach { (direction, perStop) ->
            assertEquals("one board per stop for $direction", perStop.size, perStop.map { it.stopKey }.distinct().size)
        }
    }

    @Test
    fun `Gare de Lyon shows lines past the first 100 schedules, like the 63`() = runBlocking {
        val boards = repo.getStationBoard("stop_area:IDFM:73626").directions
        boards.filter { it.line.code == "63" }.forEach { println(it.describe()) }
        assertTrue("63 missing at Gare de Lyon", boards.any { it.line.code == "63" })
    }

    @Test
    fun `Maison de la RATP is found by search and has the 63`() = runBlocking {
        val results = repo.searchStations("Maison de la RATP")
        results.take(5).forEach { println("${it.name} | ${it.id} | ${it.stopKey}") }
        val hit = results.first { it.stopKey != null && "maison de la ratp" in it.name.lowercase() }
        assertEquals("stop_area:IDFM:73626", hit.id)
        val atStop = repo.getStationBoard(hit.id).directions.filter { it.stopKey == hit.stopKey }
        atStop.forEach { println(it.describe()) }
        assertTrue("63 not at Maison de la RATP", atStop.any { it.line.code == "63" })
    }

    @Test
    fun `traffic lists every rail line with its state`() = runBlocking {
        val overview = traffic.getOverview()
        overview.groups.forEach { g ->
            println("${g.mode}: " + g.lines.joinToString { "${it.line.code}=${it.status} (${it.current.size}/${it.upcoming.size})" })
        }
        val codes = overview.groups.associate { g -> g.mode to g.lines.map { it.line.code } }
        assertEquals(listOf("A", "B", "C", "D", "E"), codes[TransportMode.RER])
        assertTrue("metro 14 missing", "14" in codes[TransportMode.METRO].orEmpty())
        assertTrue("tram T3a missing", "T3a" in codes[TransportMode.TRAM].orEmpty())
    }
}
