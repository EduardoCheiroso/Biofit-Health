package com.biofit.health.data

import kotlin.math.max
import kotlin.math.round

enum class WarmupPreset(
    val labelPt: String,
    val descriptionPt: String,
    val steps: List<WarmupStepSpec>,
) {
    STANDARD_HEVY(
        labelPt = "Padrão Hevy",
        descriptionPt = "40% × 10 • 60% × 6 • 80% × 3",
        steps = listOf(
            WarmupStepSpec(ratio = 0.40, reps = 10),
            WarmupStepSpec(ratio = 0.60, reps = 6),
            WarmupStepSpec(ratio = 0.80, reps = 3),
        ),
    ),
    LIGHT(
        labelPt = "Leve",
        descriptionPt = "50% × 8 • 75% × 4",
        steps = listOf(
            WarmupStepSpec(ratio = 0.50, reps = 8),
            WarmupStepSpec(ratio = 0.75, reps = 4),
        ),
    ),
    HEAVY(
        labelPt = "Pesado",
        descriptionPt = "40% × 8 • 60% × 5 • 75% × 3 • 88% × 1",
        steps = listOf(
            WarmupStepSpec(ratio = 0.40, reps = 8),
            WarmupStepSpec(ratio = 0.60, reps = 5),
            WarmupStepSpec(ratio = 0.75, reps = 3),
            WarmupStepSpec(ratio = 0.88, reps = 1),
        ),
    ),
}

data class WarmupStepSpec(
    val ratio: Double,
    val reps: Int,
)

data class CalculatedWarmupSet(
    val stepIndex: Int,
    val percentage: Int,
    val weightKg: Double,
    val reps: Int,
)

/**
 * Calculadora de séries de aquecimento estilo Hevy (Educação Física / Fisioterapia).
 * Arredonda cada série pelo menor incremento do aparelho (padrão 2 kg), mantendo
 * todas as cargas em kg internamente e evitando cargas iguais ou acima da série de trabalho.
 */
object WarmupCalculator {
    const val DEFAULT_INCREMENT_KG = 2.0

    fun calculateWarmupSets(
        workingWeightKg: Double,
        preset: WarmupPreset = WarmupPreset.STANDARD_HEVY,
        minIncrementKg: Double? = null,
    ): List<CalculatedWarmupSet> {
        if (!workingWeightKg.isFinite() || workingWeightKg <= 0.0) return emptyList()

        val increment = (minIncrementKg ?: DEFAULT_INCREMENT_KG).takeIf { it.isFinite() && it > 0.0 }
            ?: DEFAULT_INCREMENT_KG

        return preset.steps.mapIndexed { idx, step ->
            val rawKg = workingWeightKg * step.ratio
            val roundedKg = roundToIncrement(rawKg, increment)
                .coerceAtLeast(minOf(increment, workingWeightKg))
                .coerceAtMost(max(workingWeightKg - increment, workingWeightKg * 0.90).coerceAtLeast(0.5))
            val finalKg = round(roundedKg * 10.0) / 10.0
            CalculatedWarmupSet(
                stepIndex = idx + 1,
                percentage = (step.ratio * 100.0).toInt(),
                weightKg = finalKg,
                reps = step.reps,
            )
        }
    }

    fun roundToIncrement(valueKg: Double, incrementKg: Double): Double {
        if (incrementKg <= 0.0) return round(valueKg * 10.0) / 10.0
        val steps = round(valueKg / incrementKg)
        return round(steps * incrementKg * 10.0) / 10.0
    }
}
