package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.SwimStrokeStyle
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class RunPaceBarStatus(val labelPt: String) {
    FASTER_THAN_TARGET("Mais rápido"),
    ON_TARGET("No alvo"),
    SLOWER_THAN_TARGET("Mais lento"),
    NO_TARGET("Sem alvo"),
}

data class RunIntervalBarPoint(
    val label: String,
    val lapIndex: Int,
    val repetitionIndex: Int,
    val durationSeconds: Int,
    val distanceMeters: Double,
    val paceSecondsPerKm: Int,
    val targetPaceSecondsPerKm: Int?,
    val deltaToTargetSeconds: Int?,
    val status: RunPaceBarStatus,
)

data class RunSplitRow(
    val lapIndex: Int,
    val phaseType: IntervalPhaseType,
    val repetitionIndex: Int,
    val repetitionTotal: Int,
    val durationSeconds: Int,
    val distanceMeters: Double,
    val paceSecondsPerKm: Int?,
    val targetPaceSecondsPerKm: Int?,
    val deltaToTargetSeconds: Int?,
    val status: RunPaceBarStatus,
    val notes: String,
)

data class RunIntervalChartSummary(
    val bars: List<RunIntervalBarPoint>,
    val allSplits: List<RunSplitRow>,
    val targetPaceSecondsPerKm: Int?,
    val avgPaceSecondsPerKm: Int?,
    val bestPaceSecondsPerKm: Int?,
    val worstPaceSecondsPerKm: Int?,
    val negativeSplitDeltaSeconds: Int?,
    val paceSpreadSeconds: Int?,
) {
    val hasChartData: Boolean get() = bars.isNotEmpty()
}

enum class SwimPaceTrend(val labelPt: String) {
    IMPROVING("Ritmo evoluindo"),
    STABLE("Ritmo consistente"),
    DECLINING("Queda de ritmo"),
    INSUFFICIENT_DATA("Poucos tiros"),
}

data class SwimPacePoint(
    val label: String,
    val sessionTimestamp: Long,
    val lapIndex: Int,
    val paceSecondsPer100m: Int,
    val distanceMeters: Double,
    val durationSeconds: Int,
    val swolfScore: Int?,
    val strokeStyle: SwimStrokeStyle?,
    val deltaFromPreviousSeconds: Int?,
)

data class SwimPaceEvolutionSummary(
    val points: List<SwimPacePoint>,
    val bestPaceSecondsPer100m: Int?,
    val worstPaceSecondsPer100m: Int?,
    val avgPaceSecondsPer100m: Int?,
    val avgSwolf: Int?,
    val trendDeltaSeconds: Int?,
    val trend: SwimPaceTrend,
) {
    val hasChartData: Boolean get() = points.isNotEmpty()
}

data class SwimWeeklyBar(
    val weekStart: LocalDate,
    val weekLabel: String,
    val totalMeters: Int,
    val metersByStyle: Map<SwimStrokeStyle, Int>,
    val sharesByStyle: Map<SwimStrokeStyle, Float>,
)

data class SwimWeeklyVolumeSummary(
    val weeks: List<SwimWeeklyBar>,
    val currentWeekMeters: Int,
    val totalWindowMeters: Int,
    val maxWeekMeters: Int,
    val currentWeekMetersByStyle: Map<SwimStrokeStyle, Int>,
    val currentWeekSharesByStyle: Map<SwimStrokeStyle, Float>,
    val totalWindowMetersByStyle: Map<SwimStrokeStyle, Int>,
    val totalWindowSharesByStyle: Map<SwimStrokeStyle, Float>,
) {
    val hasData: Boolean get() = totalWindowMeters > 0
}

/**
 * Agregador puro (Kotlin sem dependência de Android) para os gráficos comparativos da Etapa R4:
 * - Corrida: pace por tiro (com comparação de pace alvo e negative split) e parciais (splits).
 * - Natação: evolução do pace/100m por tiro e volume semanal empilhado por estilo.
 *
 * Referência arquitetural de parciais por volta: RunnerUp (GPL-3.0).
 */
object IntervalChartsAnalytics {

    private val weekLabelFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM", Locale("pt", "BR"))

