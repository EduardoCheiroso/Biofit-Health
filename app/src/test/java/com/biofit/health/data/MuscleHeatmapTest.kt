package com.biofit.health.data

import androidx.compose.ui.graphics.Color
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import com.biofit.health.ui.components.MuscleHeatmapColors
import com.biofit.health.ui.components.calculateSilhouetteTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MuscleHeatmapTest {

    @Test
    fun allStandardMuscleGroupIdsMapToExpectedBodyRegions() {
        val expectedMappings = mapOf(
            "chest" to listOf(BodyRegion.CHEST),
            "lats" to listOf(BodyRegion.UPPER_BACK),
            "middle back" to listOf(BodyRegion.UPPER_BACK),
            "lower back" to listOf(BodyRegion.LOWER_BACK),
            "traps" to listOf(BodyRegion.TRAPEZIUS),
            "quadriceps" to listOf(BodyRegion.QUADRICEPS),
            "hamstrings" to listOf(BodyRegion.HAMSTRING),
            "glutes" to listOf(BodyRegion.GLUTEAL),
            "calves" to listOf(BodyRegion.CALVES, BodyRegion.LEFT_SOLEUS, BodyRegion.RIGHT_SOLEUS),
            "adductors" to listOf(BodyRegion.ADDUCTOR),
            "abductors" to listOf(BodyRegion.ABDUCTORS),
            "shoulders" to listOf(BodyRegion.FRONT_DELTOIDS, BodyRegion.BACK_DELTOIDS),
            "biceps" to listOf(BodyRegion.BICEPS),
            "triceps" to listOf(BodyRegion.TRICEPS),
            "forearms" to listOf(BodyRegion.FOREARM),
            "abdominals" to listOf(BodyRegion.ABS, BodyRegion.OBLIQUES),
        )

        expectedMappings.forEach { (muscleId, expectedRegions) ->
            val mapped = MuscleHeatmapMapper.mapMuscleGroupIdToRegions(muscleId)
            assertEquals("Mapeamento incorreto para '$muscleId'", expectedRegions, mapped)
        }
    }

    @Test
    fun portugueseAliasesResolveToSameRegionsAsStandardIds() {
        assertEquals(listOf(BodyRegion.CHEST), MuscleHeatmapMapper.mapMuscleGroupIdToRegions("Peitoral"))
        assertEquals(listOf(BodyRegion.UPPER_BACK), MuscleHeatmapMapper.mapMuscleGroupIdToRegions("Dorsais"))
        assertEquals(listOf(BodyRegion.UPPER_BACK), MuscleHeatmapMapper.mapMuscleGroupIdToRegions("Costas médias"))
        assertEquals(listOf(BodyRegion.HAMSTRING), MuscleHeatmapMapper.mapMuscleGroupIdToRegions("Posteriores de coxa"))
        assertEquals(
            listOf(BodyRegion.ABS, BodyRegion.OBLIQUES),
            MuscleHeatmapMapper.mapMuscleGroupIdToRegions("Abdômen"),
        )
    }

    @Test
    fun intensityProgressionCoversNoneLowModerateAndHigh() {
        assertEquals(MuscleIntensityLevel.NONE, MuscleHeatmapMapper.calculateIntensity(0, 12))
        assertEquals(MuscleIntensityLevel.NONE, MuscleHeatmapMapper.calculateIntensity(0, 0))
        assertEquals(MuscleIntensityLevel.LOW, MuscleHeatmapMapper.calculateIntensity(2, 12))
        assertEquals(MuscleIntensityLevel.LOW, MuscleHeatmapMapper.calculateIntensity(4, 12))
        assertEquals(MuscleIntensityLevel.MODERATE, MuscleHeatmapMapper.calculateIntensity(6, 12))
        assertEquals(MuscleIntensityLevel.MODERATE, MuscleHeatmapMapper.calculateIntensity(8, 12))
        assertEquals(MuscleIntensityLevel.HIGH, MuscleHeatmapMapper.calculateIntensity(9, 12))
        assertEquals(MuscleIntensityLevel.HIGH, MuscleHeatmapMapper.calculateIntensity(12, 12))
    }

    @Test
    fun buildHeatmapStateAggregatesLatsAndMiddleBackIntoUpperBackWithBreakdown() {
        val state = MuscleHeatmapMapper.buildHeatmapState(
            listOf(
                MuscleVolumeEntry(muscleGroupName = "Dorsais", workingSets = 6, muscleGroupId = "lats"),
                MuscleVolumeEntry(muscleGroupName = "Costas médias", workingSets = 4, muscleGroupId = "middle back"),
                MuscleVolumeEntry(muscleGroupName = "Bíceps", workingSets = 3, muscleGroupId = "biceps"),
            )
        )

        assertEquals(10, state.maxSets)
        assertEquals(13, state.totalWorkingSets)
        assertEquals(3, state.activeMuscleCount)

        val upperBack = state.statFor(BodyRegion.UPPER_BACK)
        assertEquals(10, upperBack.workingSets)
        assertEquals(MuscleIntensityLevel.HIGH, upperBack.intensity)
        assertNotNull(upperBack.breakdownLabel)
        assertTrue(upperBack.breakdownLabel!!.contains("Dorsais: 6"))
        assertTrue(upperBack.breakdownLabel!!.contains("Costas médias: 4"))

        val biceps = state.statFor(BodyRegion.BICEPS)
        assertEquals(3, biceps.workingSets)
        assertEquals(MuscleIntensityLevel.LOW, biceps.intensity)
        assertEquals("Bíceps: 3 séries", biceps.summaryText())

        val chest = state.statFor(BodyRegion.CHEST)
        assertEquals(0, chest.workingSets)
        assertEquals(MuscleIntensityLevel.NONE, chest.intensity)
    }

    @Test
    fun calculateMuscleVolumeLastDaysFiltersOnlyRecentWorkingSets() {
        val zone = ZoneId.of("America/Sao_Paulo")
        val today = LocalDate.of(2026, 12, 29)
        fun epoch(date: LocalDate): Long = date.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

        val sets = listOf(
            RecordedSetEntry(
                setId = 1L,
                sessionId = 1L,
                exerciseId = 10L,
                exerciseNameSnapshot = "Supino reto",
                trackingTypeSnapshot = ExerciseTrackingType.WEIGHT_REPS.name,
                muscleGroupNamePt = "Peitoral",
                weightKg = 60.0,
                assistanceKg = null,
                reps = 10,
                durationSeconds = null,
                isWarmup = false,
                recordedAt = epoch(today),
                sessionStartedAt = epoch(today),
            ),
            RecordedSetEntry(
                setId = 2L,
                sessionId = 2L,
                exerciseId = 10L,
                exerciseNameSnapshot = "Supino reto",
                trackingTypeSnapshot = ExerciseTrackingType.WEIGHT_REPS.name,
                muscleGroupNamePt = "Peitoral",
                weightKg = 60.0,
                assistanceKg = null,
                reps = 10,
                durationSeconds = null,
                isWarmup = false,
                recordedAt = epoch(today.minusDays(6)),
                sessionStartedAt = epoch(today.minusDays(6)),
            ),
            // Fora da janela de 7 dias (8 dias atrás)
            RecordedSetEntry(
                setId = 3L,
                sessionId = 3L,
                exerciseId = 20L,
                exerciseNameSnapshot = "Agachamento livre",
                trackingTypeSnapshot = ExerciseTrackingType.WEIGHT_REPS.name,
                muscleGroupNamePt = "Quadríceps",
                weightKg = 80.0,
                assistanceKg = null,
                reps = 8,
                durationSeconds = null,
                isWarmup = false,
                recordedAt = epoch(today.minusDays(8)),
                sessionStartedAt = epoch(today.minusDays(8)),
            ),
        )

        val result = WorkoutAnalyticsCalculator.calculateMuscleVolumeLastDays(
            days = 7,
            finishedWorkingSets = sets,
            today = today,
            zone = zone,
        )

        assertEquals(1, result.size)
        assertEquals("chest", result.first().muscleGroupId)
        assertEquals(2, result.first().workingSets)
    }

    @Test
    fun calculateSessionMuscleVolumeCountsOnlyCompletedNonWarmupSets() {
        val catalog = listOf(
            ExerciseWithMuscle(
                id = 1L,
                externalId = null,
                namePt = "Supino reto",
                nameEn = "Barbell Bench Press",
                primaryMuscleGroupId = "chest",
                primaryMuscleNamePt = "Peitoral",
                secondaryMusclesPt = "Tríceps, Ombros",
                equipmentPt = "Barra",
                categoryPt = "Força",
                trackingType = ExerciseTrackingType.WEIGHT_REPS.name,
                minIncrementKg = 2.0,
                instructions = "",
                isCustom = false,
                isArchived = false,
            ),
            ExerciseWithMuscle(
                id = 2L,
                externalId = null,
                namePt = "Tríceps corda",
                nameEn = "Triceps Pushdown",
                primaryMuscleGroupId = "triceps",
                primaryMuscleNamePt = "Tríceps",
                secondaryMusclesPt = "",
                equipmentPt = "Polia",
                categoryPt = "Força",
                trackingType = ExerciseTrackingType.WEIGHT_REPS.name,
                minIncrementKg = 2.5,
                instructions = "",
                isCustom = false,
                isArchived = false,
            ),
        )

        val sessionExercises = listOf(
            WorkoutExerciseEntity(id = 100L, sessionId = 1L, exerciseId = 1L, exerciseNameSnapshot = "Supino reto", position = 0),
            WorkoutExerciseEntity(id = 101L, sessionId = 1L, exerciseId = 2L, exerciseNameSnapshot = "Tríceps corda", position = 1),
        )

        val sessionSets = listOf(
            // Aquecimento (ignorado)
            WorkoutSetEntity(id = 1L, workoutExerciseId = 100L, setNumber = 1, weightKg = 20.0, reps = 12, isWarmup = true, isCompleted = true),
            // 2 válidas concluídas de peito
            WorkoutSetEntity(id = 2L, workoutExerciseId = 100L, setNumber = 2, weightKg = 60.0, reps = 10, isWarmup = false, isCompleted = true),
            WorkoutSetEntity(id = 3L, workoutExerciseId = 100L, setNumber = 3, weightKg = 60.0, reps = 10, isWarmup = false, isCompleted = true),
            // 1 não concluída (ignorada)
            WorkoutSetEntity(id = 4L, workoutExerciseId = 100L, setNumber = 4, weightKg = 60.0, reps = 10, isWarmup = false, isCompleted = false),
            // 1 válida concluída de tríceps
            WorkoutSetEntity(id = 5L, workoutExerciseId = 101L, setNumber = 1, weightKg = 25.0, reps = 12, isWarmup = false, isCompleted = true),
        )

        val volume = WorkoutAnalyticsCalculator.calculateSessionMuscleVolume(
            exercises = sessionExercises,
            sets = sessionSets,
            allExercises = catalog,
        )

        assertEquals(2, volume.size)
        assertEquals("chest", volume[0].muscleGroupId)
        assertEquals(2, volume[0].workingSets)
        assertEquals("triceps", volume[1].muscleGroupId)
        assertEquals(1, volume[1].workingSets)
    }

    @Test
    fun hitTestDetectsChestAndIgnoresDecorativeHead() {
        // Centro aproximado do peitoral direito na visão anterior
        val chestHit = BodyHighlighterPaths.hitTest(BodyHighlighterPaths.anteriorRegions, 580f, 500f)
        assertEquals(BodyRegion.CHEST, chestHit)

        // Centro aproximado da cabeça (decorativa, não interativa)
        val headHit = BodyHighlighterPaths.hitTest(BodyHighlighterPaths.anteriorRegions, 500f, 120f)
        assertNull(headHit)
    }

    @Test
    fun thermalPaletteIsUniversalAcrossLightAndDarkModes() {
        val darkThermal = MuscleHeatmapColors.thermal(isDarkSurface = true)
        val lightThermal = MuscleHeatmapColors.thermal(isDarkSurface = false)

        // Mesma escala térmica universal para todos os temas (claro e escuro)
        assertEquals(MuscleHeatmapColors.ThermalNone, darkThermal.fillFor(MuscleIntensityLevel.NONE))
        assertEquals(MuscleHeatmapColors.ThermalLow, darkThermal.fillFor(MuscleIntensityLevel.LOW))
        assertEquals(MuscleHeatmapColors.ThermalModerate, darkThermal.fillFor(MuscleIntensityLevel.MODERATE))
        assertEquals(MuscleHeatmapColors.ThermalHigh, darkThermal.fillFor(MuscleIntensityLevel.HIGH))

        assertEquals(darkThermal.none, lightThermal.none)
        assertEquals(darkThermal.low, lightThermal.low)
        assertEquals(darkThermal.moderate, lightThermal.moderate)
        assertEquals(darkThermal.high, lightThermal.high)
        assertEquals(Color.White, darkThermal.selectedStroke)
        assertEquals(Color.White, lightThermal.selectedStroke)

        // Os 4 níveis de intensidade devem ter cores distintas
        val distinctColors = setOf(
            darkThermal.fillFor(MuscleIntensityLevel.NONE),
            darkThermal.fillFor(MuscleIntensityLevel.LOW),
            darkThermal.fillFor(MuscleIntensityLevel.MODERATE),
            darkThermal.fillFor(MuscleIntensityLevel.HIGH),
        )
        assertEquals(4, distinctColors.size)
        assertNotEquals(darkThermal.separatorStroke, lightThermal.separatorStroke)
    }

    @Test
    fun silhouetteTransformFitsInsideEachHalfAndMatchesHitTest() {
        val canvasWidth = 600f
        val canvasHeight = 536f
        val halfWidth = canvasWidth / 2f
        val padding = 12f

        val anterior = calculateSilhouetteTransform(
            slotLeft = 0f,
            slotWidth = halfWidth,
            slotHeight = canvasHeight,
            paddingPx = padding,
        )
        val posterior = calculateSilhouetteTransform(
            slotLeft = halfWidth,
            slotWidth = halfWidth,
            slotHeight = canvasHeight,
            paddingPx = padding,
        )

        assertTrue(anterior.scale > 0f)
        assertEquals(anterior.scale, posterior.scale, 0.0001f)

        // Corpo inteiro cabe dentro da metade esquerda com margem >= padding
        val anteriorRight = anterior.offsetX + BodyHighlighterPaths.VIEWPORT_WIDTH * anterior.scale
        val anteriorBottom = anterior.offsetY + BodyHighlighterPaths.VIEWPORT_HEIGHT * anterior.scale
        assertTrue(anterior.offsetX >= padding - 0.01f)
        assertTrue(anteriorRight <= halfWidth - padding + 0.01f)
        assertTrue(anterior.offsetY >= padding - 0.01f)
        assertTrue(anteriorBottom <= canvasHeight - padding + 0.01f)

        // Corpo inteiro cabe dentro da metade direita com margem >= padding
        val posteriorRight = posterior.offsetX + BodyHighlighterPaths.VIEWPORT_WIDTH * posterior.scale
        val posteriorBottom = posterior.offsetY + BodyHighlighterPaths.VIEWPORT_HEIGHT * posterior.scale
        assertTrue(posterior.offsetX >= halfWidth + padding - 0.01f)
        assertTrue(posteriorRight <= canvasWidth - padding + 0.01f)
        assertTrue(posterior.offsetY >= padding - 0.01f)
        assertTrue(posteriorBottom <= canvasHeight - padding + 0.01f)

        // Inversão de coordenadas de toque (tela -> modelo) acerta o peitoral na frente e glúteos nas costas
        val chestScreenX = anterior.offsetX + 580f * anterior.scale
        val chestScreenY = anterior.offsetY + 500f * anterior.scale
        val (chestModelX, chestModelY) = anterior.screenToModel(chestScreenX, chestScreenY)
        assertEquals(BodyRegion.CHEST, BodyHighlighterPaths.hitTest(BodyHighlighterPaths.anteriorRegions, chestModelX, chestModelY))

        val gluteScreenX = posterior.offsetX + 380f * posterior.scale
        val gluteScreenY = posterior.offsetY + 1150f * posterior.scale
        val (gluteModelX, gluteModelY) = posterior.screenToModel(gluteScreenX, gluteScreenY)
        assertEquals(BodyRegion.GLUTEAL, BodyHighlighterPaths.hitTest(BodyHighlighterPaths.posteriorRegions, gluteModelX, gluteModelY))
    }
}
