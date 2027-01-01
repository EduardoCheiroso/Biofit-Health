package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.IntervalTargetType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import kotlin.math.roundToInt

/**
 * Faixa de ritmo (pace) alvo em segundos por unidade:
 * - Corrida: segundos por km (ex.: 250 = 4:10 /km).
 * - Natação: segundos por 100 m (ex.: 105 = 1:45 /100m).
 *
 * Atenção: menor valor em segundos = ritmo mais rápido.
 */
data class PaceRange(
    val fastestSecondsPerUnit: Int,
    val slowestSecondsPerUnit: Int,
) {
    init {
        require(fastestSecondsPerUnit > 0) { "fastestSecondsPerUnit deve ser > 0" }
        require(slowestSecondsPerUnit >= fastestSecondsPerUnit) {
            "slowestSecondsPerUnit ($slowestSecondsPerUnit) deve ser >= fastestSecondsPerUnit ($fastestSecondsPerUnit)"
        }
    }

    val centerSecondsPerUnit: Int
        get() = ((fastestSecondsPerUnit + slowestSecondsPerUnit) / 2.0).roundToInt()

    companion object {
        fun fromSingleTarget(targetSecondsPerUnit: Int, toleranceSeconds: Int = 5): PaceRange {
            val safeTol = toleranceSeconds.coerceAtLeast(0)
            val fastest = (targetSecondsPerUnit - safeTol).coerceAtLeast(1)
            val slowest = targetSecondsPerUnit + safeTol
            return PaceRange(fastestSecondsPerUnit = fastest, slowestSecondsPerUnit = slowest)
        }
    }
}

enum class PaceZoneStatus(val labelPt: String) {
    TOO_FAST("Rápido demais"),
    ON_TARGET("No alvo"),
    TOO_SLOW("Abaixo do ritmo"),
    NO_TARGET("Sem alvo"),
}

data class SendOffRestResult(
    val restSeconds: Int,
    val overrunSeconds: Int,
)

data class IntervalStepSpec(
    val phaseType: IntervalPhaseType,
    val targetType: IntervalTargetType = IntervalTargetType.TIME,
    val targetDurationSeconds: Int? = null,
    val targetDistanceMeters: Int? = null,
    val restMode: IntervalRestMode = IntervalRestMode.FIXED_REST,
    val sendOffSeconds: Int? = null,
    val targetPaceRange: PaceRange? = null,
    val swimStrokeStyle: SwimStrokeStyle? = null,
    val swimEquipmentFocus: SwimEquipmentFocus? = null,
    val notes: String = "",
)

data class IntervalWorkoutBlock(
    val steps: List<IntervalStepSpec>,
    val repetitions: Int = 1,
    val skipFinalRest: Boolean = false,
) {
    init {
        require(steps.isNotEmpty()) { "Cada bloco deve conter ao menos um passo." }
        require(repetitions >= 1) { "repetitions deve ser >= 1." }
    }
}

