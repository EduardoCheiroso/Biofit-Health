package com.biofit.health.data

import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.WeightUnit
import java.util.Locale
import kotlin.math.abs

enum class BodyMetricCategory(val labelPt: String) {
    COMPOSITION("Composição"),
    CIRCUMFERENCES("Circunferências"),
}

enum class BodyMetricKey(
    val labelPt: String,
    val shortLabelPt: String,
    val category: BodyMetricCategory,
    val isWeightUnit: Boolean = false,
    val defaultUnit: String = "cm",
) {
    WEIGHT("Peso corporal", "Peso", BodyMetricCategory.COMPOSITION, isWeightUnit = true, defaultUnit = "kg"),
    BODY_FAT("Percentual de gordura", "% Gordura", BodyMetricCategory.COMPOSITION, defaultUnit = "%"),
    LEAN_MASS("Massa magra estimada", "Massa magra", BodyMetricCategory.COMPOSITION, isWeightUnit = true, defaultUnit = "kg"),
    NECK("Pescoço", "Pescoço", BodyMetricCategory.CIRCUMFERENCES),
    SHOULDERS("Ombros", "Ombros", BodyMetricCategory.CIRCUMFERENCES),
    CHEST("Peito / Tórax", "Peito", BodyMetricCategory.CIRCUMFERENCES),
    LEFT_ARM("Braço esquerdo", "Braço E", BodyMetricCategory.CIRCUMFERENCES),
    RIGHT_ARM("Braço direito", "Braço D", BodyMetricCategory.CIRCUMFERENCES),
    LEFT_FOREARM("Antebraço esquerdo", "Antebraço E", BodyMetricCategory.CIRCUMFERENCES),
    RIGHT_FOREARM("Antebraço direito", "Antebraço D", BodyMetricCategory.CIRCUMFERENCES),
    WAIST("Cintura", "Cintura", BodyMetricCategory.CIRCUMFERENCES),
    ABDOMEN("Abdômen", "Abdômen", BodyMetricCategory.CIRCUMFERENCES),
    HIPS("Quadril", "Quadril", BodyMetricCategory.CIRCUMFERENCES),
    LEFT_THIGH("Coxa esquerda", "Coxa E", BodyMetricCategory.CIRCUMFERENCES),
    RIGHT_THIGH("Coxa direita", "Coxa D", BodyMetricCategory.CIRCUMFERENCES),
    LEFT_CALF("Panturrilha esquerda", "Panturrilha E", BodyMetricCategory.CIRCUMFERENCES),
    RIGHT_CALF("Panturrilha direita", "Panturrilha D", BodyMetricCategory.CIRCUMFERENCES);

    fun extractRawValue(entry: BodyMeasurementEntity): Double? = when (this) {
        WEIGHT -> entry.weightKg
        BODY_FAT -> entry.bodyFatPercent
        LEAN_MASS -> entry.leanMassKg ?: run {
            val w = entry.weightKg
            val bf = entry.bodyFatPercent
            if (w != null && bf != null && bf in 1.0..75.0) {
                w * (1.0 - bf / 100.0)
            } else {
                null
            }
        }
        NECK -> entry.neckCm
        SHOULDERS -> entry.shouldersCm
        CHEST -> entry.chestCm
        LEFT_ARM -> entry.leftArmCm
        RIGHT_ARM -> entry.rightArmCm
        LEFT_FOREARM -> entry.leftForearmCm
        RIGHT_FOREARM -> entry.rightForearmCm
        WAIST -> entry.waistCm
        ABDOMEN -> entry.abdomenCm
        HIPS -> entry.hipsCm
        LEFT_THIGH -> entry.leftThighCm
        RIGHT_THIGH -> entry.rightThighCm
        LEFT_CALF -> entry.leftCalfCm
        RIGHT_CALF -> entry.rightCalfCm
    }

    fun displayUnit(weightUnit: WeightUnit): String =
        if (isWeightUnit) weightUnit.symbol else defaultUnit

    fun toDisplayValue(rawValue: Double, weightUnit: WeightUnit): Double =
        if (isWeightUnit) weightUnit.fromKg(rawValue) else rawValue

    fun fromDisplayValue(displayValue: Double, weightUnit: WeightUnit): Double =
        if (isWeightUnit) weightUnit.toKg(displayValue) else displayValue
}

data class MeasurementPoint(
    val entryId: Long,
    val dateIso: String,
    val recordedAt: Long,
    val value: Double,
)

data class MetricEvolutionSummary(
    val title: String,
    val unitLabel: String,
    val points: List<MeasurementPoint>,
    val latestValue: Double?,
    val latestDateIso: String?,
    val deltaFromPrevious: Double?,
    val deltaFromFirst: Double?,
)

enum class AsymmetrySide(val labelPt: String) {
    SYMMETRIC("Simétrico"),
    LEFT("Esquerdo maior"),
    RIGHT("Direito maior"),
}

data class BilateralAsymmetry(
    val bodyPartLabel: String,
    val dateIso: String,
    val leftCm: Double,
    val rightCm: Double,
    val diffCm: Double,
    val diffPercent: Double,
    val largerSide: AsymmetrySide,
    val isNotable: Boolean,
)

object BodyMeasurementCalculator {

