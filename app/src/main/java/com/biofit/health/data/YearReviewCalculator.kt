package com.biofit.health.data

import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.ProgressionStepEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.WeightUnit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class TopExerciseRank(
    val exerciseName: String,
    val setsCount: Int,
    val sessionsCount: Int,
)

data class ExerciseProgressHighlight(
    val exerciseName: String,
    val trackingType: ExerciseTrackingType,
    val startMetricFormatted: String,
    val bestMetricFormatted: String,
    val improvementLabel: String,
)

data class BestStepDay(
    val dateIso: String,
    val steps: Int,
)

data class CalisthenicsMarkHighlight(
    val exerciseName: String,
    val formattedMark: String,
)

enum class YearReviewMode {
    SO_FAR,
    OFFICIAL_RETROSPECTIVE,
}

data class YearReviewPresentation(
    val mode: YearReviewMode,
    val selectedYear: Int,
    val title: String,
    val subtitle: String?,
    val kickerPrefix: String,
    val entryCardLabel: String,
    val entryCardSubtitle: String,
)

/**
 * Consolidação positiva da Retrospectiva do Ano (Year in Review).
 * Regra de tom: exibe apenas conquistas, constância e marcos positivos.
 * Nunca exibe dias perdidos, metas não cumpridas, quedas de desempenho ou dor/lesão.
 */
data class YearReviewSummary(
    val year: Int,
    val availableYears: List<Int>,
    // Constância
    val totalWorkouts: Int,
    val totalMinutesTrained: Long,
    val mostActiveMonthName: String?,
    val mostActiveMonthWorkouts: Int,
    val favoriteWeekdayName: String?,
    val favoriteWeekdayWorkouts: Int,
    val longestWeeklyStreakInYear: Int,
    // Força e Volume
    val totalVolumeKg: Double,
    val funVolumeComparison: String?,
    val totalWorkingSets: Int,
    val totalReps: Int,
    // Destaques e Recordes
    val topExercises: List<TopExerciseRank>,
    val topMuscleGroupName: String?,
    val topMuscleGroupSets: Int,
    val personalRecordsBrokenInYear: Int,
    val biggestProgressHighlight: ExerciseProgressHighlight?,
    // Passos e Corrida
    val totalStepsInYear: Long,
    val bestStepDay: BestStepDay?,
    val totalRunsCount: Int,
    val totalRunDistanceKm: Double,
    val longestRunKm: Double,
    // Calistenia e Treino Inteligente
    val completedCalisthenicsStepsCount: Int,
    val bestCalisthenicsMarks: List<CalisthenicsMarkHighlight>,
    val deloadWeeksCount: Int,
) {
    val hasAnyData: Boolean
        get() = totalWorkouts > 0 ||
            totalStepsInYear > 0L ||
            totalRunsCount > 0 ||
            completedCalisthenicsStepsCount > 0 ||
            deloadWeeksCount > 0

    val hasWorkoutData: Boolean
        get() = totalWorkouts > 0

    val hasVolumeData: Boolean
        get() = totalVolumeKg > 0.0 || totalWorkingSets > 0

    val hasHighlightsData: Boolean
        get() = topExercises.isNotEmpty() || personalRecordsBrokenInYear > 0 || biggestProgressHighlight != null

    val hasStepsOrRunData: Boolean
        get() = totalStepsInYear > 0L || totalRunsCount > 0

    val hasCalisthenicsOrDeloadData: Boolean
        get() = completedCalisthenicsStepsCount > 0 || bestCalisthenicsMarks.isNotEmpty() || deloadWeeksCount > 0
}

object YearReviewCalculator {

    private val ptBr = Locale("pt", "BR")

