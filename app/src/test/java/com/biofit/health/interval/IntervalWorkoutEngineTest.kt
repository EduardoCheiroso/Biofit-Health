package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.IntervalTargetType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntervalWorkoutEngineTest {

    @Test
    fun runningFullIntervalWorkout_transitionsWarmupWorkRestCooldownAndRecordsSplits() {
        // Treino de corrida: 5 min aquecimento + 3 x (400m tiro @ 4:00/km ± 5s + 60s descanso) + 5 min desaquecimento
        val plan = IntervalWorkoutPlan(
            name = "3x400m Pista",
            modality = StructuredModality.CORRIDA,
            defaultRestMode = IntervalRestMode.FIXED_REST,
            blocks = listOf(
                IntervalWorkoutBlock(
                    steps = listOf(
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.AQUECIMENTO,
                            targetType = IntervalTargetType.TIME,
                            targetDurationSeconds = 300,
                        ),
                    ),
                    repetitions = 1,
                ),
                IntervalWorkoutBlock(
                    steps = listOf(
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.TIRO,
                            targetType = IntervalTargetType.DISTANCE,
                            targetDistanceMeters = 400,
                            targetPaceRange = PaceRange.fromSingleTarget(240, toleranceSeconds = 5),
                        ),
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.DESCANSO,
                            targetType = IntervalTargetType.TIME,
                            targetDurationSeconds = 60,
                            restMode = IntervalRestMode.FIXED_REST,
                        ),
                    ),
                    repetitions = 3,
                ),
                IntervalWorkoutBlock(
                    steps = listOf(
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.DESAQUECIMENTO,
                            targetType = IntervalTargetType.TIME,
                            targetDurationSeconds = 300,
                        ),
                    ),
                    repetitions = 1,
                ),
            ),
        )

        val engine = IntervalWorkoutEngine(plan)
        assertEquals(8, engine.segments.size) // 1 warm + 3*(work+rest) + 1 cool
        assertEquals(IntervalEngineStatus.IDLE, engine.currentState().status)

        // Inicia no AQUECIMENTO
        val startEvents = engine.start()
        assertEquals(1, startEvents.size)
        assertTrue(startEvents.first() is IntervalTransitionEvent.WorkoutStarted)
        assertEquals(IntervalPhaseType.AQUECIMENTO, engine.currentState().currentPhase)

        // Conclui aquecimento por tempo (300s)
        val afterWarmup = engine.advanceBy(deltaSeconds = 300, deltaDistanceMeters = 850.0)
        assertEquals(1, afterWarmup.size)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)
        assertEquals(1, engine.currentState().currentSegment?.repetitionIndex)
        assertEquals(3, engine.currentState().currentSegment?.repetitionTotal)

        // Tiro 1: 400m em 98s (pace 245s/km -> dentro de 235..245 -> ON_TARGET)
        engine.advanceBy(deltaSeconds = 98, deltaDistanceMeters = 400.0)
        assertEquals(IntervalPhaseType.DESCANSO, engine.currentState().currentPhase)
        assertEquals(60, engine.currentState().phaseRemainingSeconds)

        // Descanso 1: 60s
        engine.advanceBy(deltaSeconds = 60)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)
        assertEquals(2, engine.currentState().currentSegment?.repetitionIndex)

        // Tiro 2: 400m em 96s (pace 240s/km -> ON_TARGET)
        engine.advanceBy(deltaSeconds = 96, deltaDistanceMeters = 400.0)
        assertEquals(IntervalPhaseType.DESCANSO, engine.currentState().currentPhase)

        // Descanso 2: 60s
        engine.advanceBy(deltaSeconds = 60)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)
        assertEquals(3, engine.currentState().currentSegment?.repetitionIndex)

        // Tiro 3: 400m em 92s (pace 230s/km -> TOO_FAST, abaixo de 235s/km)
        engine.advanceBy(deltaSeconds = 92, deltaDistanceMeters = 400.0)
        assertEquals(IntervalPhaseType.DESCANSO, engine.currentState().currentPhase)

        // Descanso 3: 60s -> entra em DESAQUECIMENTO
        engine.advanceBy(deltaSeconds = 60)
        assertEquals(IntervalPhaseType.DESAQUECIMENTO, engine.currentState().currentPhase)

        // Desaquecimento: 300s -> CONCLUÍDO
        val finishEvents = engine.advanceBy(deltaSeconds = 300, deltaDistanceMeters = 800.0)
        assertEquals(1, finishEvents.size)
        assertTrue(finishEvents.first() is IntervalTransitionEvent.WorkoutCompleted)

        val finalState = engine.currentState()
        assertEquals(IntervalEngineStatus.COMPLETED, finalState.status)
        assertNull(finalState.currentPhase)
        assertEquals(8, finalState.completedSplits.size)

        val workSplits = finalState.completedSplits.filter { it.phaseType == IntervalPhaseType.TIRO }
        assertEquals(3, workSplits.size)
        assertEquals(PaceZoneStatus.ON_TARGET, workSplits[0].paceZoneStatus)
        assertEquals(PaceZoneStatus.ON_TARGET, workSplits[1].paceZoneStatus)
        assertEquals(PaceZoneStatus.TOO_FAST, workSplits[2].paceZoneStatus)

        // Negative split: 3º tiro (230s/km) mais rápido que 1º tiro (245s/km) -> delta negativo (-15)
        val negSplit = IntervalPerformanceMetrics.calculateNegativeSplitDeltaSeconds(finalState.completedSplits)
        assertNotNull(negSplit)
        assertTrue(negSplit!! < 0)
    }

    @Test
    fun swimmingSendOffMode_calculatesRemainingRestAndHandlesOverrunWithoutStalling() {
        // Treino de piscina 25m: Aquecimento 200m + 3 x (50m Crawl @ send-off 1:15 = 75s) + Desaquecimento 100m
        val plan = IntervalWorkoutPlan(
            name = "3x50m Send-off 1:15",
            modality = StructuredModality.NATACAO,
            defaultRestMode = IntervalRestMode.SEND_OFF,
            poolLengthMeters = 25,
            blocks = listOf(
                IntervalWorkoutBlock(
                    steps = listOf(
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.AQUECIMENTO,
                            targetType = IntervalTargetType.DISTANCE,
                            targetDistanceMeters = 200,
                            swimStrokeStyle = SwimStrokeStyle.CRAWL,
                            swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                        ),
                    ),
                ),
                IntervalWorkoutBlock(
                    steps = listOf(
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.TIRO,
                            targetType = IntervalTargetType.DISTANCE,
                            targetDistanceMeters = 50,
                            restMode = IntervalRestMode.SEND_OFF,
                            sendOffSeconds = 75,
                            targetPaceRange = PaceRange(fastestSecondsPerUnit = 96, slowestSecondsPerUnit = 104),
                            swimStrokeStyle = SwimStrokeStyle.CRAWL,
                            swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                        ),
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.DESCANSO,
                            targetType = IntervalTargetType.TIME,
                            restMode = IntervalRestMode.SEND_OFF,
                            sendOffSeconds = 75,
                        ),
                    ),
                    repetitions = 3,
                ),
                IntervalWorkoutBlock(
                    steps = listOf(
                        IntervalStepSpec(
                            phaseType = IntervalPhaseType.DESAQUECIMENTO,
                            targetType = IntervalTargetType.DISTANCE,
                            targetDistanceMeters = 100,
                            swimStrokeStyle = SwimStrokeStyle.COSTAS,
                            swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                        ),
                    ),
                ),
            ),
        )

        val engine = IntervalWorkoutEngine(plan)
        engine.start()
        assertEquals(IntervalPhaseType.AQUECIMENTO, engine.currentState().currentPhase)

        // Conclui aquecimento de 200m em 240s (toque na borda)
        engine.completeCurrentPhase(actualDurationSeconds = 240, actualDistanceMeters = 200.0)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)

        // Tiro 1: 50m em 48s com 36 braçadas -> send-off 75s -> descanso restante = 27s; SWOLF = 48 + 36 = 84
        val ev1 = engine.completeCurrentPhase(actualDurationSeconds = 48, actualDistanceMeters = 50.0, strokeCount = 36)
        val phaseChanged1 = ev1.first() as IntervalTransitionEvent.PhaseChanged
        assertEquals(27, phaseChanged1.computedSendOffRestSeconds)
        assertEquals(0, phaseChanged1.sendOffOverrunSeconds)
        assertEquals(84, phaseChanged1.completedSplit.swolfScore)
        assertEquals(96, phaseChanged1.completedSplit.paceSecondsPerUnit) // 48s / 50m = 96s/100m
        assertEquals(PaceZoneStatus.ON_TARGET, phaseChanged1.completedSplit.paceZoneStatus)
        assertEquals(IntervalPhaseType.DESCANSO, engine.currentState().currentPhase)
        assertEquals(27, engine.currentState().phaseTargetDurationSeconds)
        assertEquals(27, engine.currentState().phaseRemainingSeconds)

        // Consome os 27s de descanso -> avança automaticamente para Tiro 2
        engine.advanceBy(deltaSeconds = 27)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)
        assertEquals(2, engine.currentState().currentSegment?.repetitionIndex)

        // Tiro 2: nadou devagar (60s) -> descanso encolhe para 15s (75 - 60)
        val ev2 = engine.completeCurrentPhase(actualDurationSeconds = 60, actualDistanceMeters = 50.0, strokeCount = 42)
        val phaseChanged2 = ev2.first() as IntervalTransitionEvent.PhaseChanged
        assertEquals(15, phaseChanged2.computedSendOffRestSeconds)
        assertEquals(0, phaseChanged2.sendOffOverrunSeconds)
        assertEquals(PaceZoneStatus.TOO_SLOW, phaseChanged2.completedSplit.paceZoneStatus) // 120s/100m > 104s/100m
        assertEquals(IntervalPhaseType.DESCANSO, engine.currentState().currentPhase)
        assertEquals(15, engine.currentState().phaseRemainingSeconds)

        engine.advanceBy(deltaSeconds = 15)
        assertEquals(IntervalPhaseType.TIRO, engine.currentState().currentPhase)
        assertEquals(3, engine.currentState().currentSegment?.repetitionIndex)

        // Tiro 3: estourou o send-off (80s > 75s) -> descanso = 0s, overrun = 5s -> pula direto para DESAQUECIMENTO!
        val ev3 = engine.completeCurrentPhase(actualDurationSeconds = 80, actualDistanceMeters = 50.0, strokeCount = 46)
        val phaseChanged3 = ev3.first() as IntervalTransitionEvent.PhaseChanged
        assertEquals(0, phaseChanged3.computedSendOffRestSeconds)
        assertEquals(5, phaseChanged3.sendOffOverrunSeconds)
        assertEquals(IntervalPhaseType.DESAQUECIMENTO, engine.currentState().currentPhase)

        // Conclui desaquecimento 100m Costas
        val endEvents = engine.completeCurrentPhase(actualDurationSeconds = 140, actualDistanceMeters = 100.0)
        assertTrue(endEvents.first() is IntervalTransitionEvent.WorkoutCompleted)
        assertEquals(IntervalEngineStatus.COMPLETED, engine.currentState().status)

        // Confirma que o descanso zerado por estouro ficou registrado nos splits com overrun = 5s
        val overrunRestSplit = engine.currentState().completedSplits.first {
            it.phaseType == IntervalPhaseType.DESCANSO && it.repetitionIndex == 3
        }
        assertEquals(0, overrunRestSplit.computedRestSeconds)
        assertEquals(5, overrunRestSplit.sendOffOverrunSeconds)
    }

    @Test
    fun roomEntityMapper_expandsRepeatGroupAndCssCalculatorMatchesFormula() {
        val workout = StructuredWorkoutEntity(
            id = 42L,
            name = "8x50m Palmar",
            modality = StructuredModality.NATACAO.name,
            restMode = IntervalRestMode.SEND_OFF.name,
            poolLengthMeters = 25,
            defaultPaceToleranceSeconds = 3,
        )
        val steps = listOf(
            StructuredWorkoutStepEntity(
                id = 1,
                workoutId = 42L,
                stepOrder = 0,
                phaseType = IntervalPhaseType.AQUECIMENTO.name,
                repetitions = 1,
                targetType = IntervalTargetType.DISTANCE.name,
                targetDistanceMeters = 200,
            ),
            StructuredWorkoutStepEntity(
                id = 2,
                workoutId = 42L,
                stepOrder = 1,
                phaseType = IntervalPhaseType.TIRO.name,
                repetitions = 4,
                repeatGroupId = 1,
                targetType = IntervalTargetType.DISTANCE.name,
                targetDistanceMeters = 50,
                sendOffSeconds = 60,
                targetPaceSecondsPerUnit = 100,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
                swimEquipmentFocus = SwimEquipmentFocus.BRACO_PALMAR_PULLBUOY.name,
            ),
            StructuredWorkoutStepEntity(
                id = 3,
                workoutId = 42L,
                stepOrder = 2,
                phaseType = IntervalPhaseType.DESCANSO.name,
                repetitions = 4,
                repeatGroupId = 1,
                targetType = IntervalTargetType.TIME.name,
                sendOffSeconds = 60,
            ),
            StructuredWorkoutStepEntity(
                id = 4,
                workoutId = 42L,
                stepOrder = 3,
                phaseType = IntervalPhaseType.DESAQUECIMENTO.name,
                repetitions = 1,
                targetType = IntervalTargetType.DISTANCE.name,
                targetDistanceMeters = 100,
            ),
        )

        val plan = IntervalWorkoutPlan.fromEntities(workout, steps)
        val segments = plan.expandSegments()
        assertEquals(10, segments.size) // 1 warm + 4*(work+rest) + 1 cool
        assertEquals(IntervalPhaseType.AQUECIMENTO, segments.first().phaseType)
        assertEquals(IntervalPhaseType.DESAQUECIMENTO, segments.last().phaseType)
        assertEquals(SwimEquipmentFocus.BRACO_PALMAR_PULLBUOY, segments[1].spec.swimEquipmentFocus)
        assertEquals(97, segments[1].spec.targetPaceRange?.fastestSecondsPerUnit)
        assertEquals(103, segments[1].spec.targetPaceRange?.slowestSecondsPerUnit)

        // Teste CSS: 400m em 6:40 (400s) e 200m em 3:10 (190s) -> (400 - 190) / 2 = 105 s/100m (1:45 /100m)
        assertEquals(105, IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(400, 190))
        assertNull(IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(180, 200))
    }
}