data class IntervalWorkoutPlan(
    val workoutId: Long? = null,
    val name: String,
    val modality: StructuredModality,
    val defaultRestMode: IntervalRestMode = IntervalRestMode.FIXED_REST,
    val poolLengthMeters: Int? = null,
    val defaultPaceToleranceSeconds: Int = 5,
    val blocks: List<IntervalWorkoutBlock>,
) {
    /**
     * Expande todos os blocos e repetições em uma fila linear e determinística de segmentos.
     */
    fun expandSegments(): List<PlannedPhaseSegment> {
        val result = mutableListOf<PlannedPhaseSegment>()
        var globalIndex = 0
        for (block in blocks) {
            for (rep in 1..block.repetitions) {
                block.steps.forEachIndexed { stepIdx, step ->
                    val isLastRepFinalRest = block.skipFinalRest &&
                        rep == block.repetitions &&
                        stepIdx == block.steps.lastIndex &&
                        step.phaseType == IntervalPhaseType.DESCANSO
                    if (!isLastRepFinalRest) {
                        result += PlannedPhaseSegment(
                            segmentIndex = globalIndex++,
                            phaseType = step.phaseType,
                            repetitionIndex = rep,
                            repetitionTotal = block.repetitions,
                            spec = step,
                        )
                    }
                }
            }
        }
        return result
    }

    companion object {
        /**
         * Constrói um [IntervalWorkoutPlan] executável a partir das entidades Room.
         * Passos consecutivos com o mesmo `repeatGroupId` não-nulo formam um bloco repetido.
         */
        fun fromEntities(
            workout: StructuredWorkoutEntity,
            steps: List<StructuredWorkoutStepEntity>,
        ): IntervalWorkoutPlan {
            val modality = StructuredModality.fromName(workout.modality)
            val defaultRestMode = IntervalRestMode.fromName(workout.restMode)
            val sortedSteps = steps.sortedWith(compareBy<StructuredWorkoutStepEntity> { it.stepOrder }.thenBy { it.id })

            val blocks = mutableListOf<IntervalWorkoutBlock>()
            var i = 0
            while (i < sortedSteps.size) {
                val first = sortedSteps[i]
                val groupId = first.repeatGroupId
                if (groupId != null) {
                    val groupEntities = mutableListOf<StructuredWorkoutStepEntity>()
                    while (i < sortedSteps.size && sortedSteps[i].repeatGroupId == groupId) {
                        groupEntities += sortedSteps[i]
                        i++
                    }
                    val reps = groupEntities.maxOf { it.repetitions.coerceAtLeast(1) }
                    blocks += IntervalWorkoutBlock(
                        steps = groupEntities.map { it.toSpec(defaultRestMode, workout.defaultPaceToleranceSeconds) },
                        repetitions = reps,
                    )
                } else {
                    blocks += IntervalWorkoutBlock(
                        steps = listOf(first.toSpec(defaultRestMode, workout.defaultPaceToleranceSeconds)),
                        repetitions = first.repetitions.coerceAtLeast(1),
                    )
                    i++
                }
            }

            return IntervalWorkoutPlan(
                workoutId = workout.id.takeIf { it > 0L },
                name = workout.name,
                modality = modality,
                defaultRestMode = defaultRestMode,
                poolLengthMeters = workout.poolLengthMeters,
                defaultPaceToleranceSeconds = workout.defaultPaceToleranceSeconds,
                blocks = blocks,
            )
        }

        private fun StructuredWorkoutStepEntity.toSpec(
            defaultRestMode: IntervalRestMode,
            defaultToleranceSeconds: Int,
        ): IntervalStepSpec {
            val effectiveRestMode = restModeOverride?.let { IntervalRestMode.fromName(it) } ?: defaultRestMode
            val tol = (paceToleranceSeconds ?: defaultToleranceSeconds).coerceAtLeast(0)
            val paceRange = when {
                targetPaceMinSecondsPerUnit != null && targetPaceMaxSecondsPerUnit != null -> {
                    val minVal = minOf(targetPaceMinSecondsPerUnit, targetPaceMaxSecondsPerUnit).coerceAtLeast(1)
                    val maxVal = maxOf(targetPaceMinSecondsPerUnit, targetPaceMaxSecondsPerUnit).coerceAtLeast(minVal)
                    PaceRange(fastestSecondsPerUnit = minVal, slowestSecondsPerUnit = maxVal)
                }
                targetPaceSecondsPerUnit != null && targetPaceSecondsPerUnit > 0 -> {
                    PaceRange.fromSingleTarget(targetPaceSecondsPerUnit, tol)
                }
                else -> null
            }

            return IntervalStepSpec(
                phaseType = IntervalPhaseType.fromName(phaseType),
                targetType = IntervalTargetType.fromName(targetType),
                targetDurationSeconds = targetDurationSeconds,
                targetDistanceMeters = targetDistanceMeters,
                restMode = effectiveRestMode,
                sendOffSeconds = sendOffSeconds,
                targetPaceRange = paceRange,
                swimStrokeStyle = SwimStrokeStyle.fromName(swimStrokeStyle),
                swimEquipmentFocus = SwimEquipmentFocus.fromName(swimEquipmentFocus),
                notes = notes,
            )
        }
    }
}

data class PlannedPhaseSegment(
    val segmentIndex: Int,
    val phaseType: IntervalPhaseType,
    val repetitionIndex: Int,
    val repetitionTotal: Int,
    val spec: IntervalStepSpec,
)