    fun resolvePresentation(
        selectedYear: Int,
        today: LocalDate = LocalDate.now(),
    ): YearReviewPresentation {
        val isCurrentYearBeforeDecember =
            selectedYear == today.year && today.month != Month.DECEMBER
        return if (isCurrentYearBeforeDecember) {
            YearReviewPresentation(
                mode = YearReviewMode.SO_FAR,
                selectedYear = selectedYear,
                title = "O que foi feito até agora?",
                subtitle = "A Retrospectiva oficial de $selectedYear chega em dezembro.",
                kickerPrefix = "Até agora em $selectedYear",
                entryCardLabel = "Resumo $selectedYear",
                entryCardSubtitle = "Retrospectiva oficial chega em dezembro",
            )
        } else {
            YearReviewPresentation(
                mode = YearReviewMode.OFFICIAL_RETROSPECTIVE,
                selectedYear = selectedYear,
                title = "Retrospectiva de $selectedYear",
                subtitle = null,
                kickerPrefix = "Retrospectiva de $selectedYear",
                entryCardLabel = "Retrospectiva",
                entryCardSubtitle = "Conquistas e resumo PNG",
            )
        }
    }

    private fun exerciseKey(entry: RecordedSetEntry): String {
        return entry.exerciseId?.let { "id:$it" } ?: "name:${entry.exerciseNameSnapshot.lowercase()}"
    }

    private fun toLocalDate(epochMillis: Long, zone: ZoneId): LocalDate {
        return Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    }

    fun discoverAvailableYears(
        completedSessions: List<CompletedSessionSummary>,
        dailySteps: List<DailyStepEntity>,
        runSessions: List<RunSessionEntity>,
        deloadWeeks: List<DeloadWeekEntity>,
        currentYear: Int = LocalDate.now().year,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Int> {
        val years = mutableSetOf(currentYear)
        completedSessions.forEach { years.add(toLocalDate(it.startedAt, zone).year) }
        dailySteps.filter { it.steps > 0 }.forEach {
            it.dateIso.take(4).toIntOrNull()?.let { y -> years.add(y) }
        }
        runSessions.forEach { years.add(toLocalDate(it.startedAt, zone).year) }
        deloadWeeks.forEach {
            it.weekStartIso.take(4).toIntOrNull()?.let { y -> years.add(y) }
        }
        return years.sortedDescending()
    }

    fun calculate(
        targetYear: Int,
        completedSessions: List<CompletedSessionSummary>,
        finishedWorkingSets: List<RecordedSetEntry>,
        dailySteps: List<DailyStepEntity>,
        runSessions: List<RunSessionEntity>,
        progressionSteps: List<ProgressionStepEntity>,
        deloadWeeks: List<DeloadWeekEntity>,
        weightUnit: WeightUnit = WeightUnit.KG,
        currentYear: Int = LocalDate.now().year,
        zone: ZoneId = ZoneId.systemDefault(),
    ): YearReviewSummary {
        val availableYears = discoverAvailableYears(
            completedSessions = completedSessions,
            dailySteps = dailySteps,
            runSessions = runSessions,
            deloadWeeks = deloadWeeks,
            currentYear = currentYear,
            zone = zone,
        )

        // 1. Sessões no ano
        val sessionsInYear = completedSessions.filter { toLocalDate(it.startedAt, zone).year == targetYear }
        val totalWorkouts = sessionsInYear.size
        val totalMinutesTrained = sessionsInYear.sumOf { s ->
            ((s.finishedAt - s.startedAt).coerceAtLeast(0L) / 60_000L)
        }

        val monthCounts = sessionsInYear
            .groupingBy { toLocalDate(it.startedAt, zone).month }
            .eachCount()
        val mostActiveMonthEntry = monthCounts.maxWithOrNull(
            compareBy<Map.Entry<Month, Int>> { it.value }.thenByDescending { it.key.value }
        )
        val mostActiveMonthName = mostActiveMonthEntry?.key
            ?.getDisplayName(TextStyle.FULL, ptBr)
            ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(ptBr) else it.toString() }
        val mostActiveMonthWorkouts = mostActiveMonthEntry?.value ?: 0

        val weekdayCounts = sessionsInYear
            .groupingBy { toLocalDate(it.startedAt, zone).dayOfWeek }
            .eachCount()
        val favoriteWeekdayEntry = weekdayCounts.maxWithOrNull(
            compareBy<Map.Entry<DayOfWeek, Int>> { it.value }.thenByDescending { it.key.value }
        )
        val favoriteWeekdayName = favoriteWeekdayEntry?.key
            ?.getDisplayName(TextStyle.FULL, ptBr)
            ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(ptBr) else it.toString() }
        val favoriteWeekdayWorkouts = favoriteWeekdayEntry?.value ?: 0

