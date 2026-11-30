package town.pablo.horaires_transports.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import town.pablo.horaires_transports.data.remote.BulkDisruption
import town.pablo.horaires_transports.data.remote.BulkImpactedObject
import town.pablo.horaires_transports.data.remote.BulkLine
import town.pablo.horaires_transports.data.remote.BulkPeriod
import town.pablo.horaires_transports.data.remote.DisruptionsBulkResponse
import town.pablo.horaires_transports.data.remote.NavitiaLine
import town.pablo.horaires_transports.domain.TrafficStatus
import town.pablo.horaires_transports.domain.TransportMode
import java.time.LocalDateTime

class TrafficLogicTest {

    private val now = LocalDateTime.of(2026, 11, 30, 18, 0)

    private fun line(id: String, code: String) = NavitiaLine(id = id, code = code, name = code, color = "3C91DC", textColor = "FFFFFF")

    private fun disruption(id: String, severity: String, cause: String, begin: String, end: String) =
        BulkDisruption(id = id, severity = severity, cause = cause, title = id, applicationPeriods = listOf(BulkPeriod(begin, end)))

    private fun impacts(lineId: String, type: String, vararg ids: String) =
        BulkLine(id = lineId, impactedObjects = listOf(BulkImpactedObject(type = type, id = "x", disruptionIds = ids.toList())))

    @Test
    fun `status follows the worst active disruption, works and ended ones`() {
        val lines = mapOf(
            TransportMode.RER to listOf(
                line("line:B", "B"), line("line:A", "A"), line("line:C", "C"), line("line:D", "D"), line("line:E", "E"),
                line("line:H", "H"),
            ),
        )
        val bulk = DisruptionsBulkResponse(
            disruptions = listOf(
                disruption("blocked-now", "BLOQUANTE", "PERTURBATION", "20261130T170000", "20261130T190000"),
                disruption("disrupted-now", "PERTURBEE", "PERTURBATION", "20261130T170000", "20261130T190000"),
                disruption("works-later", "BLOQUANTE", "TRAVAUX", "20261130T233500", "20261201T030000"),
                disruption("station-closed", "BLOQUANTE", "TRAVAUX", "20261130T050000", "20261231T020000"),
                disruption("ended", "BLOQUANTE", "PERTURBATION", "20261129T170000", "20261129T190000"),
            ),
            lines = listOf(
                impacts("line:A", "line", "blocked-now", "disrupted-now"),
                // Stop-level impacts count for the line too.
                impacts("line:B", "stop_point", "disrupted-now"),
                impacts("line:C", "line", "works-later"),
                impacts("line:D", "line", "ended"),
                impacts("line:H", "stop_point", "station-closed"),
            ),
        )
        val group = buildTrafficOverview(lines, bulk, now).groups.single()
        val byCode = group.lines.associateBy { it.line.code }
        assertEquals(listOf("A", "B", "C", "D", "E", "H"), group.lines.map { it.line.code })
        assertEquals(TrafficStatus.BLOCKED, byCode.getValue("A").status)
        assertEquals(listOf("blocked-now", "disrupted-now"), byCode.getValue("A").current.map { it.id })
        assertEquals(TrafficStatus.DISRUPTED, byCode.getValue("B").status)
        assertEquals(TrafficStatus.WORKS, byCode.getValue("C").status)
        assertEquals(listOf("works-later"), byCode.getValue("C").upcoming.map { it.id })
        assertEquals(TrafficStatus.NORMAL, byCode.getValue("D").status)
        assertTrue(byCode.getValue("D").current.isEmpty() && byCode.getValue("D").upcoming.isEmpty())
        assertEquals(TrafficStatus.NORMAL, byCode.getValue("E").status)
        // One closed station doesn't interrupt the line.
        assertEquals(TrafficStatus.WORKS, byCode.getValue("H").status)
        assertEquals(listOf("station-closed"), byCode.getValue("H").current.map { it.id })
    }

    @Test
    fun `lines sort naturally`() {
        val metro = listOf("10", "3B", "1", "3", "14", "7B", "7").sortedBy(::lineSortKey)
        assertEquals(listOf("1", "3", "3B", "7", "7B", "10", "14"), metro)
        val tram = listOf("T10", "T3b", "T1", "T3a", "T2").sortedBy(::lineSortKey)
        assertEquals(listOf("T1", "T2", "T3a", "T3b", "T10"), tram)
    }
}
