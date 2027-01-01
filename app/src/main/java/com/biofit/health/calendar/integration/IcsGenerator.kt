package com.biofit.health.calendar.integration

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Gerador puro de arquivos iCalendar (.ics / RFC 5545) usando o ID fixo (UID) de cada evento.
 * Isolado neste pacote para facilitar futuras trocas ou ampliações de integração.
 */
object IcsGenerator {

    private const val CRLF = "\r\n"
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val LOCAL_DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val UTC_STAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    fun generateIcs(
        events: List<CalendarExternalEvent>,
        generatedAtUtc: Instant = Instant.now(),
    ): String {
        val dtStamp = UTC_STAMP_FORMAT.format(generatedAtUtc.atOffset(ZoneOffset.UTC))
        val sb = StringBuilder()

        sb.append("BEGIN:VCALENDAR").append(CRLF)
        sb.append("VERSION:2.0").append(CRLF)
        sb.append("PRODID:-//Biofit-Health//Calendario//PT-BR").append(CRLF)
        sb.append("CALSCALE:GREGORIAN").append(CRLF)
        sb.append("METHOD:PUBLISH").append(CRLF)

        events.forEach { event ->
            sb.append("BEGIN:VEVENT").append(CRLF)
            sb.append("UID:").append(escapeText(event.uid)).append(CRLF)
            sb.append("DTSTAMP:").append(dtStamp).append(CRLF)

            if (event.startMinuteOfDay == null) {
                val startStr = DATE_FORMAT.format(event.date)
                val endStr = DATE_FORMAT.format(event.date.plusDays(1))
                sb.append("DTSTART;VALUE=DATE:").append(startStr).append(CRLF)
                sb.append("DTEND;VALUE=DATE:").append(endStr).append(CRLF)
            } else {
                val safeMin = event.startMinuteOfDay.coerceIn(0, 23 * 60 + 59)
                val startDt = LocalDateTime.of(
                    event.date,
                    LocalTime.of(safeMin / 60, safeMin % 60),
                )
                val endDt = startDt.plusMinutes(event.durationMinutes.coerceIn(5, 720).toLong())
                sb.append("DTSTART:").append(LOCAL_DATE_TIME_FORMAT.format(startDt)).append(CRLF)
                sb.append("DTEND:").append(LOCAL_DATE_TIME_FORMAT.format(endDt)).append(CRLF)
            }

            sb.append("SUMMARY:").append(escapeText(event.title)).append(CRLF)
            if (event.description.isNotBlank()) {
                sb.append("DESCRIPTION:").append(escapeText(event.description)).append(CRLF)
            }
            if (event.isWeeklyRecurring) {
                sb.append("RRULE:FREQ=WEEKLY").append(CRLF)
            }
            sb.append("END:VEVENT").append(CRLF)
        }

        sb.append("END:VCALENDAR").append(CRLF)
        return sb.toString()
    }

    /**
     * Escapa caracteres reservados pela RFC 5545 (\, ;, , e quebras de linha).
     */
    fun escapeText(raw: String): String {
        return raw
            .replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
            .replace("\r", "\\n")
            .replace(";", "\\;")
            .replace(",", "\\,")
    }
}
