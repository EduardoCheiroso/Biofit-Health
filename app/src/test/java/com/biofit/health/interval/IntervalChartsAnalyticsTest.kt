package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.SwimStrokeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class IntervalChartsAnalyticsTest {

    @Test
    fun buildRunIntervalChartSummary_classifiesTargetAndCalculatesNegativeSplit() {
        val targetPace = 255 // 4:15 /km (tolerância padrão 5s => 250..260 no alvo)
        val laps = listOf(
            StructuredWorkoutLapEntity(
                id = 1,
                sessionTimestamp = 1_000L,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.AQUECIMENTO.name,
                durationSeconds = 300,
                distanceMeters = 900.0,
                paceSecondsPerUnit = 333,
            ),
            StructuredWorkoutLapEntity(
                id = 2,
                sessionTimestamp = 1_000L,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 2,
                phaseType = IntervalPhaseType.TIRO.name,
                repetitionIndex = 1,
                repetitionTotal = 4,
                durationSeconds = 105,
                distanceMeters = 400.0,
                paceSecondsPerUnit = 263, // +8s => mais lento
                targetPaceSecondsPerUnit = targetPace,
            ),
            StructuredWorkoutLapEntity(
                id = 3,
                sessionTimestamp = 1_000L,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 3,
                phaseType = IntervalPhaseType.DESCANSO.name,
                repetitionIndex = 1,
                repetitionTotal = 4,
                durationSeconds = 60,
                distanceMeters = 0.0,
            ),
            StructuredWorkoutLapEntity(
                id = 4,
                sessionTimestamp = 1_000L,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 4,
                phaseType = IntervalPhaseType.TIRO.name,
                repetitionIndex = 2,
                repetitionTotal = 4,
                durationSeconds = 102,
                distanceMeters = 400.0,
                paceSecondsPerUnit = 255, // 0s => no alvo
                targetPaceSecondsPerUnit = targetPace,
            ),
            StructuredWorkoutLapEntity(
                id = 5,
                sessionTimestamp = 1_000L,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 5,
                phaseType = IntervalPhaseType.TIRO.name,
                repetitionIndex = 3,
                repetitionTotal = 4,
                durationSeconds = 99,
                distanceMeters = 400.0,
                paceSecondsPerUnit = 248, // -7s => mais rápido
                targetPaceSecondsPerUnit = targetPace,
            ),
            StructuredWorkoutLapEntity(
                id = 6,
                sessionTimestamp = 1_000L,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 6,
                phaseType = IntervalPhaseType.TIRO.name,
                repetitionIndex = 4,
                repetitionTotal = 4,
                durationSeconds = 98,
                distanceMeters = 400.0,
                paceSecondsPerUnit = null, // força cálculo fallback: 98 / 0.4 = 245 (-10s => mais rápido)
                targetPaceSecondsPerUnit = targetPace,
            ),
        )

        val summary = IntervalChartsAnalytics.buildRunIntervalChartSummary(laps, paceToleranceSeconds = 5)

        assertTrue(summary.hasChartData)
        assertEquals(6, summary.allSplits.size)
        assertEquals(4, summary.bars.size)
        assertEquals(listOf("T1", "T2", "T3", "T4"), summary.bars.map { it.label })
        assertEquals(RunPaceBarStatus.SLOWER_THAN_TARGET, summary.bars[0].status)
        assertEquals(8, summary.bars[0].deltaToTargetSeconds)
        assertEquals(RunPaceBarStatus.ON_TARGET, summary.bars[1].status)
        assertEquals(0, summary.bars[1].deltaToTargetSeconds)
        assertEquals(RunPaceBarStatus.FASTER_THAN_TARGET, summary.bars[2].status)
        assertEquals(-7, summary.bars[2].deltaToTargetSeconds)
        assertEquals(245, summary.bars[3].paceSecondsPerKm)
        assertEquals(RunPaceBarStatus.FASTER_THAN_TARGET, summary.bars[3].status)
        assertEquals(targetPace, summary.targetPaceSecondsPerKm)
        assertEquals(245, summary.bestPaceSecondsPerKm)
        assertEquals(263, summary.worstPaceSecondsPerKm)
        assertEquals(18, summary.paceSpreadSeconds)
        // 1ª metade média = (263 + 255)/2 = 259; 2ª metade média = (248 + 245)/2 = 246.5 => delta = -12 ou -13
        assertTrue((summary.negativeSplitDeltaSeconds ?: 0) <= -12)
    }

    @Test
    fun buildRunIntervalChartSummary_emptyLapsReturnsEmptySafeState() {
        val summary = IntervalChartsAnalytics.buildRunIntervalChartSummary(emptyList())
        assertFalse(summary.hasChartData)
        assertTrue(summary.bars.isEmpty())
        assertTrue(summary.allSplits.isEmpty())
        assertNull(summary.avgPaceSecondsPerKm)
        assertNull(summary.targetPaceSecondsPerKm)
    }

    @Test
    fun buildSwimPaceEvolution_tracksImprovingTrendAndSwolf() {
        val laps = listOf(
            StructuredWorkoutLapEntity(
                id = 1,
                sessionTimestamp = 2000L,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 2,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 56,
                distanceMeters = 50.0,
                paceSecondsPerUnit = 112,
                swolfScore = 36,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            ),
            StructuredWorkoutLapEntity(
                id = 2,
                sessionTimestamp = 1000L,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 60,
                distanceMeters = 50.0,
                paceSecondsPerUnit = 120,
                swolfScore = 40,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            ),
            StructuredWorkoutLapEntity(
                id = 3,
                sessionTimestamp = 1000L,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 2,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 59,
                distanceMeters = 50.0,
                paceSecondsPerUnit = null, // fallback => 118 s/100m
                swolfScore = 38,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            ),
            StructuredWorkoutLapEntity(
                id = 4,
                sessionTimestamp = 2000L,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 3,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 55,
                distanceMeters = 50.0,
                paceSecondsPerUnit = 110,
                swolfScore = 34,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            ),
        )

        val summary = IntervalChartsAnalytics.buildSwimPaceEvolution(laps)

        assertTrue(summary.hasChartData)
        // Ordem cronológica: 120 -> 118 -> 112 -> 110
        assertEquals(listOf(120, 118, 112, 110), summary.points.map { it.paceSecondsPer100m })
        assertEquals(listOf(null, -2, -6, -2), summary.points.map { it.deltaFromPreviousSeconds })
        assertEquals(110, summary.bestPaceSecondsPer100m)
        assertEquals(120, summary.worstPaceSecondsPer100m)
        assertEquals(115, summary.avgPaceSecondsPer100m)
        assertEquals(37, summary.avgSwolf)
        assertEquals(SwimPaceTrend.IMPROVING, summary.trend)
        assertEquals(-8, summary.trendDeltaSeconds)
    }

    @Test
    fun buildSwimPaceEvolution_detectsDecliningTrend() {
        val laps = listOf(100, 102, 108, 112).mapIndexed { idx, pace ->
            StructuredWorkoutLapEntity(
                id = idx.toLong() + 1,
                sessionTimestamp = 5000L,
                modality = StructuredModality.NATACAO.name,
                lapIndex = idx + 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = pace,
                distanceMeters = 100.0,
                paceSecondsPerUnit = pace,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            )
        }

        val summary = IntervalChartsAnalytics.buildSwimPaceEvolution(laps)

        assertEquals(SwimPaceTrend.DECLINING, summary.trend)
        assertEquals(9, summary.trendDeltaSeconds)
    }

    @Test
    fun buildSwimWeeklyVolume_aggregatesStackedMetersAndSharesByStyle() {
        val zone = ZoneOffset.UTC
        // Quarta-feira 2026-12-23 -> semana ISO inicia em segunda 2026-12-21
        val refDate = LocalDate.of(2026, 12, 23)
        val currentWeekWedTs = LocalDate.of(2026, 12, 23).atTime(10, 0).toInstant(zone).toEpochMilli()
        val currentWeekFriTs = LocalDate.of(2026, 12, 25).atTime(10, 0).toInstant(zone).toEpochMilli()
        val prevWeekTueTs = LocalDate.of(2026, 12, 15).atTime(10, 0).toInstant(zone).toEpochMilli()
        val tooOldTs = LocalDate.of(2026, 10, 1).atTime(10, 0).toInstant(zone).toEpochMilli()

        val laps = listOf(
            // Semana atual: 600m Crawl + 200m Costas + 200m Peito = 1000m
            StructuredWorkoutLapEntity(
                sessionTimestamp = currentWeekWedTs,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 600,
                distanceMeters = 600.0,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            ),
            StructuredWorkoutLapEntity(
                sessionTimestamp = currentWeekWedTs,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 2,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 240,
                distanceMeters = 200.0,
                swimStrokeStyle = SwimStrokeStyle.COSTAS.name,
            ),
            StructuredWorkoutLapEntity(
                sessionTimestamp = currentWeekFriTs,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 260,
                distanceMeters = 200.0,
                swimStrokeStyle = SwimStrokeStyle.PEITO.name,
            ),
            // Semana anterior: 300m Borboleta + 200m Medley = 500m
            StructuredWorkoutLapEntity(
                sessionTimestamp = prevWeekTueTs,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 350,
                distanceMeters = 300.0,
                swimStrokeStyle = SwimStrokeStyle.BORBOLETA.name,
            ),
            StructuredWorkoutLapEntity(
                sessionTimestamp = prevWeekTueTs,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 2,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 220,
                distanceMeters = 200.0,
                swimStrokeStyle = SwimStrokeStyle.MEDLEY.name,
            ),
            // Volta fora da janela de 4 semanas (deve ser ignorada)
            StructuredWorkoutLapEntity(
                sessionTimestamp = tooOldTs,
                modality = StructuredModality.NATACAO.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 500,
                distanceMeters = 1000.0,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
            ),
            // Volta de corrida (deve ser ignorada)
            StructuredWorkoutLapEntity(
                sessionTimestamp = currentWeekWedTs,
                modality = StructuredModality.CORRIDA.name,
                lapIndex = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                durationSeconds = 200,
                distanceMeters = 1000.0,
            ),
        )

        val summary = IntervalChartsAnalytics.buildSwimWeeklyVolume(
            laps = laps,
            weeksCount = 4,
            referenceDate = refDate,
            zoneId = zone,
        )

        assertTrue(summary.hasData)
        assertEquals(4, summary.weeks.size)
        assertEquals(1000, summary.currentWeekMeters)
        assertEquals(1500, summary.totalWindowMeters)
        assertEquals(1000, summary.maxWeekMeters)

        // Semana atual (índice 3)
        val currentBar = summary.weeks.last()
        assertEquals(600, currentBar.metersByStyle[SwimStrokeStyle.CRAWL])
        assertEquals(200, currentBar.metersByStyle[SwimStrokeStyle.COSTAS])
        assertEquals(200, currentBar.metersByStyle[SwimStrokeStyle.PEITO])
        assertEquals(0, currentBar.metersByStyle[SwimStrokeStyle.BORBOLETA])
        assertEquals(0, currentBar.metersByStyle[SwimStrokeStyle.MEDLEY])
        assertEquals(0.6f, currentBar.sharesByStyle[SwimStrokeStyle.CRAWL] ?: 0f, 0.001f)
        assertEquals(0.2f, currentBar.sharesByStyle[SwimStrokeStyle.COSTAS] ?: 0f, 0.001f)
        assertEquals(0.2f, currentBar.sharesByStyle[SwimStrokeStyle.PEITO] ?: 0f, 0.001f)

        // Semana anterior (índice 2)
        val prevBar = summary.weeks[2]
        assertEquals(500, prevBar.totalMeters)
        assertEquals(300, prevBar.metersByStyle[SwimStrokeStyle.BORBOLETA])
        assertEquals(200, prevBar.metersByStyle[SwimStrokeStyle.MEDLEY])
        assertEquals(0.6f, prevBar.sharesByStyle[SwimStrokeStyle.BORBOLETA] ?: 0f, 0.001f)
        assertEquals(0.4f, prevBar.sharesByStyle[SwimStrokeStyle.MEDLEY] ?: 0f, 0.001f)
    }
}
