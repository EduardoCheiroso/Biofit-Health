package com.biofit.health.data

import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WeightUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class HistoricalSetInput(
    val weightKg: Double? = null,
    val assistanceKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val isWarmup: Boolean = false,
    val reachedFailure: Boolean = false,
)

data class HistoricalSessionInput(
    val sessionId: Long,
    val startedAt: Long,
    val hadPain: Boolean = false,
    val sets: List<HistoricalSetInput>,
)

data class NextLadderStepInfo(
    val stepId: Long,
    val title: String,
    val exerciseId: Long?,
    val targetHint: String,
)

data class ProgressionEvaluationInput(
    val trackingType: ExerciseTrackingType,
    val targetRepsMin: Int = 8,
    val targetRepsMax: Int = 12,
    val targetDurationSeconds: Int? = null,
    val minIncrementKg: Double? = null,
    val currentExerciseHadPain: Boolean = false,
    val recentCompletedSessions: List<HistoricalSessionInput>,
    val nextLadderStep: NextLadderStepInfo? = null,
)

enum class ProgressionSuggestionType {
    INCREASE_LOAD,
    INCREASE_REPS,
    INCREASE_TIME,
    DECREASE_ASSISTANCE,
    NEXT_LADDER_STEP,
    HOLD_PAIN,
    HOLD_FAILURE,
    HOLD_BELOW_TARGET,
    NO_SUGGESTION,
}

data class ProgressionSuggestion(
    val type: ProgressionSuggestionType,
    val title: String,
    val reason: String,
    val suggestedWeightKg: Double? = null,
    val suggestedAssistanceKg: Double? = null,
    val suggestedReps: Int? = null,
    val suggestedDurationSeconds: Int? = null,
    val nextLadderStep: NextLadderStepInfo? = null,
) {
    val shouldShowCard: Boolean
        get() = type != ProgressionSuggestionType.NO_SUGGESTION

    val canApply: Boolean
        get() = type == ProgressionSuggestionType.INCREASE_LOAD ||
            type == ProgressionSuggestionType.DECREASE_ASSISTANCE ||
            type == ProgressionSuggestionType.INCREASE_REPS ||
            type == ProgressionSuggestionType.INCREASE_TIME ||
            type == ProgressionSuggestionType.NEXT_LADDER_STEP

    fun formattedActionLabel(unit: WeightUnit): String {
        return when (type) {
            ProgressionSuggestionType.INCREASE_LOAD -> {
                val w = suggestedWeightKg ?: return "Aplicar carga"
                "Aplicar ${unit.formatWithUnit(w)}"
            }
            ProgressionSuggestionType.DECREASE_ASSISTANCE -> {
                val a = suggestedAssistanceKg ?: return "Aplicar alívio"
                if (a <= 0.0) "Aplicar sem alívio" else "Aplicar -${unit.formatWithUnit(a)}"
            }
            ProgressionSuggestionType.INCREASE_REPS -> {
                val r = suggestedReps ?: return "Aplicar reps"
                "Mirar $r reps"
            }
            ProgressionSuggestionType.INCREASE_TIME -> {
                val s = suggestedDurationSeconds ?: return "Aplicar tempo"
                "Mirar ${s}s"
            }
            ProgressionSuggestionType.NEXT_LADDER_STEP -> {
                if (nextLadderStep?.exerciseId != null) "Trocar para próximo degrau" else "Entendi"
            }
            else -> ""
        }
    }
}

/**
 * Motor puro de regras cautelosas de progressão (ACSM 2009 / Fisioterapia).
 * - Sem IA e 100% determinístico.
 * - Nunca altera carga ou exercício sozinho; apenas gera recomendação transparente.
 * - Não realiza diagnóstico clínico.
 */
object ProgressionSuggestionEngine {

    const val DEFAULT_INCREMENT_KG = 2.0
    const val MIN_INCREASE_RATIO = 0.02
    const val TARGET_INCREASE_RATIO = 0.05
    const val MAX_INCREASE_RATIO = 0.10

