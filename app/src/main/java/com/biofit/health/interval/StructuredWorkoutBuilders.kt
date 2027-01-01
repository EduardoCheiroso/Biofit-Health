package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.IntervalTargetType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import java.util.Locale

data class SwimBlockDraft(
    val repetitions: Int = 8,
    val distanceMeters: Int = 50,
    val restSeconds: Int = 30,
    val sendOffSeconds: Int = 75,
    val strokeStyle: SwimStrokeStyle = SwimStrokeStyle.CRAWL,
    val equipmentFocus: SwimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
)

object StructuredWorkoutFormatters {
    fun formatSwimPace(paceSecondsPer100m: Int?): String {
        if (paceSecondsPer100m == null || paceSecondsPer100m <= 0) return "--:-- /100m"
        val min = paceSecondsPer100m / 60
        val sec = paceSecondsPer100m % 60
        return String.format(Locale.US, "%d:%02d /100m", min, sec)
    }

    fun formatRunPace(paceSecondsPerKm: Int?): String {
        if (paceSecondsPerKm == null || paceSecondsPerKm <= 0) return "--:-- /km"
        val min = paceSecondsPerKm / 60
        val sec = paceSecondsPerKm % 60
        return String.format(Locale.US, "%d:%02d /km", min, sec)
    }

    fun formatClock(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun parseMinutesSeconds(minutesText: String, secondsText: String): Int? {
        val m = minutesText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
        val s = secondsText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
        val total = m * 60 + s
        return total.takeIf { it > 0 }
    }
}

object StructuredWorkoutBuilders {

    /**
     * Constrói a lista de passos Room para um treino estruturado de tiros na Corrida.
     */
    fun buildRunningSteps(
        workoutId: Long = 0L,
        warmupMinutes: Int,
        repetitions: Int,
        workTargetType: IntervalTargetType,
        workTargetValue: Int,
        targetPaceSecondsPerKm: Int?,
        paceToleranceSeconds: Int,
        restSeconds: Int,
        cooldownMinutes: Int,
    ): List<StructuredWorkoutStepEntity> {
        val steps = mutableListOf<StructuredWorkoutStepEntity>()
        var order = 0
        val safeReps = repetitions.coerceIn(1, 50)
        val safeTol = paceToleranceSeconds.coerceIn(0, 60)

        if (warmupMinutes > 0) {
            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order++,
                phaseType = IntervalPhaseType.AQUECIMENTO.name,
                repetitions = 1,
                repeatGroupId = null,
                targetType = IntervalTargetType.TIME.name,
                targetDurationSeconds = warmupMinutes * 60,
                restModeOverride = IntervalRestMode.FIXED_REST.name,
            )
        }

        val workDuration = if (workTargetType == IntervalTargetType.TIME) workTargetValue.coerceAtLeast(10) else null
        val workDistance = if (workTargetType == IntervalTargetType.DISTANCE) workTargetValue.coerceAtLeast(50) else null

        steps += StructuredWorkoutStepEntity(
            workoutId = workoutId,
            stepOrder = order++,
            phaseType = IntervalPhaseType.TIRO.name,
            repetitions = safeReps,
            repeatGroupId = 1,
            targetType = workTargetType.name,
            targetDurationSeconds = workDuration,
            targetDistanceMeters = workDistance,
            restModeOverride = IntervalRestMode.FIXED_REST.name,
            targetPaceSecondsPerUnit = targetPaceSecondsPerKm?.takeIf { it > 0 },
            paceToleranceSeconds = safeTol,
        )

        if (restSeconds > 0) {
            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order++,
                phaseType = IntervalPhaseType.DESCANSO.name,
                repetitions = safeReps,
                repeatGroupId = 1,
                targetType = IntervalTargetType.TIME.name,
                targetDurationSeconds = restSeconds.coerceAtLeast(5),
                restModeOverride = IntervalRestMode.FIXED_REST.name,
            )
        }

