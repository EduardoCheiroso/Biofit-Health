package com.biofit.health.backup

import com.biofit.health.data.ExerciseCatalogSearchEngine
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.entity.ExerciseTrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.abs

class UnifiedImportAndCsvRoundTripTest {

    @Test
    fun detectImportFormat_distinguishesJsonV1V2V3_biofitCsv_hevyCsv_andUnknown() {
        val jsonV1 = """{"app":"Biofit-Health","schemaVersion":1,"exportedAt":1700000000000}"""
        val jsonV2 = """{"app":"Biofit-Health","schemaVersion":2,"exportedAt":1700000000000}"""
        val jsonV3 = BiofitBackupSerializer.toJsonString(BiofitBackupPayload(schemaVersion = 3))

        assertEquals(ImportFileFormat.BIOFIT_BACKUP_JSON, CsvWorkoutCodec.detectImportFormat(jsonV1))
        assertEquals(ImportFileFormat.BIOFIT_BACKUP_JSON, CsvWorkoutCodec.detectImportFormat(jsonV2))
        assertEquals(ImportFileFormat.BIOFIT_BACKUP_JSON, CsvWorkoutCodec.detectImportFormat(jsonV3))
        assertEquals(ImportFileFormat.BIOFIT_BACKUP_JSON, CsvWorkoutCodec.detectImportFormat("\uFEFF$jsonV2"))

        val biofitCsv = """
            date,routine,exercise,set_number,set_type,weight_kg,reps,duration_seconds,notes
            2026-12-24T08:00:00,Treino A,Supino Reto,1,normal,60.00,10,,Boa execução
        """.trimIndent()
        val biofitCsvSemicolon = biofitCsv.replace(',', ';')
        assertEquals(ImportFileFormat.BIOFIT_CSV, CsvWorkoutCodec.detectImportFormat(biofitCsv))
        assertEquals(ImportFileFormat.BIOFIT_CSV, CsvWorkoutCodec.detectImportFormat("\uFEFF$biofitCsvSemicolon"))

        val hevyCsv = """
            "title","start_time","end_time","description","exercise_title","set_index","set_type","weight_kg","reps","duration_seconds"
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:37","","Agachamento",0,"normal",80,8,
        """.trimIndent()
        assertEquals(ImportFileFormat.HEVY_CSV, CsvWorkoutCodec.detectImportFormat(hevyCsv))

        assertEquals(ImportFileFormat.UNKNOWN, CsvWorkoutCodec.detectImportFormat(""))
        assertEquals(ImportFileFormat.UNKNOWN, CsvWorkoutCodec.detectImportFormat("   "))
        assertEquals(ImportFileFormat.UNKNOWN, CsvWorkoutCodec.detectImportFormat("""{"app":"OutroApp","schemaVersion":2}"""))
        assertEquals(ImportFileFormat.UNKNOWN, CsvWorkoutCodec.detectImportFormat("{json quebrado"))
        assertEquals(ImportFileFormat.UNKNOWN, CsvWorkoutCodec.detectImportFormat("col1,col2,col3\n1,2,3"))
        assertEquals(ImportFileFormat.UNKNOWN, CsvWorkoutCodec.detectImportFormat("texto qualquer sem formato"))
    }