data class CompletedPhaseSplit(
    val lapIndex: Int,
    val phaseType: IntervalPhaseType,
    val repetitionIndex: Int,
    val repetitionTotal: Int,
    val durationSeconds: Int,
    val distanceMeters: Double,
    val paceSecondsPerUnit: Int?,
    val targetPaceSecondsPerUnit: Int? = null,
    val paceZoneStatus: PaceZoneStatus,
    val restMode: IntervalRestMode,
    val sendOffSeconds: Int?,
    val computedRestSeconds: Int?,
    val sendOffOverrunSeconds: Int = 0,
    val strokeCount: Int? = null,
    val swolfScore: Int? = null,
    val swimStrokeStyle: SwimStrokeStyle? = null,
    val swimEquipmentFocus: SwimEquipmentFocus? = null,
    val notes: String = "",
)

enum class IntervalEngineStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED,
}

sealed interface IntervalTransitionEvent {
    data class WorkoutStarted(val firstSegment: PlannedPhaseSegment) : IntervalTransitionEvent
    data class PhaseChanged(
        val completedSplit: CompletedPhaseSplit,
        val nextSegment: PlannedPhaseSegment,
        val computedSendOffRestSeconds: Int? = null,
        val sendOffOverrunSeconds: Int = 0,
    ) : IntervalTransitionEvent

    data class WorkoutCompleted(
        val finalSplit: CompletedPhaseSplit,
        val allSplits: List<CompletedPhaseSplit>,
    ) : IntervalTransitionEvent
}

data class IntervalEngineState(
    val status: IntervalEngineStatus,
    val modality: StructuredModality,
    val currentSegmentIndex: Int,
    val totalSegments: Int,
    val currentPhase: IntervalPhaseType?,
    val currentSegment: PlannedPhaseSegment?,
    val nextSegment: PlannedPhaseSegment?,
    val phaseElapsedSeconds: Int,
    val phaseElapsedDistanceMeters: Double,
    val phaseTargetDurationSeconds: Int?,
    val phaseRemainingSeconds: Int?,
    val phaseRemainingDistanceMeters: Double?,
    val totalElapsedSeconds: Int,
    val totalDistanceMeters: Double,
    val currentPhasePaceSecondsPerUnit: Int?,
    val paceZoneStatus: PaceZoneStatus,
    val lastSendOffOverrunSeconds: Int,
    val completedSplits: List<CompletedPhaseSplit>,
)

/**
 * Funções matemáticas puras de alta performance para Corrida e Natação.
 */
object IntervalPerformanceMetrics {

    /**
     * Calcula descanso restante real no modo send-off (intervalo de saída):
     * se o atleta nadar mais devagar, o descanso encolhe; se estourar o send-off,
     * o descanso é 0 e `overrunSeconds` indica o atraso.
     */
    fun calculateSendOffRest(
        sendOffSeconds: Int,
        workDurationSeconds: Int,
    ): SendOffRestResult {
        val safeSendOff = sendOffSeconds.coerceAtLeast(0)
        val safeWork = workDurationSeconds.coerceAtLeast(0)
        val remaining = (safeSendOff - safeWork).coerceAtLeast(0)
        val overrun = (safeWork - safeSendOff).coerceAtLeast(0)
        return SendOffRestResult(restSeconds = remaining, overrunSeconds = overrun)
    }

    /**
     * Calcula pace em segundos/km (Corrida) ou segundos/100m (Natação).
     */
    fun calculatePaceSecondsPerUnit(
        modality: StructuredModality,
        distanceMeters: Double,
        durationSeconds: Int,
    ): Int? {
        if (durationSeconds <= 0 || distanceMeters <= 0.0) return null
        return when (modality) {
            StructuredModality.CORRIDA -> {
                if (distanceMeters < 20.0) return null
                val km = distanceMeters / 1000.0
                (durationSeconds / km).roundToInt().coerceIn(60, 5999)
            }
            StructuredModality.NATACAO -> {
                if (distanceMeters < 10.0) return null
                val hundreds = distanceMeters / 100.0
                (durationSeconds / hundreds).roundToInt().coerceIn(30, 3600)
            }
        }
    }