    /**
     * Agrega os parciais de uma sessão de corrida para o gráfico de pace por tiro e lista de splits.
     */
    fun buildRunIntervalChartSummary(
        laps: List<StructuredWorkoutLapEntity>,
        paceToleranceSeconds: Int = 5,
    ): RunIntervalChartSummary {
        if (laps.isEmpty()) {
            return RunIntervalChartSummary(
                bars = emptyList(),
                allSplits = emptyList(),
                targetPaceSecondsPerKm = null,
                avgPaceSecondsPerKm = null,
                bestPaceSecondsPerKm = null,
                worstPaceSecondsPerKm = null,
                negativeSplitDeltaSeconds = null,
                paceSpreadSeconds = null,
            )
        }

        val ordered = laps.sortedWith(compareBy<StructuredWorkoutLapEntity> { it.lapIndex }.thenBy { it.id })
        val safeTolerance = paceToleranceSeconds.coerceAtLeast(0)

        val allSplits = ordered.map { lap ->
            val phase = IntervalPhaseType.fromName(lap.phaseType)
            val resolvedPace = resolveRunPaceSecondsPerKm(lap)
            val targetPace = lap.targetPaceSecondsPerUnit?.takeIf { it > 0 }
            val delta = if (resolvedPace != null && targetPace != null) resolvedPace - targetPace else null
            val status = classifyRunPaceStatus(resolvedPace, targetPace, safeTolerance)
            RunSplitRow(
                lapIndex = lap.lapIndex,
                phaseType = phase,
                repetitionIndex = lap.repetitionIndex,
                repetitionTotal = lap.repetitionTotal,
                durationSeconds = lap.durationSeconds.coerceAtLeast(0),
                distanceMeters = lap.distanceMeters.coerceAtLeast(0.0),
                paceSecondsPerKm = resolvedPace,
                targetPaceSecondsPerKm = targetPace,
                deltaToTargetSeconds = delta,
                status = status,
                notes = lap.notes,
            )
        }

        val workSplits = allSplits.filter { it.phaseType == IntervalPhaseType.TIRO && it.paceSecondsPerKm != null }
        val chartSource = if (workSplits.isNotEmpty()) {
            workSplits
        } else {
            allSplits.filter { it.paceSecondsPerKm != null }
        }

        val bars = chartSource.mapIndexed { idx, split ->
            val pace = split.paceSecondsPerKm!!
            val label = if (split.phaseType == IntervalPhaseType.TIRO) {
                "T${idx + 1}"
            } else {
                "V${split.lapIndex}"
            }
            RunIntervalBarPoint(
                label = label,
                lapIndex = split.lapIndex,
                repetitionIndex = split.repetitionIndex,
                durationSeconds = split.durationSeconds,
                distanceMeters = split.distanceMeters,
                paceSecondsPerKm = pace,
                targetPaceSecondsPerKm = split.targetPaceSecondsPerKm,
                deltaToTargetSeconds = split.deltaToTargetSeconds,
                status = split.status,
            )
        }

        val paces = bars.map { it.paceSecondsPerKm }
        val avgPace = paces.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val bestPace = paces.minOrNull()
        val worstPace = paces.maxOrNull()
        val spread = if (bestPace != null && worstPace != null) worstPace - bestPace else null

        val commonTarget = bars.mapNotNull { it.targetPaceSecondsPerKm }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        val negativeSplitDelta = computeSplitHalfDelta(paces)

        return RunIntervalChartSummary(
            bars = bars,
            allSplits = allSplits,
            targetPaceSecondsPerKm = commonTarget,
            avgPaceSecondsPerKm = avgPace,
            bestPaceSecondsPerKm = bestPace,
            worstPaceSecondsPerKm = worstPace,
            negativeSplitDeltaSeconds = negativeSplitDelta,
            paceSpreadSeconds = spread,
        )
    }