        if (cooldownMinutes > 0) {
            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order,
                phaseType = IntervalPhaseType.DESAQUECIMENTO.name,
                repetitions = 1,
                repeatGroupId = null,
                targetType = IntervalTargetType.TIME.name,
                targetDurationSeconds = cooldownMinutes * 60,
                restModeOverride = IntervalRestMode.FIXED_REST.name,
            )
        }
        return steps
    }

    /**
     * Constrói a lista de passos Room para um treino estruturado de Natação (Modo Piscina)
     * com múltiplos blocos de Estilo + Equipamento/Foco, em Descanso Fixo ou Send-off.
     */
    fun buildSwimmingSteps(
        workoutId: Long = 0L,
        restMode: IntervalRestMode,
        warmupDistanceMeters: Int,
        blocks: List<SwimBlockDraft>,
        cooldownDistanceMeters: Int,
    ): List<StructuredWorkoutStepEntity> {
        val steps = mutableListOf<StructuredWorkoutStepEntity>()
        var order = 0

        if (warmupDistanceMeters > 0) {
            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order++,
                phaseType = IntervalPhaseType.AQUECIMENTO.name,
                repetitions = 1,
                repeatGroupId = null,
                targetType = IntervalTargetType.DISTANCE.name,
                targetDistanceMeters = warmupDistanceMeters,
                restModeOverride = restMode.name,
                swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
                swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO.name,
            )
        }

        blocks.forEachIndexed { idx, block ->
            val groupId = idx + 1
            val safeReps = block.repetitions.coerceIn(1, 100)
            val safeDist = block.distanceMeters.coerceAtLeast(25)
            val safeSendOff = if (restMode == IntervalRestMode.SEND_OFF) block.sendOffSeconds.coerceAtLeast(20) else null
            val safeRest = if (restMode == IntervalRestMode.FIXED_REST) block.restSeconds.coerceAtLeast(5) else null

            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order++,
                phaseType = IntervalPhaseType.TIRO.name,
                repetitions = safeReps,
                repeatGroupId = groupId,
                targetType = IntervalTargetType.DISTANCE.name,
                targetDistanceMeters = safeDist,
                restModeOverride = restMode.name,
                sendOffSeconds = safeSendOff,
                swimStrokeStyle = block.strokeStyle.name,
                swimEquipmentFocus = block.equipmentFocus.name,
            )

            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order++,
                phaseType = IntervalPhaseType.DESCANSO.name,
                repetitions = safeReps,
                repeatGroupId = groupId,
                targetType = IntervalTargetType.TIME.name,
                targetDurationSeconds = safeRest,
                restModeOverride = restMode.name,
                sendOffSeconds = safeSendOff,
                swimStrokeStyle = block.strokeStyle.name,
                swimEquipmentFocus = block.equipmentFocus.name,
            )
        }

        if (cooldownDistanceMeters > 0) {
            steps += StructuredWorkoutStepEntity(
                workoutId = workoutId,
                stepOrder = order,
                phaseType = IntervalPhaseType.DESAQUECIMENTO.name,
                repetitions = 1,
                repeatGroupId = null,
                targetType = IntervalTargetType.DISTANCE.name,
                targetDistanceMeters = cooldownDistanceMeters,
                restModeOverride = restMode.name,
                swimStrokeStyle = SwimStrokeStyle.COSTAS.name,
                swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO.name,
            )
        }

        return steps
    }

    /**
     * Converte os splits concluídos de uma sessão de piscina em entidades Room
     * `StructuredWorkoutLapEntity` prontas para persistência.
     */
    fun mapSwimSplitsToLapEntities(
        workoutId: Long?,
        sessionTimestamp: Long,
        poolLengthMeters: Int,
        splits: List<CompletedPhaseSplit>,
    ): List<StructuredWorkoutLapEntity> {
        return splits.mapIndexed { idx, split ->
            StructuredWorkoutLapEntity(
                workoutId = workoutId,
                runSessionId = null,
                sessionTimestamp = sessionTimestamp,
                modality = StructuredModality.NATACAO.name,
                lapIndex = idx + 1,
                phaseType = split.phaseType.name,
                repetitionIndex = split.repetitionIndex,
                repetitionTotal = split.repetitionTotal,
                durationSeconds = split.durationSeconds.coerceAtLeast(0),
                distanceMeters = split.distanceMeters.coerceAtLeast(0.0),
                paceSecondsPerUnit = split.paceSecondsPerUnit,
                targetPaceSecondsPerUnit = split.targetPaceSecondsPerUnit,
                restMode = split.restMode.name,
                sendOffSeconds = split.sendOffSeconds,
                computedRestSeconds = split.computedRestSeconds,
                sendOffOverrunSeconds = split.sendOffOverrunSeconds,
                poolLengthMeters = poolLengthMeters,
                strokeCount = split.strokeCount,
                swolfScore = split.swolfScore,
                swimStrokeStyle = split.swimStrokeStyle?.name,
                swimEquipmentFocus = split.swimEquipmentFocus?.name,
                notes = split.notes,
            )
        }
    }

    /**
     * Resume um treino estruturado em uma linha curta para exibição nos cartões.
     */
    fun summarizeSteps(steps: List<StructuredWorkoutStepEntity>, modality: StructuredModality): String {
        if (steps.isEmpty()) return "Sem etapas configuradas"
        val sorted = steps.sortedBy { it.stepOrder }
        val parts = mutableListOf<String>()
        var i = 0
        while (i < sorted.size) {
            val s = sorted[i]
            val phase = IntervalPhaseType.fromName(s.phaseType)
            when (phase) {
                IntervalPhaseType.AQUECIMENTO -> {
                    val label = s.targetDistanceMeters?.let { "Aq ${it}m" }
                        ?: s.targetDurationSeconds?.let { "Aq ${it / 60}min" }
                        ?: "Aquecimento"
                    parts += label
                    i++
                }
                IntervalPhaseType.DESAQUECIMENTO -> {
                    val label = s.targetDistanceMeters?.let { "Desaq ${it}m" }
                        ?: s.targetDurationSeconds?.let { "Desaq ${it / 60}min" }
                        ?: "Desaquecimento"
                    parts += label
                    i++
                }
                IntervalPhaseType.TIRO -> {
                    val nextRest = sorted.getOrNull(i + 1)?.takeIf {
                        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.DESCANSO &&
                            it.repeatGroupId != null && it.repeatGroupId == s.repeatGroupId
                    }
                    val target = s.targetDistanceMeters?.let { "${it}m" }
                        ?: s.targetDurationSeconds?.let { "${it}s" }
                        ?: "Livre"
                    val style = SwimStrokeStyle.fromName(s.swimStrokeStyle)?.labelPt
                    val restStr = when {
                        s.sendOffSeconds != null && s.sendOffSeconds > 0 -> "@ ${StructuredWorkoutFormatters.formatClock(s.sendOffSeconds)}"
                        nextRest?.targetDurationSeconds != null -> "desc ${nextRest.targetDurationSeconds}s"
                        else -> null
                    }
                    val paceStr = if (modality == StructuredModality.CORRIDA && s.targetPaceSecondsPerUnit != null) {
                        StructuredWorkoutFormatters.formatRunPace(s.targetPaceSecondsPerUnit)
                    } else null
                    val core = buildString {
                        append("${s.repetitions}x $target")
                        if (!style.isNullOrBlank()) append(" $style")
                        if (!paceStr.isNullOrBlank()) append(" ($paceStr)")
                        if (!restStr.isNullOrBlank()) append(" $restStr")
                    }
                    parts += core
                    i += if (nextRest != null) 2 else 1
                }
                IntervalPhaseType.DESCANSO -> {
                    i++
                }
            }
        }
        return parts.joinToString(" • ")
    }
}
