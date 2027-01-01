package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SwimPoolMetricsAndMappingTest {

    @Test
    fun swimmingMultiBlockSendOff_calculatesPace100mSwolfOverrunAndMapsToRoomEntities() {
        val workout = StructuredWorkoutEntity(
            id = 77L,
            name = "Bloco Técnico Send-off",
            modality = StructuredModality.NATACAO.name,
            restMode = IntervalRestMode.SEND_OFF.name,
            poolLengthMeters = 25,
        )
        val steps = StructuredWorkoutBuilders.buildSwimmingSteps(
            workoutId = 77L,
            restMode = IntervalRestMode.SEND_OFF,
            warmupDistanceMeters = 100,
            blocks = listOf(
                SwimBlockDraft(
                    repetitions = 2,
                    distanceMeters = 50,
                    sendOffSeconds = 75,
                    strokeStyle = SwimStrokeStyle.CRAWL,
                    equipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                ),
                SwimBlockDraft(
                    repetitions = 1,
                    distanceMeters = 100,
                    sendOffSeconds = 120,
                    strokeStyle = SwimStrokeStyle.PEITO,
                    equipmentFocus = SwimEquipmentFocus.BRACO_PALMAR_PULLBUOY,
                ),
            ),
            cooldownDistanceMeters = 50,
        )

        val plan = IntervalWorkoutPlan.fromEntities(workout, steps)
        val engine = IntervalWorkoutEngine(plan)
        engine.start()

        // 1. Aquecimento 100m em 110s -> pace 110s/100m
        engine.completeCurrentPhase(actualDurationSeconds = 110)

        // 2. Bloco 1 - Tiro 1 (50m Crawl) em 45s com 34 braçadas:
        // pace/100m = 90s/100m; SWOLF = 45 + 34 = 79; send-off 75s -> descanso restante = 30s
        val ev1 = engine.completeCurrentPhase(actualDurationSeconds = 45, strokeCount = 34)
        val pc1 = ev1.first() as IntervalTransitionEvent.PhaseChanged
        assertEquals(90, pc1.completedSplit.paceSecondsPerUnit)
        assertEquals(79, pc1.completedSplit.swolfScore)
        assertEquals(30, pc1.computedSendOffRestSeconds)
        assertEquals(0, pc1.sendOffOverrunSeconds)

        // Consome 30s de descanso
        engine.advanceBy(deltaSeconds = 30)

        // 3. Bloco 1 - Tiro 2 (50m Crawl) em 82s (estouro de +7s no send-off de 75s)
        val ev2 = engine.completeCurrentPhase(actualDurationSeconds = 82, strokeCount = 40)
        val pc2 = ev2.first() as IntervalTransitionEvent.PhaseChanged
        assertEquals(164, pc2.completedSplit.paceSecondsPerUnit)
        assertEquals(122, pc2.completedSplit.swolfScore)
        assertEquals(0, pc2.computedSendOffRestSeconds)
        assertEquals(7, pc2.sendOffOverrunSeconds)
        // Não travou: avançou direto para o Bloco 2 (100m Peito c/ Palmar)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)
        assertEquals(SwimStrokeStyle.PEITO, engine.currentState().currentSegment?.spec?.swimStrokeStyle)
        assertEquals(SwimEquipmentFocus.BRACO_PALMAR_PULLBUOY, engine.currentState().currentSegment?.spec?.swimEquipmentFocus)

        // 4. Bloco 2 - Tiro 1 (100m Peito) em 105s com 52 braçadas -> descanso restante 15s
        engine.completeCurrentPhase(actualDurationSeconds = 105, strokeCount = 52)
        engine.advanceBy(deltaSeconds = 15)

        // 5. Desaquecimento 50m
        engine.completeCurrentPhase(actualDurationSeconds = 65)
        assertEquals(IntervalEngineStatus.COMPLETED, engine.currentState().status)

        // Mapeamento para StructuredWorkoutLapEntity (Room)
        val lapEntities = StructuredWorkoutBuilders.mapSwimSplitsToLapEntities(
            workoutId = 77L,
            sessionTimestamp = 1_700_000_000_000L,
            poolLengthMeters = 25,
            splits = engine.currentState().completedSplits,
        )

        assertEquals(engine.currentState().completedSplits.size, lapEntities.size)
        assertEquals(StructuredModality.NATACAO.name, lapEntities.first().modality)
        assertEquals(25, lapEntities.first().poolLengthMeters)

        val firstWorkLap = lapEntities.first { it.phaseType == IntervalPhaseType.TIRO.name }
        assertEquals(90, firstWorkLap.paceSecondsPerUnit)
        assertEquals(34, firstWorkLap.strokeCount)
        assertEquals(79, firstWorkLap.swolfScore)
        assertEquals(SwimStrokeStyle.CRAWL.name, firstWorkLap.swimStrokeStyle)
        assertEquals(SwimEquipmentFocus.NADO_COMPLETO.name, firstWorkLap.swimEquipmentFocus)

        val overrunLap = lapEntities.firstOrNull { it.sendOffOverrunSeconds > 0 }
        assertNotNull(overrunLap)
        assertEquals(7, overrunLap!!.sendOffOverrunSeconds)
        assertEquals(0, overrunLap.computedRestSeconds)

        val breaststrokeLap = lapEntities.first { it.swimStrokeStyle == SwimStrokeStyle.PEITO.name }
        assertEquals(SwimEquipmentFocus.BRACO_PALMAR_PULLBUOY.name, breaststrokeLap.swimEquipmentFocus)
        assertEquals(157, breaststrokeLap.swolfScore) // 105 + 52
    }

    @Test
    fun cssCalculationAndPoolFormatters_matchExpectedValues() {
        // 400m em 6:20 (380s) e 200m em 3:00 (180s) -> (380 - 180) / 2 = 100s/100m (1:40 /100m)
        val css = IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(
            time400mSeconds = 380,
            time200mSeconds = 180,
        )
        assertEquals(100, css)
        assertEquals("1:40 /100m", StructuredWorkoutFormatters.formatSwimPace(css))

        // Caso inválido: 400m <= 200m retorna null
        assertNull(IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(180, 180))
        assertNull(IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(0, 120))

        // Conversão de tempo e formatação
        assertEquals(75, StructuredWorkoutFormatters.parseMinutesSeconds("1", "15"))
        assertEquals("01:15", StructuredWorkoutFormatters.formatClock(75))
        assertEquals("--:-- /100m", StructuredWorkoutFormatters.formatSwimPace(null))
    }
}
