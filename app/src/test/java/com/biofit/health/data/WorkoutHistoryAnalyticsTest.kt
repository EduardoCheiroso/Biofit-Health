package com.biofit.health.data

import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.dao.SessionExerciseSearchRow
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.RecoveryLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class WorkoutHistoryAnalyticsTest {

    private fun epoch(date: String, hour: Int = 9): Long =
        LocalDate.parse(date).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun calculateAllTimeStatsAndItems_aggregatesVolumeDurationRecordsAndFilters() {
        val s1Start = epoch("2025-11-10", 8)
        val s2Start = epoch("2026-03-15", 8)

        val sessions = listOf(
            CompletedSessionSummary(
                id = 1L,
                routineNameSnapshot = "Treino A - Peito",
                startedAt = s1Start,
                finishedAt = s1Start + 50 * 60_000L,
                notes = "",
                exerciseCount = 1,
                workingSetCount = 2,
            ),
            CompletedSessionSummary(
                id = 2L,
                routineNameSnapshot = "Treino B - Pernas",
                startedAt = s2Start,
                finishedAt = s2Start + 70 * 60_000L,
                notes = "Ótimo foco",
                exerciseCount = 1,
                workingSetCount = 2,
            ),
        )

        val sets = listOf(
            RecordedSetEntry(
                setId = 1L, sessionId = 1L, exerciseId = 10L, exerciseNameSnapshot = "Supino reto",
                trackingTypeSnapshot = ExerciseTrackingType.WEIGHT_REPS.name, muscleGroupNamePt = "Peito",
                weightKg = 60.0, assistanceKg = null, reps = 10, durationSeconds = null,
                isWarmup = false, recordedAt = s1Start, sessionStartedAt = s1Start,
            ),
            RecordedSetEntry(
                setId = 2L, sessionId = 1L, exerciseId = 10L, exerciseNameSnapshot = "Supino reto",
                trackingTypeSnapshot = ExerciseTrackingType.WEIGHT_REPS.name, muscleGroupNamePt = "Peito",
                weightKg = 60.0, assistanceKg = null, reps = 10, durationSeconds = null,
                isWarmup = false, recordedAt = s1Start, sessionStartedAt = s1Start,
            ),
            RecordedSetEntry(
                setId = 3L, sessionId = 2L, exerciseId = 10L, exerciseNameSnapshot = "Supino reto",
                trackingTypeSnapshot = ExerciseTrackingType.WEIGHT_REPS.name, muscleGroupNamePt = "Peito",
                weightKg = 70.0, assistanceKg = null, reps = 8, durationSeconds = null,
                isWarmup = false, recordedAt = s2Start, sessionStartedAt = s2Start,
            ),
        )

        val exRows = listOf(
            SessionExerciseSearchRow(sessionId = 1L, exerciseNameSnapshot = "Supino reto", hadPain = false),
            SessionExerciseSearchRow(sessionId = 2L, exerciseNameSnapshot = "Agachamento livre", hadPain = true),
        )

        val recoveryLogs = listOf(
            RecoveryLogEntity(id = 1L, sessionId = 1L, recordedAt = s1Start, painArea = "", painIntensity = 0),
        )

        val (stats, items) = WorkoutHistoryCalculator.calculateAllTimeStatsAndItems(
            completedSessions = sessions,
            finishedWorkingSets = sets,
            sessionExercises = exRows,
            recoveryLogs = recoveryLogs,
            zone = ZoneOffset.UTC,
        )

        assertEquals(2, stats.totalWorkouts)
        assertEquals(120L, stats.totalDurationMinutes)
        // Volume: (60*10) + (60*10) + (70*8) = 1200 + 560 = 1760 kg
        assertEquals(1760.0, stats.totalVolumeKg, 0.01)
        assertEquals(3, stats.totalWorkingSets)
        // PRs: s1 (60x10) + s2 (70x8) = 2 PRs
        assertEquals(2, stats.totalRecordsBroken)

        // Ordenado do mais recente para o mais antigo
        assertEquals(2L, items.first().session.id)
        assertTrue(items.first().hasPainRecorded)
        assertFalse(items.last().hasPainRecorded)

        // Filtro por nome de exercício
        val byExercise = WorkoutHistoryCalculator.filterHistoryItems(items, query = "agachamento")
        assertEquals(1, byExercise.size)
        assertEquals(2L, byExercise.first().session.id)

        // Filtro por dor
        val onlyPain = WorkoutHistoryCalculator.filterHistoryItems(items, onlyWithPain = true)
        assertEquals(1, onlyPain.size)
        assertEquals(2L, onlyPain.first().session.id)

        // Filtro por período
        val only2025 = WorkoutHistoryCalculator.filterHistoryItems(items, selectedYearMonth = YearMonth.of(2025, 11))
        assertEquals(1, only2025.size)
        assertEquals(1L, only2025.first().session.id)
    }
}
