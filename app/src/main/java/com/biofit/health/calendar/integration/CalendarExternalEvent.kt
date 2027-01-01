package com.biofit.health.calendar.integration

import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CalendarEventType
import com.biofit.health.data.entity.CalendarRecurrence
import java.time.LocalDate

/**
 * Modelo isolado de evento para integração externa (Google Agenda / .ics),
 * desacoplado das entidades do Room e da interface Compose.
 */
data class CalendarExternalEvent(
    val uid: String,
    val title: String,
    val description: String,
    val date: LocalDate,
    val startMinuteOfDay: Int? = null,
    val durationMinutes: Int = 60,
    val isWeeklyRecurring: Boolean = false,
)

fun CalendarEventEntity.toExternalEvent(): CalendarExternalEvent {
    val typeLabel = CalendarEventType.fromName(type).labelPt
    val fullDescription = buildString {
        append("Categoria: ")
        append(typeLabel)
        if (description.isNotBlank()) {
            append("\n")
            append(description.trim())
        }
        append("\nCriado no Biofit-Health")
    }
    return CalendarExternalEvent(
        uid = eventUid,
        title = title,
        description = fullDescription,
        date = LocalDate.parse(dateIso),
        startMinuteOfDay = startMinuteOfDay,
        durationMinutes = durationMinutes.coerceIn(5, 720),
        isWeeklyRecurring = CalendarRecurrence.fromName(recurrenceRule) == CalendarRecurrence.WEEKLY,
    )
}