        // Maior streak semanal dentro do ano
        val trainedMondaysInYear = sessionsInYear
            .map { toLocalDate(it.startedAt, zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSet()
            .sorted()
        var longestStreak = 0
        var runningStreak = 0
        var prevMonday: LocalDate? = null
        for (monday in trainedMondaysInYear) {
            runningStreak = if (prevMonday != null && monday == prevMonday.plusWeeks(1)) {
                runningStreak + 1
            } else {
                1
            }
            if (runningStreak > longestStreak) longestStreak = runningStreak
            prevMonday = monday
        }

        // 2. Séries válidas no ano
        val allValidWorkingSets = finishedWorkingSets.filter {
            !it.isWarmup && PersonalRecordEvaluator.isValidForTrackingType(it.trackingTypeEnum, it)
        }
        val setsInYear = allValidWorkingSets.filter { toLocalDate(it.sessionStartedAt, zone).year == targetYear }

        var totalVolumeKg = 0.0
        var totalReps = 0
        for (set in setsInYear) {
            val reps = set.reps ?: 0
            if (reps > 0) totalReps += reps
            val weight = set.weightKg ?: 0.0
            if (weight > 0.0 && reps > 0) {
                totalVolumeKg += weight * reps
            }
        }
        val funComparison = buildFunVolumeComparison(totalVolumeKg)

        // 3. Top 3 exercícios e grupo muscular mais treinado no ano
        val setsInYearByExercise = setsInYear.groupBy { exerciseKey(it) }
        val topExercises = setsInYearByExercise.values
            .map { list ->
                val name = list.last().exerciseNameSnapshot
                val sessionsCount = list.map { it.sessionId }.toSet().size
                TopExerciseRank(
                    exerciseName = name,
                    setsCount = list.size,
                    sessionsCount = sessionsCount,
                )
            }
            .sortedWith(
                compareByDescending<TopExerciseRank> { it.setsCount }
                    .thenByDescending { it.sessionsCount }
                    .thenBy { it.exerciseName.lowercase() }
            )
            .take(3)

        val topMuscleEntry = setsInYear
            .mapNotNull { it.muscleGroupNamePt?.takeIf { m -> m.isNotBlank() } }
            .groupingBy { it }
            .eachCount()
            .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })

        // 4. Recordes pessoais batidos no ano (considerando todo histórico até aquele ponto)
        var recordsBrokenInYear = 0
        val allSetsByExercise = allValidWorkingSets.groupBy { exerciseKey(it) }
        allSetsByExercise.values.forEach { exerciseSets ->
            val trackingType = exerciseSets.last().trackingTypeEnum
            val sessionBests = exerciseSets
                .groupBy { it.sessionId }
                .values
                .mapNotNull { PersonalRecordEvaluator.findBest(trackingType, it) }
                .sortedWith(compareBy<RecordedSetEntry> { it.sessionStartedAt }.thenBy { it.sessionId })

            var runningBest: RecordedSetEntry? = null
            for (best in sessionBests) {
                val beat = runningBest == null ||
                    PersonalRecordEvaluator.compare(trackingType, best, runningBest) > 0
                if (beat) {
                    runningBest = best
                    if (toLocalDate(best.sessionStartedAt, zone).year == targetYear) {
                        recordsBrokenInYear++
                    }
                }
            }
        }

        // 5. Maior destaque de evolução positiva dentro do ano (nunca exibe quedas)
        val biggestProgress = findBiggestPositiveProgressInYear(setsInYearByExercise, weightUnit)

        // 6. Passos no ano
        val stepsInYear = dailySteps.filter {
            it.steps > 0 && it.dateIso.startsWith("$targetYear-")
        }
        val totalStepsInYear = stepsInYear.sumOf { it.steps.toLong() }
        val bestStepEntry = stepsInYear.maxWithOrNull(
            compareBy<DailyStepEntity> { it.steps }.thenBy { it.dateIso }
        )
        val bestStepDay = bestStepEntry?.let { BestStepDay(dateIso = it.dateIso, steps = it.steps) }