    /**
     * Avalia se o ritmo atual está dentro da faixa alvo (menor valor = mais rápido).
     */
    fun evaluatePaceZone(
        actualPaceSecondsPerUnit: Int?,
        targetRange: PaceRange?,
    ): PaceZoneStatus {
        if (targetRange == null || actualPaceSecondsPerUnit == null) return PaceZoneStatus.NO_TARGET
        return when {
            actualPaceSecondsPerUnit < targetRange.fastestSecondsPerUnit -> PaceZoneStatus.TOO_FAST
            actualPaceSecondsPerUnit > targetRange.slowestSecondsPerUnit -> PaceZoneStatus.TOO_SLOW
            else -> PaceZoneStatus.ON_TARGET
        }
    }

    /**
     * Índice SWOLF = tempo em segundos + número de braçadas (menor é mais eficiente).
     */
    fun calculateSwolf(durationSeconds: Int, strokeCount: Int?): Int? {
        if (durationSeconds <= 0 || strokeCount == null || strokeCount <= 0) return null
        return durationSeconds + strokeCount
    }

    /**
     * Teste CSS (Critical Swim Speed): protocolo 400m + 200m.
     * CSS (m/s) = (400 - 200) / (t400 - t200) -> pace de limiar em seg/100m = (t400 - t200) / 2.
     */
    fun calculateCssPaceSecondsPer100m(
        time400mSeconds: Int,
        time200mSeconds: Int,
    ): Int? {
        if (time400mSeconds <= 0 || time200mSeconds <= 0) return null
        val diff = time400mSeconds - time200mSeconds
        if (diff <= 0) return null
        return (diff / 2.0).roundToInt().coerceAtLeast(30)
    }

    /**
     * Calcula o delta de Negative Split entre a 2ª metade e a 1ª metade dos tiros (TIRO).
     * Retorna valor negativo quando a 2ª metade foi mais rápida que a 1ª (negative split).
     */
    fun calculateNegativeSplitDeltaSeconds(splits: List<CompletedPhaseSplit>): Int? {
        val workPaces = splits
            .filter { it.phaseType == IntervalPhaseType.TIRO }
            .mapNotNull { it.paceSecondsPerUnit }
        if (workPaces.size < 2) return null
        val half = workPaces.size / 2
        val firstHalfAvg = workPaces.take(half).average()
        val secondHalfAvg = workPaces.takeLast(half).average()
        return (secondHalfAvg - firstHalfAvg).roundToInt()
    }
}

/**
 * Máquina de estados compartilhada para treinos intervalados (Corrida e Natação).
 *
 * Inspirada no modelo de `Workout` / `Step` / `RepeatStep` do RunnerUp (GPL-3.0),
 * implementada em Kotlin puro (sem dependência de Android) para ser determinística,
 * leve e 100% testável em JUnit.
 */
