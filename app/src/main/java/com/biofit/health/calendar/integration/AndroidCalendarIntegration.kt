package com.biofit.health.calendar.integration

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Contrato de integração externa do calendário (sem sincronização automática nesta versão).
 */
interface CalendarIntegrationGateway {
    fun buildInsertIntent(
        event: CalendarExternalEvent,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Intent

    fun openExternalCalendarInsert(
        context: Context,
        event: CalendarExternalEvent,
    ): Boolean

    fun exportToIcs(events: List<CalendarExternalEvent>): String
}

/**
 * Implementação Android padrão usando Intent ACTION_INSERT (CalendarContract) —
 * abre o Google Agenda (ou app de agenda padrão) preenchido, sem login e sem permissões.
 */
object AndroidCalendarIntegration : CalendarIntegrationGateway {

    override fun buildInsertIntent(
        event: CalendarExternalEvent,
        zoneId: ZoneId,
    ): Intent {
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, event.title)
            .putExtra(CalendarContract.Events.DESCRIPTION, event.description)

        if (event.startMinuteOfDay == null) {
            val beginMs = event.date.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endMs = event.date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            intent.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
            intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
        } else {
            val safeMin = event.startMinuteOfDay.coerceIn(0, 23 * 60 + 59)
            val startDt = LocalDateTime.of(
                event.date,
                LocalTime.of(safeMin / 60, safeMin % 60),
            )
            val endDt = startDt.plusMinutes(event.durationMinutes.coerceIn(5, 720).toLong())
            val beginMs = startDt.atZone(zoneId).toInstant().toEpochMilli()
            val endMs = endDt.atZone(zoneId).toInstant().toEpochMilli()
            intent.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
            intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
        }

        if (event.isWeeklyRecurring) {
            intent.putExtra(CalendarContract.Events.RRULE, "FREQ=WEEKLY")
        }

        return intent
    }

    override fun openExternalCalendarInsert(
        context: Context,
        event: CalendarExternalEvent,
    ): Boolean {
        val intent = buildInsertIntent(event)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    override fun exportToIcs(events: List<CalendarExternalEvent>): String {
        return IcsGenerator.generateIcs(events)
    }
}