    fun evaluate(
        input: ProgressionEvaluationInput,
        displayUnit: WeightUnit = WeightUnit.KG,
    ): ProgressionSuggestion {
        // 1. Trava imediata: dor marcada no treino atual
        if (input.currentExerciseHadPain) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_PAIN,
                title = "Progressão pausada (dor marcada)",
                reason = "Você marcou dor/desconforto neste exercício hoje. Não sugerimos aumentar carga ou dificuldade — priorize conforto articular.",
            )
        }

        // Ordena sessões concluídas da mais recente para a mais antiga, mantendo apenas as que têm séries de trabalho
        val validSessions = input.recentCompletedSessions
            .sortedByDescending { it.startedAt }
            .map { session ->
                session.copy(sets = session.sets.filterNot { it.isWarmup })
            }
            .filter { it.sets.isNotEmpty() }

        if (validSessions.isEmpty()) {
            return noSuggestion()
        }

        // 2. Trava de dor nos treinos recentes (último ou últimos 2)
        val recentForPain = validSessions.take(2)
        if (recentForPain.any { it.hadPain }) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_PAIN,
                title = "Progressão pausada (dor recente)",
                reason = "Houve registro de dor/desconforto nos últimos treinos deste exercício. Mantenha ou reduza o estímulo até treinar sem dor.",
            )
        }

        // 3. Exige pelo menos 2 treinos concluídos seguidos para sugerir subida
        if (validSessions.size < 2) {
            return noSuggestion()
        }

        val lastTwo = validSessions.take(2)

        // 4. Trava de falha: não sugerir subida se houve série até a falha nos últimos 2 treinos
        if (lastTwo.any { session -> session.sets.any { it.reachedFailure } }) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_FAILURE,
                title = "Manter estímulo atual",
                reason = "Houve série marcada até a falha nos últimos 2 treinos. Consolide o volume com boa técnica e sem ir à falha antes de progredir.",
            )
        }

        val repsMin = input.targetRepsMin.coerceAtLeast(1)
        val repsMax = input.targetRepsMax.coerceAtLeast(repsMin)
        val incrementKg = (input.minIncrementKg?.takeIf { it > 0.0 }) ?: DEFAULT_INCREMENT_KG

        return when (input.trackingType) {
            ExerciseTrackingType.WEIGHT_REPS,
            ExerciseTrackingType.EXTRA_WEIGHT -> evaluateLoadProgression(
                trackingType = input.trackingType,
                lastTwo = lastTwo,
                repsMin = repsMin,
                repsMax = repsMax,
                incrementKg = incrementKg,
                displayUnit = displayUnit,
            )

            ExerciseTrackingType.REPS_ONLY -> evaluateCalisthenicsReps(
                lastTwo = lastTwo,
                repsMin = repsMin,
                repsMax = repsMax,
                nextLadderStep = input.nextLadderStep,
            )

            ExerciseTrackingType.TIME_SECONDS -> evaluateCalisthenicsTime(
                lastTwo = lastTwo,
                targetDurationSeconds = (input.targetDurationSeconds ?: 30).coerceAtLeast(5),
                nextLadderStep = input.nextLadderStep,
            )

            ExerciseTrackingType.ASSISTED -> evaluateAssistedProgression(
                lastTwo = lastTwo,
                repsMin = repsMin,
                repsMax = repsMax,
                incrementKg = incrementKg,
                nextLadderStep = input.nextLadderStep,
                displayUnit = displayUnit,
            )
        }
    }

    private fun evaluateLoadProgression(
        trackingType: ExerciseTrackingType,
        lastTwo: List<HistoricalSessionInput>,
        repsMin: Int,
        repsMax: Int,
        incrementKg: Double,
        displayUnit: WeightUnit,
    ): ProgressionSuggestion {
        val allSets = lastTwo.flatMap { it.sets }

        // Verifica se alguma série ficou abaixo da faixa alvo
        if (allSets.any { (it.reps ?: 0) < repsMin }) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_BELOW_TARGET,
                title = "Manter carga atual",
                reason = "Alguma série ficou abaixo da faixa alvo ($repsMin–$repsMax reps) nos últimos 2 treinos. Estabilize todas as séries dentro da faixa antes de subir.",
            )
        }

        // Regra ACSM + cautela: todas as séries nos 2 treinos seguidos passaram 1 ou 2+ reps do topo da faixa
        val allExceededTop = allSets.all { (it.reps ?: 0) >= repsMax + 1 }
        if (!allExceededTop) {
            return noSuggestion()
        }

        val latestSession = lastTwo.first()
        val currentLoadKg = latestSession.sets.mapNotNull { it.weightKg }.maxOrNull() ?: 0.0

        // Para EXTRA_WEIGHT com 0 kg atual, sugere começar com o menor incremento
        if (currentLoadKg <= 0.0) {
            if (trackingType == ExerciseTrackingType.EXTRA_WEIGHT) {
                return ProgressionSuggestion(
                    type = ProgressionSuggestionType.INCREASE_LOAD,
                    title = "Sugestão: adicionar +${displayUnit.formatWithUnit(incrementKg)}",
                    reason = "Todas as séries passaram do topo ($repsMax reps) por 2 treinos seguidos sem dor nem falha. Você pode iniciar com +${displayUnit.formatWithUnit(incrementKg)} e voltar à faixa $repsMin–$repsMax reps.",
                    suggestedWeightKg = incrementKg,
                    suggestedReps = repsMin,
                )
            }
            return noSuggestion()
        }

        val minStepRatio = incrementKg / currentLoadKg

        // Se o menor incremento já passa de 10% da carga atual, não sugerir subir carga: sugerir mais reps
        if (minStepRatio > MAX_INCREASE_RATIO + 1e-9) {
            val pctText = (minStepRatio * 100.0).roundToInt()
            val nextRepsTarget = (allSets.minOfOrNull { it.reps ?: repsMax } ?: (repsMax + 1)) + 1
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.INCREASE_REPS,
                title = "Sugestão: mais repetições primeiro",
                reason = "O menor incremento cadastrado (${displayUnit.formatWithUnit(incrementKg)}) equivale a +$pctText% sobre ${displayUnit.formatWithUnit(currentLoadKg)}, acima do limite seguro de 10%. Busque cerca de $nextRepsTarget reps antes de subir a carga.",
                suggestedReps = nextRepsTarget,
            )
        }

        // Escolhe múltiplo do incremento dentro de [2%, 10%], preferindo o mais próximo de ~5%
        val minSteps = max(1, ceil((currentLoadKg * MIN_INCREASE_RATIO) / incrementKg - 1e-9).toInt())
        val maxSteps = max(1, floor((currentLoadKg * MAX_INCREASE_RATIO) / incrementKg + 1e-9).toInt())

        val chosenSteps = if (minSteps <= maxSteps) {
            val idealDelta = currentLoadKg * TARGET_INCREASE_RATIO
            (minSteps..maxSteps).minByOrNull { steps ->
                abs((steps * incrementKg) - idealDelta)
            } ?: minSteps
        } else {
            // Caso raro de arredondamento onde minSteps > maxSteps mas minStepRatio <= 10%
            1
        }

        val deltaKg = roundToTwoDecimals(chosenSteps * incrementKg)
        val suggestedKg = roundToTwoDecimals(currentLoadKg + deltaKg)
        val pct = ((deltaKg / currentLoadKg) * 100.0).roundToInt()
        val prefix = if (trackingType == ExerciseTrackingType.EXTRA_WEIGHT) "+" else ""

        return ProgressionSuggestion(
            type = ProgressionSuggestionType.INCREASE_LOAD,
            title = "Sugestão: subir para $prefix${displayUnit.formatWithUnit(suggestedKg)}",
            reason = "Todas as séries passaram do topo ($repsMax reps) por 2 treinos seguidos sem dor nem falha. Aumento cauteloso de +${displayUnit.formatWithUnit(deltaKg)} (+$pct%), respeitando o incremento do aparelho.",
            suggestedWeightKg = suggestedKg,
            suggestedReps = repsMin,
        )
    }

    private fun evaluateCalisthenicsReps(
        lastTwo: List<HistoricalSessionInput>,
        repsMin: Int,
        repsMax: Int,
        nextLadderStep: NextLadderStepInfo?,
    ): ProgressionSuggestion {
        val allSets = lastTwo.flatMap { it.sets }

        if (allSets.any { (it.reps ?: 0) < repsMin }) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_BELOW_TARGET,
                title = "Consolidar repetições atuais",
                reason = "Alguma série ficou abaixo da faixa alvo ($repsMin–$repsMax reps) nos últimos 2 treinos. Mantenha este degrau até estabilizar todas as séries.",
            )
        }

        val allExceededTop = allSets.all { (it.reps ?: 0) >= repsMax + 1 }
        if (allExceededTop) {
            if (nextLadderStep != null) {
                return ProgressionSuggestion(
                    type = ProgressionSuggestionType.NEXT_LADDER_STEP,
                    title = "Sugestão: próximo degrau (${nextLadderStep.title})",
                    reason = "Você superou o topo ($repsMax reps) em todas as séries por 2 treinos seguidos sem dor nem falha. Você pode experimentar \"${nextLadderStep.title}\".",
                    nextLadderStep = nextLadderStep,
                )
            }
            val nextTarget = (allSets.minOfOrNull { it.reps ?: repsMax } ?: (repsMax + 1)) + 1
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.INCREASE_REPS,
                title = "Sugestão: buscar $nextTarget repetições",
                reason = "Todas as séries passaram de $repsMax reps por 2 treinos seguidos sem dor nem falha. Tente evoluir para $nextTarget reps mantendo execução limpa.",
                suggestedReps = nextTarget,
            )
        }

        val allHitTop = allSets.all { (it.reps ?: 0) >= repsMax }
        if (allHitTop) {
            val nextTarget = repsMax + 1
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.INCREASE_REPS,
                title = "Sugestão: avançar para $nextTarget reps",
                reason = "Você atingiu o topo da faixa ($repsMax reps) por 2 treinos seguidos sem dor nem falha. Busque 1 a 2 reps extras antes de avançar de degrau.",
                suggestedReps = nextTarget,
            )
        }

        return noSuggestion()
    }

    private fun evaluateCalisthenicsTime(
        lastTwo: List<HistoricalSessionInput>,
        targetDurationSeconds: Int,
        nextLadderStep: NextLadderStepInfo?,
    ): ProgressionSuggestion {
        val allSets = lastTwo.flatMap { it.sets }
        val minAcceptable = max(5, (targetDurationSeconds * 0.85).roundToInt())

        if (allSets.any { (it.durationSeconds ?: 0) < minAcceptable }) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_BELOW_TARGET,
                title = "Consolidar tempo atual",
                reason = "Alguma série ficou abaixo da meta de ${targetDurationSeconds}s nos últimos 2 treinos. Mantenha este degrau até estabilizar a isometria.",
            )
        }

        val extraMargin = max(5, (targetDurationSeconds * 0.10).roundToInt())
        val exceededTop = allSets.all { (it.durationSeconds ?: 0) >= targetDurationSeconds + extraMargin }
        if (exceededTop) {
            if (nextLadderStep != null) {
                return ProgressionSuggestion(
                    type = ProgressionSuggestionType.NEXT_LADDER_STEP,
                    title = "Sugestão: próximo degrau (${nextLadderStep.title})",
                    reason = "Todas as séries superaram ${targetDurationSeconds + extraMargin}s por 2 treinos seguidos sem dor nem falha. Você pode experimentar \"${nextLadderStep.title}\".",
                    nextLadderStep = nextLadderStep,
                )
            }
            val nextSec = (allSets.minOfOrNull { it.durationSeconds ?: targetDurationSeconds } ?: targetDurationSeconds) + 5
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.INCREASE_TIME,
                title = "Sugestão: aumentar para ${nextSec}s",
                reason = "Todas as séries superaram a meta por 2 treinos seguidos sem dor nem falha. Tente segurar ${nextSec}s mantendo postura estável.",
                suggestedDurationSeconds = nextSec,
            )
        }

        val hitTarget = allSets.all { (it.durationSeconds ?: 0) >= targetDurationSeconds }
        if (hitTarget) {
            val nextSec = targetDurationSeconds + extraMargin
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.INCREASE_TIME,
                title = "Sugestão: evoluir para ${nextSec}s",
                reason = "Você completou ${targetDurationSeconds}s em todas as séries por 2 treinos seguidos sem dor nem falha. Aumente um pouco o tempo antes de subir o degrau.",
                suggestedDurationSeconds = nextSec,
            )
        }

        return noSuggestion()
    }

    private fun evaluateAssistedProgression(
        lastTwo: List<HistoricalSessionInput>,
        repsMin: Int,
        repsMax: Int,
        incrementKg: Double,
        nextLadderStep: NextLadderStepInfo?,
        displayUnit: WeightUnit,
    ): ProgressionSuggestion {
        val allSets = lastTwo.flatMap { it.sets }

        if (allSets.any { (it.reps ?: 0) < repsMin }) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.HOLD_BELOW_TARGET,
                title = "Manter assistência atual",
                reason = "Alguma série ficou abaixo da faixa alvo ($repsMin–$repsMax reps). Estabilize todas as séries na faixa antes de reduzir o alívio.",
            )
        }

        val allExceededTop = allSets.all { (it.reps ?: 0) >= repsMax + 1 }
        if (!allExceededTop) {
            return noSuggestion()
        }

        val currentAssistKg = lastTwo.first().sets.mapNotNull { it.assistanceKg }.minOrNull() ?: 0.0
        if (currentAssistKg > 0.0) {
            val nextAssist = roundToTwoDecimals((currentAssistKg - incrementKg).coerceAtLeast(0.0))
            val assistDesc = if (nextAssist <= 0.0) {
                "remover o alívio (0 ${displayUnit.symbol})"
            } else {
                "reduzir alívio para -${displayUnit.formatWithUnit(nextAssist)}"
            }
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.DECREASE_ASSISTANCE,
                title = "Sugestão: $assistDesc",
                reason = "Todas as séries passaram de $repsMax reps por 2 treinos seguidos sem dor nem falha. Reduza ${displayUnit.formatWithUnit(incrementKg)} de assistência e volte para $repsMin–$repsMax reps.",
                suggestedAssistanceKg = nextAssist,
                suggestedReps = repsMin,
            )
        }

        if (nextLadderStep != null) {
            return ProgressionSuggestion(
                type = ProgressionSuggestionType.NEXT_LADDER_STEP,
                title = "Sugestão: próximo degrau (${nextLadderStep.title})",
                reason = "Você superou $repsMax reps sem assistência por 2 treinos seguidos sem dor nem falha. Experimente \"${nextLadderStep.title}\".",
                nextLadderStep = nextLadderStep,
            )
        }

        return ProgressionSuggestion(
            type = ProgressionSuggestionType.INCREASE_REPS,
            title = "Sugestão: buscar ${repsMax + 2} reps",
            reason = "Todas as séries passaram do topo ($repsMax reps) sem assistência por 2 treinos seguidos sem dor nem falha.",
            suggestedReps = repsMax + 2,
        )
    }

    private fun noSuggestion() = ProgressionSuggestion(
        type = ProgressionSuggestionType.NO_SUGGESTION,
        title = "",
        reason = "",
    )

    private fun roundToTwoDecimals(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
