package com.biofit.health.data

import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.ProgressionStepEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class YearReviewCalculatorTest {

    private fun epoch(date: String, hour: Int = 9): Long =
        LocalDate.parse(date).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun calculate_computesVolumeStepsMostActiveMonthTopExercisesStreakAndSeparatesYears() {
        // Treinos em 2025 (não devem vazar para 2026)
        val s2025 = epoch("2025-12-15") // segunda-feira

        // Treinos em 2026: 3 semanas seguidas em Março (segunda-feira em todas!) + 1 treino em Abril
        val s2026a = epoch("2026-03-02") // segunda
        val s2026b = epoch("2026-03-09") // segunda
        val s2026c = epoch("2026-03-16") // segunda
        val s2026d = epoch("2026-04-06") // segunda (pula semanas -> streak máximo = 3)

        val sessions = listOf(
            CompletedSessionSummary(1L, "Treino 2025", s2025, s2025 + 60 * 60_000L, "", 1, 2),
            CompletedSessionSummary(2L, "Treino A", s2026a, s2026a + 60 * 60_000L, "", 2, 4),
            CompletedSessionSummary(3L, "Treino B", s2026b, s2026b + 45 * 60_000L, "", 2, 3),
            CompletedSessionSummary(4L, "Treino A", s2026c, s2026c + 60 * 60_000L, "", 2, 4),
            CompletedSessionSummary(5L, "Treino C", s2026d, s2026d + 30 * 60_000L, "", 1, 2),
        )

        val sets = listOf(
            // 2025
            RecordedSetEntry(1L, 1L, 10L, "Supino reto", ExerciseTrackingType.WEIGHT_REPS.name, "Peito", 50.0, null, 10, null, false, s2025, s2025),
            // 2026 - Supino reto (3 séries, evolui de 60kg para 80kg)
            RecordedSetEntry(2L, 2L, 10L, "Supino reto", ExerciseTrackingType.WEIGHT_REPS.name, "Peito", 60.0, null, 10, null, false, s2026a, s2026a),
            RecordedSetEntry(3L, 3L, 10L, "Supino reto", ExerciseTrackingType.WEIGHT_REPS.name, "Peito", 70.0, null, 10, null, false, s2026b, s2026b),
            RecordedSetEntry(4L, 4L, 10L, "Supino reto", ExerciseTrackingType.WEIGHT_REPS.name, "Peito", 80.0, null, 10, null, false, s2026c, s2026c),
            // 2026 - Agachamento (2 séries)
            RecordedSetEntry(5L, 2L, 11L, "Agachamento livre", ExerciseTrackingType.WEIGHT_REPS.name, "Pernas", 100.0, null, 8, null, false, s2026a, s2026a),
            RecordedSetEntry(6L, 4L, 11L, "Agachamento livre", ExerciseTrackingType.WEIGHT_REPS.name, "Pernas", 110.0, null, 8, null, false, s2026c, s2026c),
            // 2026 - Prancha (1 série calistenia)
            RecordedSetEntry(7L, 5L, 12L, "Prancha abdominal", ExerciseTrackingType.TIME_SECONDS.name, "Core", null, null, null, 90, false, s2026d, s2026d),
            // Aquecimento (deve ser ignorado)
            RecordedSetEntry(8L, 2L, 10L, "Supino reto", ExerciseTrackingType.WEIGHT_REPS.name, "Peito", 30.0, null, 15, null, true, s2026a, s2026a),
        )

        val dailySteps = listOf(
            DailyStepEntity("2025-12-31", 12_000, 100L),
            DailyStepEntity("2026-03-02", 8_500, 200L),
            DailyStepEntity("2026-03-09", 14_200, 300L),
            DailyStepEntity("2026-04-06", 6_300, 400L),
        )

        val runs = listOf(
            RunSessionEntity(1L, s2025, s2025 + 1800_000L, 1800, 10_000.0, 300, "2025"),
            RunSessionEntity(2L, s2026a, s2026a + 1800_000L, 1800, 5_000.0, 360, ""),
            RunSessionEntity(3L, s2026c, s2026c + 2400_000L, 2400, 8_200.0, 292, ""),
        )

        val calSteps = listOf(
            ProgressionStepEntity(1L, 1L, 0, "Flexão na parede", "3x15", "REPS_ONLY", null, true, ""),
            ProgressionStepEntity(2L, 1L, 1, "Flexão inclinada", "3x12", "REPS_ONLY", null, false, ""),
        )

        val deloads = listOf(
            DeloadWeekEntity("2025-11-10", "Deload 2025", 10L),
            DeloadWeekEntity("2026-03-23", "Deload 2026", 20L),
        )

        val review2026 = YearReviewCalculator.calculate(
            targetYear = 2026,
            completedSessions = sessions,
            finishedWorkingSets = sets,
            dailySteps = dailySteps,
            runSessions = runs,
            progressionSteps = calSteps,
            deloadWeeks = deloads,
            weightUnit = WeightUnit.KG,
            currentYear = 2026,
            zone = ZoneOffset.UTC,
        )

        // Separação entre anos
        assertEquals(listOf(2026, 2025), review2026.availableYears)
        assertEquals(4, review2026.totalWorkouts)
        assertEquals(195L, review2026.totalMinutesTrained) // 60 + 45 + 60 + 30
        assertEquals("Março", review2026.mostActiveMonthName)
        assertEquals(3, review2026.mostActiveMonthWorkouts)
        assertEquals("Segunda-feira", review2026.favoriteWeekdayName)
        assertEquals(4, review2026.favoriteWeekdayWorkouts)
        assertEquals(3, review2026.longestWeeklyStreakInYear)

        // Volume 2026: (60*10) + (70*10) + (80*10) + (100*8) + (110*8) = 2100 + 1680 = 3780 kg
        assertEquals(3780.0, review2026.totalVolumeKg, 0.01)
        assertEquals(6, review2026.totalWorkingSets)
        assertEquals(46, review2026.totalReps)
        assertNotNull(review2026.funVolumeComparison)

        // Top 3 exercícios
        assertEquals(3, review2026.topExercises.size)
        assertEquals("Supino reto", review2026.topExercises[0].exerciseName)
        assertEquals(3, review2026.topExercises[0].setsCount)
        assertEquals("Agachamento livre", review2026.topExercises[1].exerciseName)
        assertEquals("Peito", review2026.topMuscleGroupName)

        // PRs em 2026: Supino (60, 70, 80 -> 3), Agachamento (100, 110 -> 2), Prancha (90s -> 1) = 6
        assertEquals(6, review2026.personalRecordsBrokenInYear)
        assertNotNull(review2026.biggestProgressHighlight)
        assertEquals("Supino reto", review2026.biggestProgressHighlight?.exerciseName)

        // Passos em 2026: 8500 + 14200 + 6300 = 29000 (12000 de 2025 não entra)
        assertEquals(29_000L, review2026.totalStepsInYear)
        assertEquals("2026-03-09", review2026.bestStepDay?.dateIso)
        assertEquals(14_200, review2026.bestStepDay?.steps)

        // Corrida em 2026: 5.0 + 8.2 = 13.2 km, maior = 8.2 km
        assertEquals(2, review2026.totalRunsCount)
        assertEquals(13.2, review2026.totalRunDistanceKm, 0.01)
        assertEquals(8.2, review2026.longestRunKm, 0.01)

        // Calistenia e Deload
        assertEquals(1, review2026.completedCalisthenicsStepsCount)
        assertEquals(1, review2026.bestCalisthenicsMarks.size)
        assertEquals("Prancha abdominal", review2026.bestCalisthenicsMarks.first().exerciseName)
        assertEquals(1, review2026.deloadWeeksCount)

        // Ano sem dados omite categorias vazias
        val review2024 = YearReviewCalculator.calculate(
            targetYear = 2024,
            completedSessions = sessions,
            finishedWorkingSets = sets,
            dailySteps = dailySteps,
            runSessions = runs,
            progressionSteps = calSteps,
            deloadWeeks = deloads,
            currentYear = 2026,
            zone = ZoneOffset.UTC,
        )
        assertFalse(review2024.hasAnyData)
        assertFalse(review2024.hasWorkoutData)
        assertFalse(review2024.hasStepsOrRunData)
        assertTrue(review2024.topExercises.isEmpty())
    }

    @Test
    fun resolvePresentation_usesSoFarInJanToNovAndOfficialRetrospectiveInDecemberOrPastYears() {
        // Ano atual em janeiro..novembro -> "O que foi feito até agora?" com subtítulo de dezembro
        val janPresentation = YearReviewCalculator.resolvePresentation(
            selectedYear = 2026,
            today = LocalDate.of(2026, 1, 15),
        )
        assertEquals(YearReviewMode.SO_FAR, janPresentation.mode)
        assertEquals("O que foi feito até agora?", janPresentation.title)
        assertNotNull(janPresentation.subtitle)
        assertTrue(janPresentation.subtitle!!.contains("dezembro", ignoreCase = true))

        val novPresentation = YearReviewCalculator.resolvePresentation(
            selectedYear = 2026,
            today = LocalDate.of(2026, 11, 30),
        )
        assertEquals(YearReviewMode.SO_FAR, novPresentation.mode)
        assertEquals("O que foi feito até agora?", novPresentation.title)
        assertNotNull(novPresentation.subtitle)

        // Ano atual em dezembro -> "Retrospectiva de <ano>"
        val decPresentation = YearReviewCalculator.resolvePresentation(
            selectedYear = 2026,
            today = LocalDate.of(2026, 12, 1),
        )
        assertEquals(YearReviewMode.OFFICIAL_RETROSPECTIVE, decPresentation.mode)
        assertEquals("Retrospectiva de 2026", decPresentation.title)
        assertNull(decPresentation.subtitle)

        // Ano anterior já encerrado (mesmo estando em jan..nov) -> "Retrospectiva de <ano>"
        val pastYearPresentation = YearReviewCalculator.resolvePresentation(
            selectedYear = 2025,
            today = LocalDate.of(2026, 5, 10),
        )
        assertEquals(YearReviewMode.OFFICIAL_RETROSPECTIVE, pastYearPresentation.mode)
        assertEquals("Retrospectiva de 2025", pastYearPresentation.title)
        assertNull(pastYearPresentation.subtitle)
    }
}