class IntervalWorkoutEngine(
    val plan: IntervalWorkoutPlan,
) {
    val segments: List<PlannedPhaseSegment> = plan.expandSegments()

    private var status: IntervalEngineStatus = IntervalEngineStatus.IDLE
    private var currentIndex: Int = 0
    private var phaseElapsedSeconds: Int = 0
    private var phaseElapsedDistanceMeters: Double = 0.0
    private var currentPhaseEffectiveDurationSeconds: Int? = null
    private var currentRestComputedFromSendOff: Int? = null
    private var lastWorkDurationSeconds: Int = 0
    private var lastWorkSendOffSeconds: Int? = null
    private var lastSendOffOverrunSeconds: Int = 0
    private var totalElapsedSeconds: Int = 0
    private var totalDistanceMeters: Double = 0.0
    private val completedSplits = mutableListOf<CompletedPhaseSplit>()

    init {
        require(segments.isNotEmpty()) { "O plano de treino deve gerar ao menos 1 segmento." }
    }

    fun currentState(): IntervalEngineState {
        val current = if (status == IntervalEngineStatus.COMPLETED) null else segments.getOrNull(currentIndex)
        val next = if (status == IntervalEngineStatus.COMPLETED) null else segments.getOrNull(currentIndex + 1)
        val targetDuration = current?.let { resolveEffectiveDuration(it) }
        val remainingSec = targetDuration?.let { (it - phaseElapsedSeconds).coerceAtLeast(0) }
        val targetDist = current?.spec?.targetDistanceMeters?.toDouble()
        val remainingDist = targetDist?.let { (it - phaseElapsedDistanceMeters).coerceAtLeast(0.0) }
        val currentPace = IntervalPerformanceMetrics.calculatePaceSecondsPerUnit(
            modality = plan.modality,
            distanceMeters = phaseElapsedDistanceMeters,
            durationSeconds = phaseElapsedSeconds,
        )
        val paceZone = IntervalPerformanceMetrics.evaluatePaceZone(
            actualPaceSecondsPerUnit = currentPace,
            targetRange = current?.spec?.targetPaceRange,
        )

        return IntervalEngineState(
            status = status,
            modality = plan.modality,
            currentSegmentIndex = if (status == IntervalEngineStatus.COMPLETED) segments.size else currentIndex,
            totalSegments = segments.size,
            currentPhase = current?.phaseType,
            currentSegment = current,
            nextSegment = next,
            phaseElapsedSeconds = phaseElapsedSeconds,
            phaseElapsedDistanceMeters = phaseElapsedDistanceMeters,
            phaseTargetDurationSeconds = targetDuration,
            phaseRemainingSeconds = remainingSec,
            phaseRemainingDistanceMeters = remainingDist,
            totalElapsedSeconds = totalElapsedSeconds,
            totalDistanceMeters = totalDistanceMeters,
            currentPhasePaceSecondsPerUnit = currentPace,
            paceZoneStatus = paceZone,
            lastSendOffOverrunSeconds = lastSendOffOverrunSeconds,
            completedSplits = completedSplits.toList(),
        )
    }

    fun start(): List<IntervalTransitionEvent> {
        if (status != IntervalEngineStatus.IDLE) return emptyList()
        status = IntervalEngineStatus.RUNNING
        currentIndex = 0
        phaseElapsedSeconds = 0
        phaseElapsedDistanceMeters = 0.0
        currentPhaseEffectiveDurationSeconds = segments.first().spec.targetDurationSeconds
        currentRestComputedFromSendOff = null
        lastSendOffOverrunSeconds = 0
        return listOf(IntervalTransitionEvent.WorkoutStarted(segments.first()))
    }

    fun pause() {
        if (status == IntervalEngineStatus.RUNNING) {
            status = IntervalEngineStatus.PAUSED
        }
    }

    fun resume() {
        if (status == IntervalEngineStatus.PAUSED) {
            status = IntervalEngineStatus.RUNNING
        }
    }

    /**
     * Avança o relógio (e opcionalmente a distância via GPS/piscina) da fase atual.
     * Transiciona automaticamente quando o alvo de tempo ou distância é atingido.
     */
    fun advanceBy(
        deltaSeconds: Int,
        deltaDistanceMeters: Double = 0.0,
    ): List<IntervalTransitionEvent> {
        if (status != IntervalEngineStatus.RUNNING) return emptyList()
        val safeSec = deltaSeconds.coerceAtLeast(0)
        val safeDist = deltaDistanceMeters.coerceAtLeast(0.0)
        if (safeSec == 0 && safeDist == 0.0) return emptyList()

        phaseElapsedSeconds += safeSec
        phaseElapsedDistanceMeters += safeDist
        totalElapsedSeconds += safeSec
        totalDistanceMeters += safeDist

        val current = segments.getOrNull(currentIndex) ?: return emptyList()
        val effectiveDuration = resolveEffectiveDuration(current)
        val shouldCompleteByTime = effectiveDuration != null &&
            (current.spec.targetType == IntervalTargetType.TIME || current.phaseType == IntervalPhaseType.DESCANSO) &&
            phaseElapsedSeconds >= effectiveDuration

        val targetDistance = current.spec.targetDistanceMeters
        val shouldCompleteByDistance = current.spec.targetType == IntervalTargetType.DISTANCE &&
            targetDistance != null &&
            targetDistance > 0 &&
            phaseElapsedDistanceMeters >= targetDistance.toDouble()

        return if (shouldCompleteByTime || shouldCompleteByDistance) {
            finalizeCurrentAndAdvance(
                overrideDurationSeconds = null,
                overrideDistanceMeters = null,
                strokeCount = null,
            )
        } else {
            emptyList()
        }
    }

    /**
     * Conclui manualmente a fase atual (ex.: toque no botão grande no Modo Borda da natação
     * ou avanço manual de lap na corrida).
     */
    fun completeCurrentPhase(
        actualDurationSeconds: Int? = null,
        actualDistanceMeters: Double? = null,
        strokeCount: Int? = null,
    ): List<IntervalTransitionEvent> {
        if (status != IntervalEngineStatus.RUNNING && status != IntervalEngineStatus.PAUSED) {
            return emptyList()
        }
        if (status == IntervalEngineStatus.PAUSED) {
            status = IntervalEngineStatus.RUNNING
        }
        return finalizeCurrentAndAdvance(
            overrideDurationSeconds = actualDurationSeconds,
            overrideDistanceMeters = actualDistanceMeters,
            strokeCount = strokeCount,
        )
    }

    private fun finalizeCurrentAndAdvance(
        overrideDurationSeconds: Int?,
        overrideDistanceMeters: Double?,
        strokeCount: Int?,
    ): List<IntervalTransitionEvent> {
        val current = segments.getOrNull(currentIndex) ?: return emptyList()

        val finalDuration = (overrideDurationSeconds ?: phaseElapsedSeconds).coerceAtLeast(0)
        if (overrideDurationSeconds != null && overrideDurationSeconds > phaseElapsedSeconds) {
            totalElapsedSeconds += (overrideDurationSeconds - phaseElapsedSeconds)
        }

        val finalDistance = when {
            overrideDistanceMeters != null -> {
                val safe = overrideDistanceMeters.coerceAtLeast(0.0)
                if (safe > phaseElapsedDistanceMeters) {
                    totalDistanceMeters += (safe - phaseElapsedDistanceMeters)
                }
                safe
            }
            phaseElapsedDistanceMeters > 0.0 -> phaseElapsedDistanceMeters
            // Na natação (sem GPS), se a fase tem distância alvo fixa, assume a distância da série
            plan.modality == StructuredModality.NATACAO && current.spec.targetDistanceMeters != null -> {
                val d = current.spec.targetDistanceMeters.toDouble()
                totalDistanceMeters += d
                d
            }
            else -> 0.0
        }

        val pace = IntervalPerformanceMetrics.calculatePaceSecondsPerUnit(
            modality = plan.modality,
            distanceMeters = finalDistance,
            durationSeconds = finalDuration,
        )
        val paceZone = IntervalPerformanceMetrics.evaluatePaceZone(
            actualPaceSecondsPerUnit = pace,
            targetRange = current.spec.targetPaceRange,
        )
        val swolf = if (plan.modality == StructuredModality.NATACAO) {
            IntervalPerformanceMetrics.calculateSwolf(finalDuration, strokeCount)
        } else {
            null
        }

        val split = CompletedPhaseSplit(
            lapIndex = completedSplits.size + 1,
            phaseType = current.phaseType,
            repetitionIndex = current.repetitionIndex,
            repetitionTotal = current.repetitionTotal,
            durationSeconds = finalDuration,
            distanceMeters = finalDistance,
            paceSecondsPerUnit = pace,
            targetPaceSecondsPerUnit = current.spec.targetPaceRange?.centerSecondsPerUnit,
            paceZoneStatus = paceZone,
            restMode = current.spec.restMode,
            sendOffSeconds = current.spec.sendOffSeconds,
            computedRestSeconds = if (current.phaseType == IntervalPhaseType.DESCANSO) {
                currentRestComputedFromSendOff ?: finalDuration
            } else {
                null
            },
            sendOffOverrunSeconds = if (current.phaseType == IntervalPhaseType.DESCANSO) {
                lastSendOffOverrunSeconds
            } else {
                0
            },
            strokeCount = strokeCount,
            swolfScore = swolf,
            swimStrokeStyle = current.spec.swimStrokeStyle,
            swimEquipmentFocus = current.spec.swimEquipmentFocus,
            notes = current.spec.notes,
        )
        completedSplits += split

        if (current.phaseType == IntervalPhaseType.TIRO) {
            lastWorkDurationSeconds = finalDuration
            lastWorkSendOffSeconds = current.spec.sendOffSeconds
        }

        val events = mutableListOf<IntervalTransitionEvent>()
        var nextIdx = currentIndex + 1

        if (nextIdx >= segments.size) {
            status = IntervalEngineStatus.COMPLETED
            currentIndex = segments.size
            resetPhaseCounters()
            events += IntervalTransitionEvent.WorkoutCompleted(
                finalSplit = split,
                allSplits = completedSplits.toList(),
            )
            return events
        }

        var nextSegment = segments[nextIdx]
        var computedSendOffRest: Int? = null
        var sendOffOverrun = 0

        if (nextSegment.phaseType == IntervalPhaseType.DESCANSO &&
            nextSegment.spec.restMode == IntervalRestMode.SEND_OFF
        ) {
            val sendOff = nextSegment.spec.sendOffSeconds ?: lastWorkSendOffSeconds
            if (sendOff != null && sendOff > 0) {
                val calc = IntervalPerformanceMetrics.calculateSendOffRest(
                    sendOffSeconds = sendOff,
                    workDurationSeconds = lastWorkDurationSeconds,
                )
                computedSendOffRest = calc.restSeconds
                sendOffOverrun = calc.overrunSeconds
                lastSendOffOverrunSeconds = calc.overrunSeconds

                // Se estourou o send-off (descanso restante == 0s), registra o descanso zerado
                // e já avança direto para a próxima fase (próximo tiro ou desaquecimento).
                if (calc.restSeconds == 0) {
                    val zeroRestSplit = CompletedPhaseSplit(
                        lapIndex = completedSplits.size + 1,
                        phaseType = IntervalPhaseType.DESCANSO,
                        repetitionIndex = nextSegment.repetitionIndex,
                        repetitionTotal = nextSegment.repetitionTotal,
                        durationSeconds = 0,
                        distanceMeters = 0.0,
                        paceSecondsPerUnit = null,
                        paceZoneStatus = PaceZoneStatus.NO_TARGET,
                        restMode = IntervalRestMode.SEND_OFF,
                        sendOffSeconds = sendOff,
                        computedRestSeconds = 0,
                        sendOffOverrunSeconds = calc.overrunSeconds,
                        swimStrokeStyle = nextSegment.spec.swimStrokeStyle,
                        swimEquipmentFocus = nextSegment.spec.swimEquipmentFocus,
                        notes = nextSegment.spec.notes,
                    )
                    completedSplits += zeroRestSplit

                    nextIdx += 1
                    if (nextIdx >= segments.size) {
                        status = IntervalEngineStatus.COMPLETED
                        currentIndex = segments.size
                        resetPhaseCounters()
                        events += IntervalTransitionEvent.WorkoutCompleted(
                            finalSplit = zeroRestSplit,
                            allSplits = completedSplits.toList(),
                        )
                        return events
                    }
                    nextSegment = segments[nextIdx]
                    currentIndex = nextIdx
                    resetPhaseCounters()
                    currentPhaseEffectiveDurationSeconds = nextSegment.spec.targetDurationSeconds
                    currentRestComputedFromSendOff = null
                    events += IntervalTransitionEvent.PhaseChanged(
                        completedSplit = split,
                        nextSegment = nextSegment,
                        computedSendOffRestSeconds = 0,
                        sendOffOverrunSeconds = calc.overrunSeconds,
                    )
                    return events
                }
            }
        } else {
            lastSendOffOverrunSeconds = 0
        }

        currentIndex = nextIdx
        resetPhaseCounters()
        currentPhaseEffectiveDurationSeconds = computedSendOffRest ?: nextSegment.spec.targetDurationSeconds
        currentRestComputedFromSendOff = computedSendOffRest

        events += IntervalTransitionEvent.PhaseChanged(
            completedSplit = split,
            nextSegment = nextSegment,
            computedSendOffRestSeconds = computedSendOffRest,
            sendOffOverrunSeconds = sendOffOverrun,
        )
        return events
    }

    private fun resolveEffectiveDuration(segment: PlannedPhaseSegment): Int? {
        return currentPhaseEffectiveDurationSeconds ?: segment.spec.targetDurationSeconds
    }

    private fun resetPhaseCounters() {
        phaseElapsedSeconds = 0
        phaseElapsedDistanceMeters = 0.0
    }
}