    /**
     * Agrega a evolução do pace/100m por tiro na natação em ordem cronológica.
     */
    fun buildSwimPaceEvolution(
        laps: List<StructuredWorkoutLapEntity>,
        maxPoints: Int = 16,
    ): SwimPaceEvolutionSummary {
        val swimLaps = laps.filter {
            StructuredModality.fromName(it.modality) == StructuredModality.NATACAO
        }
        if (swimLaps.isEmpty()) {
            return SwimPaceEvolutionSummary(
                points = emptyList(),
                bestPaceSecondsPer100m = null,
                worstPaceSecondsPer100m = null,
                avgPaceSecondsPer100m = null,
                avgSwolf = null,
                trendDeltaSeconds = null,
                trend = SwimPaceTrend.INSUFFICIENT_DATA,
            )
        }

        val ordered = swimLaps.sortedWith(
            compareBy<StructuredWorkoutLapEntity> { it.sessionTimestamp }
                .thenBy { it.lapIndex }
                .thenBy { it.id },
        )

        val workLaps = ordered.filter {
            IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.TIRO &&
                resolveSwimPaceSecondsPer100m(it) != null
        }
        val source = if (workLaps.isNotEmpty()) {
            workLaps
        } else {
            ordered.filter { resolveSwimPaceSecondsPer100m(it) != null }
        }

        val limited = source.takeLast(maxPoints.coerceAtLeast(1))
        var previousPace: Int? = null
        val points = limited.mapIndexed { idx, lap ->
            val pace = resolveSwimPaceSecondsPer100m(lap)!!
            val delta = previousPace?.let { prev -> pace - prev }
            previousPace = pace
            SwimPacePoint(
                label = "T${idx + 1}",
                sessionTimestamp = lap.sessionTimestamp,
                lapIndex = lap.lapIndex,
                paceSecondsPer100m = pace,
                distanceMeters = lap.distanceMeters.coerceAtLeast(0.0),
                durationSeconds = lap.durationSeconds.coerceAtLeast(0),
                swolfScore = lap.swolfScore?.takeIf { it > 0 },
                strokeStyle = SwimStrokeStyle.fromName(lap.swimStrokeStyle),
                deltaFromPreviousSeconds = delta,
            )
        }

        val paces = points.map { it.paceSecondsPer100m }
        val avgPace = paces.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val bestPace = paces.minOrNull()
        val worstPace = paces.maxOrNull()
        val avgSwolf = points.mapNotNull { it.swolfScore }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

        val trendDelta = computeSplitHalfDelta(paces)
        val trend = when {
            paces.size < 2 || trendDelta == null -> SwimPaceTrend.INSUFFICIENT_DATA
            trendDelta <= -2 -> SwimPaceTrend.IMPROVING
            trendDelta >= 2 -> SwimPaceTrend.DECLINING
            else -> SwimPaceTrend.STABLE
        }

        return SwimPaceEvolutionSummary(
            points = points,
            bestPaceSecondsPer100m = bestPace,
            worstPaceSecondsPer100m = worstPace,
            avgPaceSecondsPer100m = avgPace,
            avgSwolf = avgSwolf,
            trendDeltaSeconds = trendDelta,
            trend = trend,
        )
    }