    /**
     * Calcula a evolução cronológica e variações (vs. anterior e vs. primeira medida)
     * para qualquer métrica padrão do app.
     */
    fun calculateBuiltInMetric(
        entries: List<BodyMeasurementEntity>,
        metric: BodyMetricKey,
        weightUnit: WeightUnit = WeightUnit.KG,
    ): MetricEvolutionSummary {
        val points = entries
            .sortedWith(compareBy<BodyMeasurementEntity> { it.dateIso }.thenBy { it.recordedAt }.thenBy { it.id })
            .mapNotNull { entry ->
                val raw = metric.extractRawValue(entry) ?: return@mapNotNull null
                MeasurementPoint(
                    entryId = entry.id,
                    dateIso = entry.dateIso,
                    recordedAt = entry.recordedAt,
                    value = metric.toDisplayValue(raw, weightUnit),
                )
            }
        return buildSummary(
            title = metric.labelPt,
            unitLabel = metric.displayUnit(weightUnit),
            points = points,
        )
    }

    /**
     * Calcula a evolução cronológica e variações para uma métrica personalizada.
     */
    fun calculateCustomMetric(
        metric: CustomBodyMetricEntity,
        values: List<CustomBodyMetricValueEntity>,
    ): MetricEvolutionSummary {
        val points = values
            .filter { it.metricId == metric.id }
            .sortedWith(compareBy<CustomBodyMetricValueEntity> { it.dateIso }.thenBy { it.recordedAt }.thenBy { it.id })
            .map { v ->
                MeasurementPoint(
                    entryId = v.id,
                    dateIso = v.dateIso,
                    recordedAt = v.recordedAt,
                    value = v.value,
                )
            }
        return buildSummary(
            title = metric.name,
            unitLabel = metric.unit,
            points = points,
        )
    }

    private fun buildSummary(
        title: String,
        unitLabel: String,
        points: List<MeasurementPoint>,
    ): MetricEvolutionSummary {
        if (points.isEmpty()) {
            return MetricEvolutionSummary(
                title = title,
                unitLabel = unitLabel,
                points = emptyList(),
                latestValue = null,
                latestDateIso = null,
                deltaFromPrevious = null,
                deltaFromFirst = null,
            )
        }
        val latest = points.last()
        val previous = if (points.size >= 2) points[points.lastIndex - 1] else null
        val first = if (points.size >= 2) points.first() else null
        return MetricEvolutionSummary(
            title = title,
            unitLabel = unitLabel,
            points = points,
            latestValue = latest.value,
            latestDateIso = latest.dateIso,
            deltaFromPrevious = previous?.let { latest.value - it.value },
            deltaFromFirst = first?.let { latest.value - it.value },
        )
    }

    /**
     * Identifica assimetrias esquerda vs. direita (Braço, Antebraço, Coxa e Panturrilha)
     * usando o registro mais recente em que ambos os lados foram preenchidos.
     * Destaca visualmente diferenças relevantes (>= 1,5 cm ou >= 5%) para acompanhamento
     * de Educação Física / Fisioterapia.
     */
    fun calculateBilateralAsymmetries(
        entries: List<BodyMeasurementEntity>,
    ): List<BilateralAsymmetry> {
        val newestFirst = entries.sortedWith(
            compareByDescending<BodyMeasurementEntity> { it.dateIso }
                .thenByDescending { it.recordedAt }
                .thenByDescending { it.id }
        )

        val pairs = listOf(
            Triple("Braço", { e: BodyMeasurementEntity -> e.leftArmCm }, { e: BodyMeasurementEntity -> e.rightArmCm }),
            Triple("Antebraço", { e: BodyMeasurementEntity -> e.leftForearmCm }, { e: BodyMeasurementEntity -> e.rightForearmCm }),
            Triple("Coxa", { e: BodyMeasurementEntity -> e.leftThighCm }, { e: BodyMeasurementEntity -> e.rightThighCm }),
            Triple("Panturrilha", { e: BodyMeasurementEntity -> e.leftCalfCm }, { e: BodyMeasurementEntity -> e.rightCalfCm }),
        )

        return pairs.mapNotNull { (label, leftFn, rightFn) ->
            val entry = newestFirst.firstOrNull { leftFn(it) != null && rightFn(it) != null }
                ?: return@mapNotNull null
            val left = leftFn(entry)!!
            val right = rightFn(entry)!!
            val diff = abs(left - right)
            val maxSide = maxOf(left, right)
            val pct = if (maxSide > 0.0) (diff / maxSide) * 100.0 else 0.0
            val side = when {
                diff < 0.05 -> AsymmetrySide.SYMMETRIC
                left > right -> AsymmetrySide.LEFT
                else -> AsymmetrySide.RIGHT
            }
            val notable = diff >= 1.5 || pct >= 5.0
            BilateralAsymmetry(
                bodyPartLabel = label,
                dateIso = entry.dateIso,
                leftCm = left,
                rightCm = right,
                diffCm = diff,
                diffPercent = pct,
                largerSide = side,
                isNotable = notable,
            )
        }
    }

    fun formatValue(value: Double, unit: String): String {
        val formatted = if (abs(value - value.toInt()) < 0.05) {
            String.format(Locale("pt", "BR"), "%.0f", value)
        } else {
            String.format(Locale("pt", "BR"), "%.1f", value)
        }
        return if (unit.isBlank()) formatted else "$formatted $unit"
    }

    fun formatDelta(delta: Double, unit: String): String {
        if (abs(delta) < 0.05) return "0 $unit".trim()
        val sign = if (delta > 0) "+" else "-"
        return "$sign${formatValue(abs(delta), unit)}"
    }
}
