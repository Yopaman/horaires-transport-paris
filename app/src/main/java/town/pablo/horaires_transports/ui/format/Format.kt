package town.pablo.horaires_transports.ui.format

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val HHmm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun LocalTime.hhmm(): String = format(HHmm)
fun LocalDateTime.hhmm(): String = format(HHmm)

/** Countdown label: "0" (à quai) is handled by the caller; otherwise whole minutes. */
fun waitMinutesLabel(minutes: Long): String = if (minutes <= 0) "0" else minutes.toString()