    @Test
    fun biofitCsv_roundTripExportAndReimport_preservesSessionsSetsAndAvoidsDuplicates() {
        val zone = ZoneOffset.UTC
        val t1 = LocalDateTime.of(2026, 12, 24, 8, 30, 0)
        val t2 = LocalDateTime.of(2026, 12, 25, 17, 15, 0)

        val exportedRows = listOf(
            ExportWorkoutCsvRow(
                sessionDateIso = t1.toString(),
                routineName = "Treino A - Superiores",
                exerciseName = "Supino Reto (Barra)",
                setNumber = 1,
                setType = "warmup",
                weightKg = 40.0,
                reps = 12,
                durationSeconds = null,
                notes = "Aquecimento, controlado",
            ),
            ExportWorkoutCsvRow(
                sessionDateIso = t1.toString(),
                routineName = "Treino A - Superiores",
                exerciseName = "Supino Reto (Barra)",
                setNumber = 2,
                setType = "normal",
                weightKg = 72.5,
                reps = 8,
                durationSeconds = null,
                notes = "Aquecimento, controlado",
            ),
            ExportWorkoutCsvRow(
                sessionDateIso = t1.toString(),
                routineName = "Treino A - Superiores",
                exerciseName = "Prancha frontal",
                setNumber = 1,
                setType = "normal",
                weightKg = null,
                reps = null,
                durationSeconds = 60,
                notes = "Core firme",
            ),
            ExportWorkoutCsvRow(
                sessionDateIso = t2.toString(),
                routineName = "Calistenia e Piscina",
                exerciseName = "Flexão de braços",
                setNumber = 1,
                setType = "failure",
                weightKg = null,
                reps = 20,
                durationSeconds = null,
                notes = "",
            ),
            ExportWorkoutCsvRow(
                sessionDateIso = t2.toString(),
                routineName = "Calistenia e Piscina",
                exerciseName = "Natação Crawl (Livre)",
                setNumber = 1,
                setType = "normal",
                weightKg = null,
                reps = 100,
                durationSeconds = 95,
                notes = "100m",
            ),
        )

        val csv = CsvWorkoutCodec.exportBiofitCsv(exportedRows)
        assertEquals(ImportFileFormat.BIOFIT_CSV, CsvWorkoutCodec.detectImportFormat(csv))

        val parsed = CsvWorkoutCodec.parseBiofitCsvDetailed(csv, zone)
        assertEquals(0, parsed.skippedIncompatibleRows)
        assertEquals(2, parsed.sessions.size)

        val s1 = parsed.sessions[0]
        assertEquals("Treino A - Superiores", s1.title)
        assertEquals(t1.atZone(zone).toInstant().toEpochMilli(), s1.startedAtMs)
        assertEquals(2, s1.exercises.size)

        val supino = s1.exercises[0]
        assertEquals("Supino Reto (Barra)", supino.exerciseTitle)
        assertEquals("Aquecimento, controlado", supino.notes)
        assertEquals(2, supino.sets.size)
        assertTrue(supino.sets[0].isWarmup)
        assertEquals(40.0, supino.sets[0].weightKg ?: 0.0, 0.01)
        assertEquals(12, supino.sets[0].reps)
        assertFalse(supino.sets[1].isWarmup)
        assertEquals(72.5, supino.sets[1].weightKg ?: 0.0, 0.01)
        assertEquals(8, supino.sets[1].reps)

        val prancha = s1.exercises[1]
        assertEquals(60, prancha.sets[0].durationSeconds)

        val s2 = parsed.sessions[1]
        assertEquals("Calistenia e Piscina", s2.title)
        assertEquals(t2.atZone(zone).toInstant().toEpochMilli(), s2.startedAtMs)
        assertTrue(s2.exercises[0].sets[0].reachedFailure)
        assertEquals(20, s2.exercises[0].sets[0].reps)
        assertEquals(100, s2.exercises[1].sets[0].reps)
        assertEquals(95, s2.exercises[1].sets[0].durationSeconds)

        // Simula segunda importação sobre sessões já importadas: todas devem ser detectadas como duplicadas
        val existingSnapshots = parsed.sessions.map { it.title to it.startedAtMs }
        val secondPass = CsvWorkoutCodec.parseBiofitCsvDetailed(csv, zone)
        assertEquals(0, secondPass.skippedIncompatibleRows)
        val duplicateCount = secondPass.sessions.count { candidate ->
            existingSnapshots.any { (title, startedAt) ->
                title.equals(candidate.title, ignoreCase = true) &&
                    abs(startedAt - candidate.startedAtMs) <= 60_000L
            }
        }
        assertEquals(parsed.sessions.size, duplicateCount)
    }

    @Test
    fun swimmingHelpers_excludeExclusiveSwimmingFromExercisesTab_whileKeepingTafAndAllInSwimmingTab() {
        val crawlOnly = ExerciseWithMuscle(
            id = 1L,
            externalId = "biofit_swim_freestyle",
            namePt = "Natação Crawl (Livre)",
            nameEn = "Freestyle Swimming",
            primaryMuscleGroupId = "cardio_aquatic",
            primaryMuscleNamePt = "Cardio / Aquático",
            secondaryMusclesPt = "",
            equipmentPt = "Piscina",
            categoryPt = "Cardio",
            trackingType = ExerciseTrackingType.TIME_SECONDS.name,
            minIncrementKg = null,
            instructions = "",
            technicalNotes = "",
            isFavorite = false,
            tags = "Natação",
            isCustom = false,
            isArchived = false,
        )
        val tafSwim = crawlOnly.copy(
            id = 2L,
            externalId = "biofit_taf_swim_50m",
            namePt = "Natação 50m (TAF)",
            tags = "TAF, Natação",
        )
        val benchPress = crawlOnly.copy(
            id = 3L,
            externalId = "bench",
            namePt = "Supino Reto",
            primaryMuscleGroupId = "chest",
            primaryMuscleNamePt = "Peitoral",
            equipmentPt = "Barra",
            categoryPt = "Força",
            trackingType = ExerciseTrackingType.WEIGHT_REPS.name,
            tags = "",
        )

        assertTrue(ExerciseCatalogSearchEngine.isSwimmingExercise(crawlOnly))
        assertTrue(ExerciseCatalogSearchEngine.isExclusiveSwimmingExercise(crawlOnly))

        assertTrue(ExerciseCatalogSearchEngine.isSwimmingExercise(tafSwim))
        assertFalse(ExerciseCatalogSearchEngine.isExclusiveSwimmingExercise(tafSwim))

        assertFalse(ExerciseCatalogSearchEngine.isSwimmingExercise(benchPress))
        assertFalse(ExerciseCatalogSearchEngine.isExclusiveSwimmingExercise(benchPress))
    }
}
