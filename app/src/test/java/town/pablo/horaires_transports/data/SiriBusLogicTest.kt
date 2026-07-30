package town.pablo.horaires_transports.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import town.pablo.horaires_transports.data.remote.DisplayInformations
import town.pablo.horaires_transports.data.remote.NavitiaDateTime
import town.pablo.horaires_transports.data.remote.NavitiaLink
import town.pablo.horaires_transports.data.remote.SiriBody
import town.pablo.horaires_transports.data.remote.SiriMonitoredCall
import town.pablo.horaires_transports.data.remote.SiriMonitoredStopVisit
import town.pablo.horaires_transports.data.remote.SiriResponse
import town.pablo.horaires_transports.data.remote.SiriServiceDelivery
import town.pablo.horaires_transports.data.remote.SiriStopMonitoringDelivery
import town.pablo.horaires_transports.data.remote.SiriValue
import town.pablo.horaires_transports.data.remote.SiriVehicleJourney
import town.pablo.horaires_transports.data.remote.StopSchedule
import java.time.LocalDateTime

class SiriBusLogicTest {

    private val now = LocalDateTime.parse("2026-07-30T20:30:00")

    private val bus116 = DisplayInformations(
        direction = "Champigny (Saint-Maur-des-Fossés)",
        code = "116",
        name = "116",
        physicalMode = "Bus",
        commercialMode = "Bus",
    )

    private val rerE = DisplayInformations(
        direction = "Villiers-sur-Marne - Le Plessis-Trévise (Villiers-sur-Marne)",
        code = "E",
        name = "E",
        physicalMode = "RER",
        commercialMode = "RER",
    )

    private fun siri(lineRef: String, dest: String, expected: String) = SiriResponse(
        siri = SiriBody(
            serviceDelivery = SiriServiceDelivery(
                stopMonitoringDelivery = listOf(
                    SiriStopMonitoringDelivery(
                        monitoredStopVisit = listOf(
                            SiriMonitoredStopVisit(
                                vehicleJourney = SiriVehicleJourney(
                                    lineRef = SiriValue(lineRef),
                                    destinationName = listOf(SiriValue(dest)),
                                    monitoredCall = SiriMonitoredCall(expectedDepartureTime = expected),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    @Test
    fun `parseSiri extracts line code and converts UTC to Paris local`() {
        val parsed = parseSiri(siri("STIF:Line::C01145:", "Champigny RER", "2026-07-30T18:36:26.000Z"), now)
        val list = parsed["C01145"]
        assertEquals(1, list?.size)
        // 18:36 UTC == 20:36 Paris (summer, +02:00)
        assertEquals(LocalDateTime.parse("2026-07-30T20:36:26"), list!!.first().time)
        assertEquals("Champigny RER", list.first().destination)
    }

    @Test
    fun `destinationTokens drops accents and stopwords`() {
        val tokens = destinationTokens("Champigny (Saint-Maur-des-Fossés) <RER>")
        assertTrue("champigny" in tokens)
        assertTrue("maur" in tokens)
        assertTrue("fosses" in tokens)
        assertTrue("rer" !in tokens)
        assertTrue("saint" !in tokens)
    }

    @Test
    fun `SIRI realtime overrides theoretical bus times on the matching board`() {
        val live = listOf(
            StopSchedule(
                displayInformations = bus116,
                // Navitia only has a theoretical (base_schedule) time for the bus.
                dateTimes = listOf(
                    NavitiaDateTime(
                        dateTime = "20260730T203400",
                        baseDateTime = "20260730T203400",
                        dataFreshness = "base_schedule",
                    )
                ),
                links = listOf(NavitiaLink(type = "line", id = "line:IDFM:C01145")),
            )
        )
        val siriByLine = parseSiri(siri("STIF:Line::C01145:", "Champigny RER", "2026-07-30T18:36:26.000Z"), now)

        val board = buildStationBoard(
            stationId = "stop_area:IDFM:71718",
            now = now,
            live = live,
            theoretical = emptyList(),
            siriByLine = siriByLine,
        )

        val dir = board.directions.single()
        val dep = dir.upcoming.single()
        assertTrue(dep.isRealtime)
        assertEquals(LocalDateTime.parse("2026-07-30T20:36:26"), dep.time)
        assertEquals(6L, dep.waitMinutes)
        // Single terminus on the board -> destination collapsed into the title (null on the chip).
        assertNull(dep.destination)
    }

    @Test
    fun `mixed terminuses are resolved per passage from terminus links and notes`() {
        val live = listOf(
            StopSchedule(
                displayInformations = rerE,
                dateTimes = listOf(
                    NavitiaDateTime(
                        dateTime = "20260730T203810",
                        baseDateTime = "20260730T203810",
                        dataFreshness = "realtime",
                        links = listOf(NavitiaLink(rel = "terminus", id = "stop_area:IDFM:VIL")),
                    ),
                    NavitiaDateTime(
                        dateTime = "20260730T210810",
                        baseDateTime = "20260730T210810",
                        dataFreshness = "realtime",
                        links = listOf(
                            NavitiaLink(type = "notes", id = "dest:tournan"),
                            NavitiaLink(rel = "terminus", id = "stop_area:IDFM:TOU"),
                        ),
                    ),
                ),
            )
        )

        val board = buildStationBoard(
            stationId = "stop_area:IDFM:71718",
            now = now,
            live = live,
            theoretical = emptyList(),
            terminusNames = mapOf(
                "stop_area:IDFM:VIL" to "Villiers-sur-Marne - Le Plessis-Trévise",
                "stop_area:IDFM:TOU" to "Tournan",
            ),
            noteValues = mapOf("dest:tournan" to "Tournan"),
        )

        val dests = board.directions.single().upcoming.map { it.destination }
        assertEquals(listOf("Villiers-sur-Marne - Le Plessis-Trévise", "Tournan"), dests)
    }

    @Test
    fun `a uniform terminus is not repeated on every passage`() {
        val live = listOf(
            StopSchedule(
                displayInformations = rerE,
                dateTimes = listOf(
                    NavitiaDateTime(
                        dateTime = "20260730T203810",
                        baseDateTime = "20260730T203810",
                        dataFreshness = "realtime",
                        links = listOf(NavitiaLink(rel = "terminus", id = "stop_area:IDFM:VIL")),
                    ),
                    NavitiaDateTime(
                        dateTime = "20260730T205810",
                        baseDateTime = "20260730T205810",
                        dataFreshness = "realtime",
                        links = listOf(NavitiaLink(rel = "terminus", id = "stop_area:IDFM:VIL")),
                    ),
                ),
            )
        )

        val board = buildStationBoard(
            stationId = "stop_area:IDFM:71718",
            now = now,
            live = live,
            theoretical = emptyList(),
            terminusNames = mapOf("stop_area:IDFM:VIL" to "Villiers-sur-Marne - Le Plessis-Trévise"),
        )

        assertTrue(board.directions.single().upcoming.all { it.destination == null })
    }
}
