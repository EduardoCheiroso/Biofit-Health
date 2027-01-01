package com.biofit.health.backup

import com.biofit.health.data.HistoricalSessionInput
import com.biofit.health.data.HistoricalSetInput
import com.biofit.health.data.ProgressionEvaluationInput
import com.biofit.health.data.ProgressionSuggestionEngine
import com.biofit.health.data.ProgressionSuggestionType
import com.biofit.health.data.WarmupCalculator
import com.biofit.health.data.WarmupPreset
import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.RecoveryLogEntity
import com.biofit.health.data.entity.RoutineSetEntity
import com.biofit.health.data.entity.RoutineSetType
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.UserPreferenceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class Stations7And7BTest {

    @Test
    fun warmupCalculator_standardHevyPreset_roundsByIncrement() {
        val sets = WarmupCalculator.calculateWarmupSets(
            workingWeightKg = 100.0,
            preset = WarmupPreset.STANDARD_HEVY,
            minIncrementKg = 2.5,
        )
        assertEquals(3, sets.size)
        assertEquals(40.0, sets[0].weightKg, 0.01)
        assertEquals(10, sets[0].reps)
        assertEquals(60.0, sets[1].weightKg, 0.01)
        assertEquals(6, sets[1].reps)
        assertEquals(80.0, sets[2].weightKg, 0.01)
        assertEquals(3, sets[2].reps)
    }

    @Test
    fun warmupCalculator_oddLoad_roundsToNearest2KgIncrement() {
        val sets = WarmupCalculator.calculateWarmupSets(
            workingWeightKg = 55.0,
            preset = WarmupPreset.LIGHT,
            minIncrementKg = 2.0,
        )
        // 50% de 55 = 27.5 -> 28.0; 75% de 55 = 41.25 -> 42.0
        assertEquals(2, sets.size)
        assertEquals(28.0, sets[0].weightKg, 0.01)
        assertEquals(42.0, sets[1].weightKg, 0.01)
    }

    @Test
    fun warmupCalculator_zeroWeight_returnsEmpty() {
        assertTrue(WarmupCalculator.calculateWarmupSets(0.0).isEmpty())
    }

    @Test
    fun hevyCsvParser_convertsLbsToKg_andParsesSetTypesAndNotes() {
        val csv = """
            title,start_time,end_time,exercise_title,set_index,set_type,weight_lbs,reps,duration_seconds,exercise_notes
            "Push Day","24 Dec 2026, 08:00","24 Dec 2026, 09:00","Bench Press (Barbell)",0,warmup,100,10,,"Aquecimento, leve"
            "Push Day","24 Dec 2026, 08:00","24 Dec 2026, 09:00","Bench Press (Barbell)",1,normal,200,8,,"Aquecimento, leve"
            "Push Day","24 Dec 2026, 08:00","24 Dec 2026, 09:00","Bench Press (Barbell)",2,dropset,150,12,,""
        """.trimIndent()

        val sessions = CsvWorkoutCodec.parseHevyCsv(csv, ZoneOffset.UTC)
        assertEquals(1, sessions.size)
        val session = sessions.first()
        assertEquals("Push Day", session.title)
        assertEquals(1, session.exercises.size)

        val ex = session.exercises.first()
        assertEquals("Bench Press (Barbell)", ex.exerciseTitle)
        assertEquals("Aquecimento, leve", ex.notes)
        assertEquals(3, ex.sets.size)

        // 100 lb -> 45.4 kg; 200 lb -> 90.7 kg
        assertTrue(ex.sets[0].isWarmup)
        assertEquals(45.4, ex.sets[0].weightKg ?: 0.0, 0.1)
        assertEquals(90.7, ex.sets[1].weightKg ?: 0.0, 0.1)
        assertTrue(ex.sets[2].isDropSet)
    }

    @Test
    fun backupSerializer_roundTripPreservesAllDomains_andRejectsInvalidJson() {
        val original = BiofitBackupPayload(
            exportedAt = 1_700_000_000_000L,
            preferences = listOf(UserPreferenceEntity("daily_step_goal", "9500")),
            routineSets = listOf(
                RoutineSetEntity(
                    id = 11L,
                    routineExerciseId = 7L,
                    setIndex = 1,
                    setType = RoutineSetType.WARMUP.name,
                    targetWeightKg = 20.0,
                    targetReps = 12,
                ),
                RoutineSetEntity(
                    id = 12L,
                    routineExerciseId = 7L,
                    setIndex = 2,
                    setType = RoutineSetType.NORMAL.name,
                    targetWeightKg = 40.0,
                    targetReps = 8,
                ),
            ),
            recoveryLogs = listOf(
                RecoveryLogEntity(
                    id = 1L,
                    sessionId = null,
                    recordedAt = 1_700_000_100_000L,
                    painArea = "Ombro",
                    painIntensity = 4,
                    sleepQuality = 4,
                    fatigueLevel = 3,
                    notes = "Leve desconforto",
                )
            ),
            runSessions = listOf(
                RunSessionEntity(
                    id = 2L,
                    startedAt = 1_700_000_200_000L,
                    finishedAt = 1_700_001_700_000L,
                    durationSeconds = 1500,
                    distanceMeters = 5000.0,
                    avgPaceSecondsPerKm = 300,
                    notes = "Rodagem leve",
                )
            ),
            calendarEvents = listOf(
                CalendarEventEntity(
                    id = 3L,
                    eventUid = "biofit-uid-abc@biofit.local",
                    title = "Treino A",
                    dateIso = "2026-12-24",
                    startMinuteOfDay = 480,
                    durationMinutes = 60,
                )
            ),
            deloadWeeks = listOf(DeloadWeekEntity("2026-12-21", "Semana leve", 1_700_000_000_000L)),
            bodyMeasurements = listOf(
                BodyMeasurementEntity(
                    id = 5L,
                    dateIso = "2026-12-24",
                    recordedAt = 1_700_000_300_000L,
                    weightKg = 74.5,
                    waistCm = 82.0,
                    leftArmCm = 35.0,
                    rightArmCm = 35.5,
                    notes = "Jejum",
                )
            ),
            customBodyMetrics = listOf(
                CustomBodyMetricEntity(id = 9L, name = "Dobra tricipital", unit = "mm", createdAt = 1_700_000_300_000L)
            ),
            customBodyMetricValues = listOf(
                CustomBodyMetricValueEntity(id = 10L, metricId = 9L, dateIso = "2026-12-24", recordedAt = 1_700_000_300_000L, value = 12.5)
            ),
            dailySteps = listOf(
                DailyStepEntity("2026-12-24", 10_420, 1_700_000_300_000L)
            ),
        )

        val json = BiofitBackupSerializer.toJsonString(original)
        val restored = BiofitBackupSerializer.fromJsonString(json)

        assertEquals(original.preferences, restored.preferences)
        assertEquals(2, restored.routineSets.size)
        assertEquals(RoutineSetType.WARMUP.name, restored.routineSets[0].setType)
        assertEquals(40.0, restored.routineSets[1].targetWeightKg ?: 0.0, 0.01)
        assertEquals(8, restored.routineSets[1].targetReps)
        assertEquals(original.recoveryLogs.size, restored.recoveryLogs.size)
        assertEquals("Ombro", restored.recoveryLogs.first().painArea)
        assertEquals(5000.0, restored.runSessions.first().distanceMeters, 0.01)
        assertEquals("biofit-uid-abc@biofit.local", restored.calendarEvents.first().eventUid)
        assertEquals("2026-12-21", restored.deloadWeeks.first().weekStartIso)
        assertEquals(74.5, restored.bodyMeasurements.first().weightKg ?: 0.0, 0.01)
        assertEquals("Dobra tricipital", restored.customBodyMetrics.first().name)
        assertEquals(12.5, restored.customBodyMetricValues.first().value, 0.01)
        assertEquals(10_420, restored.dailySteps.first().steps)

        var threw = false
        try {
            BiofitBackupSerializer.fromJsonString("""{"app":"OutroApp","schemaVersion":1}""")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun backupRetentionPolicy_keepsFourLatestAndIgnoresOtherFiles() {
        val candidates = listOf(
            BackupFileCandidate("biofit-backup-2026-11-01-0800.json", 100L),
            BackupFileCandidate("biofit-backup-2026-11-08-0800.json", 200L),
            BackupFileCandidate("biofit-backup-2026-11-15-0800.json", 300L),
            BackupFileCandidate("biofit-backup-2026-11-22-0800.json", 400L),
            BackupFileCandidate("biofit-backup-2026-11-29-0800.json", 500L),
            BackupFileCandidate("biofit-backup-2026-12-06-0800.json", 600L),
            BackupFileCandidate("minha-planilha.csv", 50L), // não gerenciado -> nunca apagar
        )

        val toDelete = BackupRetentionPolicy.selectFilesToDelete(candidates, maxToKeep = 4)
        val deleteNames = toDelete.map { it.name }.toSet()

        assertEquals(2, toDelete.size)
        assertTrue("biofit-backup-2026-11-01-0800.json" in deleteNames)
        assertTrue("biofit-backup-2026-11-08-0800.json" in deleteNames)
        assertFalse("minha-planilha.csv" in deleteNames)
        assertFalse("biofit-backup-2026-12-06-0800.json" in deleteNames)
    }

    @Test
    fun progressionEngine_painMarked_blocksLoadIncreaseSuggestion() {
        val goodSessions = listOf(
            HistoricalSessionInput(
                sessionId = 1L,
                startedAt = 1000L,
                hadPain = false,
                sets = listOf(
                    HistoricalSetInput(weightKg = 60.0, reps = 14),
                    HistoricalSetInput(weightKg = 60.0, reps = 14),
                ),
            ),
            HistoricalSessionInput(
                sessionId = 2L,
                startedAt = 2000L,
                hadPain = true, // Dor marcada no treino recente!
                sets = listOf(
                    HistoricalSetInput(weightKg = 60.0, reps = 14),
                    HistoricalSetInput(weightKg = 60.0, reps = 14),
                ),
            ),
        )

        val suggestion = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.WEIGHT_REPS,
                targetRepsMin = 8,
                targetRepsMax = 12,
                minIncrementKg = 2.0,
                currentExerciseHadPain = false,
                recentCompletedSessions = goodSessions,
            )
        )

        assertEquals(ProgressionSuggestionType.HOLD_PAIN, suggestion.type)
        assertFalse(suggestion.canApply)
    }
}
