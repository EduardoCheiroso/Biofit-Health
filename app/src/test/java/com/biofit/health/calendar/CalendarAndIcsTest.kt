package com.biofit.health.calendar

import com.biofit.health.calendar.integration.CalendarExternalEvent
import com.biofit.health.calendar.integration.IcsGenerator
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CalendarEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class CalendarAndIcsTest {

    @Test
    fun icsGenerator_timedEvent_includesFixedUidDtStartDtEndRruleAndEscaping() {
        val event = CalendarExternalEvent(
            uid = "biofit-fixed-uid-123@biofit.local",
            title = "Treino A, Peito; Tríceps",
            description = "Aquecer 10 min\nCarga moderada\\controlada",
            date = LocalDate.of(2026, 12, 24),
            startMinuteOfDay = 7 * 60 + 30, // 07:30
            durationMinutes = 75, // termina 08:45
            isWeeklyRecurring = true,
        )

        val ics = IcsGenerator.generateIcs(
            events = listOf(event),
            generatedAtUtc = Instant.parse("2026-12-24T12:00:00Z"),
        )

        assertTrue(ics.contains("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.contains("VERSION:2.0\r\n"))
        assertTrue(ics.contains("UID:biofit-fixed-uid-123@biofit.local\r\n"))
        assertTrue(ics.contains("DTSTAMP:20261224T120000Z\r\n"))
        assertTrue(ics.contains("DTSTART:20261224T073000\r\n"))
        assertTrue(ics.contains("DTEND:20261224T084500\r\n"))
        assertTrue(ics.contains("SUMMARY:Treino A\\, Peito\\; Tríceps\r\n"))
        assertTrue(ics.contains("DESCRIPTION:Aquecer 10 min\\nCarga moderada\\\\controlada\r\n"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY\r\n"))
        assertTrue(ics.contains("END:VEVENT\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
    }

    @Test
    fun icsGenerator_allDayEvent_usesDateValueFormat() {
        val event = CalendarExternalEvent(
            uid = "biofit-allday-1@biofit.local",
            title = "Longão 10 km",
            description = "",
            date = LocalDate.of(2026, 12, 27),
            startMinuteOfDay = null,
            durationMinutes = 60,
            isWeeklyRecurring = false,
        )

        val ics = IcsGenerator.generateIcs(
            events = listOf(event),
            generatedAtUtc = Instant.parse("2026-12-24T12:00:00Z"),
        )

        assertTrue(ics.contains("UID:biofit-allday-1@biofit.local\r\n"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20261227\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20261228\r\n"))
        assertFalse(ics.contains("RRULE:"))
    }

    @Test
    fun moveEvent_preservesStableUidAndUpdatesDateAndTime() {
        val original = CalendarEventEntity(
            id = 10L,
            eventUid = "biofit-stable-999@biofit.local",
            type = CalendarEventType.WORKOUT.name,
            title = "Treino B",
            dateIso = "2026-12-24",
            startMinuteOfDay = 480,
            durationMinutes = 60,
        )

        val moved = CalendarLogic.moveEvent(
            event = original,
            newDate = LocalDate.of(2026, 12, 26),
            newStartMinuteOfDay = 18 * 60,
            nowMs = 99999L,
        )

        assertEquals("biofit-stable-999@biofit.local", moved.eventUid)
        assertEquals("2026-12-26", moved.dateIso)
        assertEquals(1080, moved.startMinuteOfDay)
        assertEquals(99999L, moved.updatedAt)
    }

    @Test
    fun generateWeeklyRepeats_createsWeeklyOccurrencesWithDistinctUids() {
        val source = CalendarEventEntity(
            id = 5L,
            eventUid = "biofit-base@biofit.local",
            type = CalendarEventType.RUN.name,
            title = "Rodagem 5 km",
            dateIso = "2026-12-24",
            startMinuteOfDay = 420,
            durationMinutes = 40,
            isCompleted = true,
        )

        var counter = 0
        val repeats = CalendarLogic.generateWeeklyRepeats(
            source = source,
            additionalWeeks = 3,
            uidFactory = { "biofit-copy-${++counter}@biofit.local" },
        )

        assertEquals(3, repeats.size)
        assertEquals("2026-12-31", repeats[0].dateIso)
        assertEquals("2027-01-07", repeats[1].dateIso)
        assertEquals("2027-01-14", repeats[2].dateIso)

        repeats.forEach { copy ->
            assertNotEquals(source.eventUid, copy.eventUid)
            assertFalse(copy.isCompleted)
            assertEquals(0L, copy.id)
        }
    }

    @Test
    fun deloadWeekIdentification_matchesAllDaysOfMarkedWeekOnly() {
        // Quinta-feira 2026-12-24 pertence à semana iniciada na segunda 2026-12-21
        val mondayKey = CalendarLogic.weekStartKey(LocalDate.of(2026, 12, 24))
        assertEquals("2026-12-21", mondayKey)

        val deloadSet = setOf(mondayKey)

        // Segunda a domingo daquela semana -> true
        assertTrue(CalendarLogic.isDateInDeloadWeek(LocalDate.of(2026, 12, 21), deloadSet))
        assertTrue(CalendarLogic.isDateInDeloadWeek(LocalDate.of(2026, 12, 24), deloadSet))
        assertTrue(CalendarLogic.isDateInDeloadWeek(LocalDate.of(2026, 12, 27), deloadSet))

        // Domingo anterior e segunda seguinte -> false
        assertFalse(CalendarLogic.isDateInDeloadWeek(LocalDate.of(2026, 12, 20), deloadSet))
        assertFalse(CalendarLogic.isDateInDeloadWeek(LocalDate.of(2026, 12, 28), deloadSet))
    }
}