    /**
     * Calcula o volume semanal empilhado por estilo (Crawl, Costas, Peito, Borboleta, Medley)
     * nas últimas [weeksCount] semanas ISO (segunda a domingo).
     */
    fun buildSwimWeeklyVolume(
        laps: List<StructuredWorkoutLapEntity>,
        weeksCount: Int = 6,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SwimWeeklyVolumeSummary {
        val safeWeeksCount = weeksCount.coerceIn(1, 16)
        val currentWeekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekStarts = (safeWeeksCount - 1 downTo 0).map { offset ->
            currentWeekStart.minusWeeks(offset.toLong())
        }
        val firstWeekStart = weekStarts.first()
        val lastWeekEndExclusive = currentWeekStart.plusWeeks(1)

        val buckets: MutableMap<LocalDate, MutableMap<SwimStrokeStyle, Int>> = weekStarts.associateWith {
            SwimStrokeStyle.entries.associateWith { 0 }.toMutableMap()
        }.toMutableMap()

        laps.forEach { lap ->
            if (StructuredModality.fromName(lap.modality) != StructuredModality.NATACAO) return@forEach
            val meters = lap.distanceMeters.roundToInt()
            if (meters <= 0) return@forEach
            val lapDate = Instant.ofEpochMilli(lap.sessionTimestamp).atZone(zoneId).toLocalDate()
            val weekStart = lapDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            if (weekStart.isBefore(firstWeekStart) || !weekStart.isBefore(lastWeekEndExclusive)) return@forEach

            val style = SwimStrokeStyle.fromName(lap.swimStrokeStyle) ?: SwimStrokeStyle.CRAWL
            val weekBucket = buckets[weekStart] ?: return@forEach
            weekBucket[style] = (weekBucket[style] ?: 0) + meters
        }

        val weeks = weekStarts.map { start ->
            val styleMap = buckets[start].orEmpty()
            val orderedStyleMap = SwimStrokeStyle.entries.associateWith { style -> styleMap[style] ?: 0 }
            val total = orderedStyleMap.values.sum()
            val shares = SwimStrokeStyle.entries.associateWith { style ->
                if (total > 0) (orderedStyleMap[style] ?: 0).toFloat() / total.toFloat() else 0f
            }
            SwimWeeklyBar(
                weekStart = start,
                weekLabel = start.format(weekLabelFormatter),
                totalMeters = total,
                metersByStyle = orderedStyleMap,
                sharesByStyle = shares,
            )
        }

        val currentWeek = weeks.last()
        val totalWindowMeters = weeks.sumOf { it.totalMeters }
        val maxWeekMeters = weeks.maxOfOrNull { it.totalMeters } ?: 0

        val totalWindowByStyle = SwimStrokeStyle.entries.associateWith { style ->
            weeks.sumOf { it.metersByStyle[style] ?: 0 }
        }
        val totalWindowShares = SwimStrokeStyle.entries.associateWith { style ->
            if (totalWindowMeters > 0) {
                (totalWindowByStyle[style] ?: 0).toFloat() / totalWindowMeters.toFloat()
            } else {
                0f
            }
        }

        return SwimWeeklyVolumeSummary(
            weeks = weeks,
            currentWeekMeters = currentWeek.totalMeters,
            totalWindowMeters = totalWindowMeters,
            maxWeekMeters = maxWeekMeters,
            currentWeekMetersByStyle = currentWeek.metersByStyle,
            currentWeekSharesByStyle = currentWeek.sharesByStyle,
            totalWindowMetersByStyle = totalWindowByStyle,
            totalWindowSharesByStyle = totalWindowShares,
        )
    }

    internal fun resolveRunPaceSecondsPerKm(lap: StructuredWorkoutLapEntity): Int? {
        lap.paceSecondsPerUnit?.takeIf { it > 0 }?.let { return it }
        if (lap.durationSeconds <= 0 || lap.distanceMeters < 20.0) return null
        val pace = (lap.durationSeconds.toDouble() / (lap.distanceMeters / 1000.0)).roundToInt()
        return pace.takeIf { it in 90..1800 }
    }

    internal fun resolveSwimPaceSecondsPer100m(lap: StructuredWorkoutLapEntity): Int? {
        lap.paceSecondsPerUnit?.takeIf { it > 0 }?.let { return it }
        if (lap.durationSeconds <= 0 || lap.distanceMeters < 15.0) return null
        val pace = ((lap.durationSeconds.toDouble() / lap.distanceMeters) * 100.0).roundToInt()
        return pace.takeIf { it in 30..600 }
    }

    internal fun classifyRunPaceStatus(
        actualPaceSeconds: Int?,
        targetPaceSeconds: Int?,
        toleranceSeconds: Int,
    ): RunPaceBarStatus {
        if (actualPaceSeconds == null || targetPaceSeconds == null || targetPaceSeconds <= 0) {
            return RunPaceBarStatus.NO_TARGET
        }
        val delta = actualPaceSeconds - targetPaceSeconds
        return when {
            delta < -toleranceSeconds -> RunPaceBarStatus.FASTER_THAN_TARGET
            delta > toleranceSeconds -> RunPaceBarStatus.SLOWER_THAN_TARGET
            else -> RunPaceBarStatus.ON_TARGET
        }
    }

    /**
     * Compara a média da segunda metade com a primeira metade dos paces.
     * Valor negativo = segunda metade mais rápida (melhoria / negative split).
     * Valor positivo = segunda metade mais lenta (queda de ritmo / positive split).
     */
    internal fun computeSplitHalfDelta(paces: List<Int>): Int? {
        if (paces.size < 2) return null
        val half = paces.size / 2
        val firstAvg = paces.take(half).average()
        val secondAvg = paces.drop(paces.size - half).average()
        return (secondAvg - firstAvg).roundToInt()
    }

    fun formatSignedDeltaSeconds(deltaSeconds: Int?): String {
        if (deltaSeconds == null) return "—"
        return when {
            deltaSeconds == 0 -> "0s"
            deltaSeconds < 0 -> "${deltaSeconds}s"
            else -> "+${deltaSeconds}s"
        }
    }
}