        // 7. Corridas no ano
        val runsInYear = runSessions.filter { toLocalDate(it.startedAt, zone).year == targetYear }
        val totalRunDistanceKm = runsInYear.sumOf { it.distanceMeters } / 1000.0
        val longestRunKm = (runsInYear.maxOfOrNull { it.distanceMeters } ?: 0.0) / 1000.0

        // 8. Calistenia e Deload no ano
        val calisthenicsMarks = setsInYearByExercise.values
            .filter { list ->
                val t = list.last().trackingTypeEnum
                t == ExerciseTrackingType.REPS_ONLY || t == ExerciseTrackingType.TIME_SECONDS
            }
            .mapNotNull { list ->
                val t = list.last().trackingTypeEnum
                val best = PersonalRecordEvaluator.findBest(t, list) ?: return@mapNotNull null
                val formatted = formatSetMetric(
                    trackingType = t,
                    weightKg = best.weightKg,
                    assistanceKg = best.assistanceKg,
                    reps = best.reps,
                    durationSeconds = best.durationSeconds,
                    unit = weightUnit,
                )
                val score = if (t == ExerciseTrackingType.TIME_SECONDS) (best.durationSeconds ?: 0) else (best.reps ?: 0)
                Triple(best.exerciseNameSnapshot, formatted, score)
            }
            .sortedByDescending { it.third }
            .take(3)
            .map { CalisthenicsMarkHighlight(exerciseName = it.first, formattedMark = it.second) }

        // Degraus de calistenia concluídos (se houver treinos no ano ou se for o ano atual)
        val completedStepsTotal = if (targetYear == currentYear || sessionsInYear.isNotEmpty()) {
            progressionSteps.count { it.isCompleted }
        } else {
            0
        }

        val deloadWeeksInYear = deloadWeeks.count { it.weekStartIso.startsWith("$targetYear-") }

