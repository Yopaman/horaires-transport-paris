package town.pablo.horaires_transports.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import town.pablo.horaires_transports.data.remote.DisplayInformations
import town.pablo.horaires_transports.data.remote.NavitiaDateTime
import town.pablo.horaires_transports.data.remote.StopSchedule
import town.pablo.horaires_transports.domain.TransportMode
import java.time.LocalDateTime
import java.time.LocalTime

class BoardLogicTest {

    private val metro1 = DisplayInformations(
        direction = "La Défense",
        code = "1",
        name = "1",
        color = "FFCD00",
        textColor = "000000",
        physicalMode = "Métro",
        commercialMode = "Métro",
    )

    private fun dt(value: String) = NavitiaDateTime(dateTime = value, baseDateTime = value, dataFreshness = "base_schedule")
    private fun rt(effective: String, base: String) =
        NavitiaDateTime(dateTime = effective, baseDateTime = base, dataFreshness = "realtime")

    @Test
    fun `first and last of day are derived from the theoretical service day`() {
        val theoretical = listOf(
            StopSchedule(
                displayInformations = metro1,
                // service day 03:00 -> 03:00: morning start, midday, evening, and a past-midnight last
                dateTimes = listOf(
                    dt("20260726T053000"),
                    dt("20260726T120000"),
                    dt("20260726T235000"),
                    dt("20260727T004700"),
                ),
            )
        )
        val live = listOf(
            StopSchedule(
                displayInformations = metro1,
                dateTimes = listOf(rt("20260726T140300", "20260726T140200"), rt("20260726T141100", "20260726T141000")),
            )
        )

        val board = buildStationBoard("stop_area:IDFM:71517", LocalDateTime.parse("2026-07-26T14:00:00"), live, theoretical)

        assertEquals(1, board.directions.size)
        val dir = board.directions.first()
        assertEquals(TransportMode.METRO, dir.line.mode)
        assertEquals(LocalTime.of(5, 30), dir.firstOfDay)
        assertEquals(LocalTime.of(0, 47), dir.lastOfDay)
        assertEquals(2, dir.upcoming.size)
        assertTrue(dir.upcoming.all { !it.isLastOfDay && !it.isFirstOfDay })
        assertEquals(3L, dir.upcoming.first().waitMinutes) // 14:03 - 14:00
        assertTrue(dir.upcoming.first().isRealtime)
    }

    @Test
    fun `a departure matching the day's last passage is flagged`() {
        val theoretical = listOf(
            StopSchedule(
                displayInformations = metro1,
                dateTimes = listOf(dt("20260726T053000"), dt("20260727T004700")),
            )
        )
        val live = listOf(
            StopSchedule(
                displayInformations = metro1,
                dateTimes = listOf(rt("20260727T004800", "20260727T004700")), // realtime slightly late; base == last
            )
        )

        val board = buildStationBoard(
            "stop_area:IDFM:71517",
            LocalDateTime.parse("2026-07-27T00:40:00"),
            live,
            theoretical,
        )

        val last = board.directions.first().upcoming.first()
        assertTrue(last.isLastOfDay)
        assertFalse(last.isFirstOfDay)
    }

    @Test
    fun `numeric metro lines sort before lettered lines`() {
        assertTrue(naturalLineKey("2") < naturalLineKey("13"))
        assertTrue(naturalLineKey("14") < naturalLineKey("A"))
    }
}
