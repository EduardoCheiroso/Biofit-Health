package com.biofit.health.calendar

import com.biofit.health.data.entity.CalendarEventEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

/**
 * Regras puras do calendário (Estação 6B):
 * - Identificação de semanas (segunda a domingo) e Semana de Deload
 * - Movimentação de eventos preservando o ID fixo (eventUid)
 * - Repetição semanal simples com novos eventUids estáveis
 * - Construção da grade mensal e da faixa semanal
 */
object CalendarLogic {

    fun generateStableUid(): String = "biofit-${UUID.randomUUID()}@biofit.local"

    /**
     * Retorna a segunda-feira da semana à qual [date] pertence (padrão ISO).
     */
    fun weekStartMonday(date: LocalDate): LocalDate {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }

    fun weekStartKey(date: LocalDate): String = weekStartMonday(date).toString()

    fun isDateInDeloadWeek(date: LocalDate, deloadWeekStartKeys: Set<String>): Boolean {
        return weekStartKey(date) in deloadWeekStartKeys
    }

    /**
     * Move um evento para uma nova data/horário mantendo o mesmo [CalendarEventEntity.eventUid].
     */
    fun moveEvent(
        event: CalendarEventEntity,
        newDate: LocalDate,
        newStartMinuteOfDay: Int?,
        nowMs: Long = System.currentTimeMillis(),
    ): CalendarEventEntity {
        val safeMinute = newStartMinuteOfDay?.coerceIn(0, 23 * 60 + 59)
        return event.copy(
            dateIso = newDate.toString(),
            startMinuteOfDay = safeMinute,
            updatedAt = nowMs,
        )
    }

    /**
     * Gera [additionalWeeks] ocorrências semanais futuras (+7, +14, ... dias) a partir de [source].
     * Cada ocorrência recebe seu próprio [eventUid] fixo para poder ser movida ou exportada sem conflito.
     */
    fun generateWeeklyRepeats(
        source: CalendarEventEntity,
        additionalWeeks: Int,
        uidFactory: () -> String = ::generateStableUid,
        nowMs: Long = System.currentTimeMillis(),
    ): List<CalendarEventEntity> {
        val count = additionalWeeks.coerceIn(0, 12)
        if (count == 0) return emptyList()
        val baseDate = LocalDate.parse(source.dateIso)
        return (1..count).map { weekOffset ->
            source.copy(
                id = 0,
                eventUid = uidFactory(),
                dateIso = baseDate.plusWeeks(weekOffset.toLong()).toString(),
                isCompleted = false,
                createdAt = nowMs,
                updatedAt = nowMs,
            )
        }
    }

    /**
     * Constrói a lista de dias (segunda a domingo) cobrindo o mês [yearMonth] inteiro.
     */
    fun buildMonthGridDates(yearMonth: YearMonth): List<LocalDate> {
        val firstOfMonth = yearMonth.atDay(1)
        val lastOfMonth = yearMonth.atEndOfMonth()
        val gridStart = weekStartMonday(firstOfMonth)
        val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

        val dates = mutableListOf<LocalDate>()
        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            dates.add(cursor)
            cursor = cursor.plusDays(1)
        }
        return dates
    }

    /**
     * Constrói os 7 dias (segunda a domingo) da semana de [referenceDate].
     */
    fun buildWeekDates(referenceDate: LocalDate): List<LocalDate> {
        val monday = weekStartMonday(referenceDate)
        return (0L..6L).map { monday.plusDays(it) }
    }

    fun formatMinuteOfDay(minuteOfDay: Int?): String {
        if (minuteOfDay == null) return "Dia todo"
        val safe = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
    }

    fun parseTimeToMinuteOfDay(input: String): Int? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val parts = trimmed.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}