        return YearReviewSummary(
            year = targetYear,
            availableYears = availableYears,
            totalWorkouts = totalWorkouts,
            totalMinutesTrained = totalMinutesTrained,
            mostActiveMonthName = mostActiveMonthName,
            mostActiveMonthWorkouts = mostActiveMonthWorkouts,
            favoriteWeekdayName = favoriteWeekdayName,
            favoriteWeekdayWorkouts = favoriteWeekdayWorkouts,
            longestWeeklyStreakInYear = longestStreak,
            totalVolumeKg = totalVolumeKg,
            funVolumeComparison = funComparison,
            totalWorkingSets = setsInYear.size,
            totalReps = totalReps,
            topExercises = topExercises,
            topMuscleGroupName = topMuscleEntry?.key,
            topMuscleGroupSets = topMuscleEntry?.value ?: 0,
            personalRecordsBrokenInYear = recordsBrokenInYear,
            biggestProgressHighlight = biggestProgress,
            totalStepsInYear = totalStepsInYear,
            bestStepDay = bestStepDay,
            totalRunsCount = runsInYear.size,
            totalRunDistanceKm = totalRunDistanceKm,
            longestRunKm = longestRunKm,
            completedCalisthenicsStepsCount = completedStepsTotal,
            bestCalisthenicsMarks = calisthenicsMarks,
            deloadWeeksCount = deloadWeeksInYear,
        )
    }

    private fun findBiggestPositiveProgressInYear(
        setsInYearByExercise: Map<String, List<RecordedSetEntry>>,
        weightUnit: WeightUnit,
    ): ExerciseProgressHighlight? {
        var bestCandidate: Pair<Double, ExerciseProgressHighlight>? = null

        setsInYearByExercise.values.forEach { exerciseSets ->
            val trackingType = exerciseSets.last().trackingTypeEnum
            val sessionBests = exerciseSets
                .groupBy { it.sessionId }
                .values
                .mapNotNull { PersonalRecordEvaluator.findBest(trackingType, it) }
                .sortedWith(compareBy<RecordedSetEntry> { it.sessionStartedAt }.thenBy { it.sessionId })

            if (sessionBests.size < 2) return@forEach
            val firstBest = sessionBests.first()
            val overallBest = PersonalRecordEvaluator.findBest(trackingType, sessionBests) ?: return@forEach
            if (PersonalRecordEvaluator.compare(trackingType, overallBest, firstBest) <= 0) return@forEach

            val (scorePct, improvementLabel) = when (trackingType) {
                ExerciseTrackingType.WEIGHT_REPS,
                ExerciseTrackingType.EXTRA_WEIGHT -> {
                    val startW = firstBest.weightKg ?: 0.0
                    val endW = overallBest.weightKg ?: 0.0
                    val diffKg = endW - startW
                    if (diffKg >= 0.5 && startW > 0.0) {
                        val pct = (diffKg / startW) * 100.0
                        pct to "+${weightUnit.formatWithUnit(diffKg)}"
                    } else {
                        val repDiff = (overallBest.reps ?: 0) - (firstBest.reps ?: 0)
                        if (repDiff > 0) (repDiff * 5.0) to "+$repDiff reps" else return@forEach
                    }
                }
                ExerciseTrackingType.REPS_ONLY -> {
                    val startR = firstBest.reps ?: 0
                    val endR = overallBest.reps ?: 0
                    val diff = endR - startR
                    if (diff > 0 && startR > 0) ((diff.toDouble() / startR) * 100.0) to "+$diff reps" else return@forEach
                }
                ExerciseTrackingType.TIME_SECONDS -> {
                    val startS = firstBest.durationSeconds ?: 0
                    val endS = overallBest.durationSeconds ?: 0
                    val diff = endS - startS
                    if (diff > 0 && startS > 0) ((diff.toDouble() / startS) * 100.0) to "+${diff}s" else return@forEach
                }
                ExerciseTrackingType.ASSISTED -> {
                    val startA = firstBest.assistanceKg ?: 0.0
                    val endA = overallBest.assistanceKg ?: 0.0
                    val reduced = startA - endA
                    if (reduced >= 0.5 && startA > 0.0) {
                        ((reduced / startA) * 100.0) to "-${weightUnit.formatWithUnit(reduced)} assistência"
                    } else {
                        return@forEach
                    }
                }
            }

            val highlight = ExerciseProgressHighlight(
                exerciseName = overallBest.exerciseNameSnapshot,
                trackingType = trackingType,
                startMetricFormatted = formatSetMetric(
                    trackingType, firstBest.weightKg, firstBest.assistanceKg, firstBest.reps, firstBest.durationSeconds, weightUnit
                ),
                bestMetricFormatted = formatSetMetric(
                    trackingType, overallBest.weightKg, overallBest.assistanceKg, overallBest.reps, overallBest.durationSeconds, weightUnit
                ),
                improvementLabel = improvementLabel,
            )

            if (bestCandidate == null || scorePct > bestCandidate!!.first) {
                bestCandidate = scorePct to highlight
            }
        }

        return bestCandidate?.second
    }

    fun buildFunVolumeComparison(totalVolumeKg: Double): String? {
        if (totalVolumeKg < 200.0) return null
        return when {
            totalVolumeKg >= 60_000.0 -> {
                val elephants = (totalVolumeKg / 6_000.0).roundToInt().coerceAtLeast(1)
                "Equivalente a levantar ~$elephants elefantes adultos!"
            }
            totalVolumeKg >= 10_000.0 -> {
                val cars = (totalVolumeKg / 1_200.0).roundToInt().coerceAtLeast(1)
                "Equivalente a levantar ~$cars carros populares!"
            }
            totalVolumeKg >= 2_000.0 -> {
                val pianos = (totalVolumeKg / 350.0).roundToInt().coerceAtLeast(1)
                "Equivalente a levantar ~$pianos pianos de cauda!"
            }
            else -> {
                val pandas = (totalVolumeKg / 100.0).roundToInt().coerceAtLeast(1)
                "Equivalente a levantar ~$pandas pandas gigantes!"
            }
        }
    }
}
