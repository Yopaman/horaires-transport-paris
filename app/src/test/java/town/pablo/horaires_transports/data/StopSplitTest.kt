package town.pablo.horaires_transports.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import town.pablo.horaires_transports.data.local.FavoriteLine
import town.pablo.horaires_transports.data.remote.DisplayInformations
import town.pablo.horaires_transports.data.remote.NavitiaCode
import town.pablo.horaires_transports.data.remote.NavitiaDateTime
import town.pablo.horaires_transports.data.remote.NavitiaLink
import town.pablo.horaires_transports.data.remote.NavitiaStopPointRef
import town.pablo.horaires_transports.data.remote.StopSchedule
import town.pablo.horaires_transports.domain.Station
import java.time.LocalDateTime

/** Several bus stops inside one stop_area (Val de Fontenay, Gare de Lyon). */
class StopSplitTest {

    private val now = LocalDateTime.parse("2026-11-27T14:30:00")

    private val bus116 = DisplayInformations(
        direction = "Champigny (Saint-Maur-des-Fossés)",
        code = "116",
        name = "116",
        physicalMode = "Bus",
        commercialMode = "Bus",
    )

    private fun stop(quay: String, name: String, place: String) = NavitiaStopPointRef(
        id = "stop_point:IDFM:$quay",
        name = name,
        codes = listOf(NavitiaCode("netex_monomodal_stopplace", place)),
    )

    private fun schedule(stop: NavitiaStopPointRef, vararg times: String) = StopSchedule(
        displayInformations = bus116,
        dateTimes = times.map { NavitiaDateTime(dateTime = it, baseDateTime = it, dataFreshness = "base_schedule") },
        links = listOf(NavitiaLink(type = "line", id = "line:IDFM:C01145")),
        stopPoint = stop,
    )

    private val rerStop = stop("21175", "Val de Fontenay RER", "monomodalStopPlace:1")
    private val bobetStop = stop("22593", "Val de Fontenay - Louison Bobet", "monomodalStopPlace:2")

    private val live = listOf(
        schedule(rerStop, "20261127T143500", "20261127T150100"),
        schedule(bobetStop, "20261127T143700", "20261127T150300"),
    )

    @Test
    fun `the same bus at two stops of a station gives two boards, not doubled times`() {
        val boards = buildStationBoard("stop_area:IDFM:71718", now, live, emptyList()).directions
        assertEquals(2, boards.size)
        boards.forEach { assertEquals(2, it.upcoming.size) }
        assertEquals(
            setOf("Val de Fontenay RER", "Val de Fontenay - Louison Bobet"),
            boards.mapNotNull { it.stopName }.toSet(),
        )
    }

    @Test
    fun `quays of one stop place merge even when named differently`() {
        // Gare de Lyon: the 63's quay is named "Gare de Lyon" but belongs to Maison de la RATP.
        val a = stop("427372", "Gare de Lyon", "monomodalStopPlace:473219")
        val b = stop("463580", "Gare de Lyon - Maison de la RATP", "monomodalStopPlace:473219")
        val boards = buildStationBoard(
            "stop_area:IDFM:73626", now,
            listOf(schedule(a, "20261127T143500"), schedule(b, "20261127T144000")),
            emptyList(),
        ).directions
        assertEquals(1, boards.size)
        assertEquals(2, boards.single().upcoming.size)
        // A single stop at the station: no label needed.
        assertNull(boards.single().stopName)
    }

    @Test
    fun `SIRI passages go to the board of their quay`() {
        val siri = mapOf(
            "C01145" to listOf(
                SiriDeparture("C01145", "Gare de Champigny - Saint-Maur", LocalDateTime.parse("2026-11-27T14:39:00"), "21175"),
                SiriDeparture("C01145", "Gare de Champigny - Saint-Maur", LocalDateTime.parse("2026-11-27T14:41:00"), "22593"),
            ),
        )
        val boards = buildStationBoard("stop_area:IDFM:71718", now, live, emptyList(), siriByLine = siri).directions
        val byStop = boards.associateBy { it.stopName }
        assertEquals(listOf(9L), byStop.getValue("Val de Fontenay RER").upcoming.map { it.waitMinutes })
        assertEquals(listOf(11L), byStop.getValue("Val de Fontenay - Louison Bobet").upcoming.map { it.waitMinutes })
    }

    @Test
    fun `a favourite saved before the split still finds a board`() {
        val boards = buildStationBoard("stop_area:IDFM:71718", now, live, emptyList()).directions
        val legacy = FavoriteLine(
            id = "stop_area:IDFM:71718|116|Bus|${bus116.direction}",
            stationId = "stop_area:IDFM:71718",
            stationName = "Val de Fontenay",
            lineKey = boards.first().line.key,
            lineCode = "116",
            lineColor = 0,
            lineTextColor = 0,
            mode = "BUS",
            direction = bus116.direction,
            addedAt = 0,
        )
        val exact = FavoritesRepository.fromBoard("stop_area:IDFM:71718", "Val de Fontenay", boards[1])
        val matched = FavoritesRepository.matchBoards(listOf(legacy, exact), boards)
        assertEquals(boards[1], matched[exact])
        // The legacy row takes the other, unclaimed stop.
        assertEquals(boards[0], matched[legacy])
    }

    @Test
    fun `a stop hit matching the whole query is listed before stations`() {
        val areas = listOf(Station("stop_area:IDFM:73624", "Le Vert de Maisons"))
        val stops = listOf(
            Station("stop_area:IDFM:73626", "Gare de Lyon - Maison de la RATP", stopKey = "monomodalStopPlace:473219"),
            Station("stop_area:IDFM:73626", "Gare de Lyon - Maison de la RATP", stopKey = "monomodalStopPlace:473219"),
        )
        val merged = mergeSearchResults("Maison de la RATP", areas, stops)
        assertEquals(listOf("Gare de Lyon - Maison de la RATP", "Le Vert de Maisons"), merged.map { it.name })
        assertTrue(merged.first().stopKey != null)
    }
}
