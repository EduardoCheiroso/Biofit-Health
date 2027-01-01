package com.biofit.health.data

import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

data class MuscleVolumeEntry(
    val muscleGroupName: String,
    val workingSets: Int,
    val muscleGroupId: String = ExerciseCategoryResolver.normalizeKnownMuscleGroupId(muscleGroupName)
        ?: ExerciseCategoryResolver.OTHER_MUSCLE_GROUP_ID,
)

data class ExerciseMonthComparison(
    val exerciseKey: String,
    val exerciseId: Long?,
    val exerciseName: String,
    val trackingType: ExerciseTrackingType,
    val previousMonthBest: RecordedSetEntry?,
    val currentMonthBest: RecordedSetEntry?,
) {
    fun primaryFormatted(entry: RecordedSetEntry?, unit: WeightUnit): String {
        if (entry == null) return "—"
        return when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS -> unit.formatWithUnit(entry.weightKg ?: 0.0)
            ExerciseTrackingType.REPS_ONLY -> {
                val r = entry.reps ?: 0
                if (r == 1) "1 rep" else "$r reps"
            }
            ExerciseTrackingType.TIME_SECONDS -> {
                val s = entry.durationSeconds ?: 0
                if (s >= 60) {
                    val m = s / 60
                    val rem = s % 60
                    if (rem == 0) "${m}min" else "${m}m ${rem}s"
                } else {
                    "${s}s"
                }
            }
            ExerciseTrackingType.EXTRA_WEIGHT -> "+${unit.formatWithUnit(entry.weightKg ?: 0.0)}"
            ExerciseTrackingType.ASSISTED -> "-${unit.formatWithUnit(entry.assistanceKg ?: 0.0)}"
        }
    }

    fun secondaryFormatted(entry: RecordedSetEntry?): String? {
        if (entry == null) return null
        return when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS,
            ExerciseTrackingType.EXTRA_WEIGHT,
            ExerciseTrackingType.ASSISTED -> {
                val r = entry.reps ?: return null
                if (r == 1) "1 rep" else "$r reps"
            }
            ExerciseTrackingType.REPS_ONLY,
            ExerciseTrackingType.TIME_SECONDS -> null
        }
    }

    val comparisonTrend: Int
        get() {
            val prev = previousMonthBest ?: return 0
            val curr = currentMonthBest ?: return 0
            return PersonalRecordEvaluator.compare(trackingType, curr, prev).coerceIn(-1, 1)
        }

    fun deltaLabel(unit: WeightUnit): String? {
        val prev = previousMonthBest ?: return null
        val curr = currentMonthBest ?: return null
        return when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS,
            ExerciseTrackingType.EXTRA_WEIGHT -> {
                val diffKg = (curr.weightKg ?: 0.0) - (prev.weightKg ?: 0.0)
                if (abs(diffKg) >= 0.05) {
                    val sign = if (diffKg > 0) "+" else "-"
                    "$sign${unit.formatWithUnit(abs(diffKg))}"
                } else {
                    val repDiff = (curr.reps ?: 0) - (prev.reps ?: 0)
                    when {
                        repDiff > 0 -> "+$repDiff reps"
                        repDiff < 0 -> "$repDiff reps"
                        else -> "Igual"
                    }
                }
            }
            ExerciseTrackingType.REPS_ONLY -> {
                val repDiff = (curr.reps ?: 0) - (prev.reps ?: 0)
                when {
                    repDiff > 0 -> "+$repDiff reps"
                    repDiff < 0 -> "$repDiff reps"
                    else -> "Igual"
                }
            }
            ExerciseTrackingType.TIME_SECONDS -> {
                val secDiff = (curr.durationSeconds ?: 0) - (prev.durationSeconds ?: 0)
                when {
                    secDiff > 0 -> "+${secDiff}s"
                    secDiff < 0 -> "${secDiff}s"
                    else -> "Igual"
                }
            }
            ExerciseTrackingType.ASSISTED -> {
                // Menor assistência significa evolução de força
                val diffAssistKg = (curr.assistanceKg ?: 0.0) - (prev.assistanceKg ?: 0.0)
                if (abs(diffAssistKg) >= 0.05) {
                    val sign = if (diffAssistKg > 0) "+" else "-"
                    "$sign${unit.formatWithUnit(abs(diffAssistKg))} alívio"
                } else {
                    val repDiff = (curr.reps ?: 0) - (prev.reps ?: 0)
                    when {
                        repDiff > 0 -> "+$repDiff reps"
                        repDiff < 0 -> "$repDiff reps"
                        else -> "Igual"
                    }
                }
            }
        }
    }
}

data class EvolutionMonthlySummary(
    val month: YearMonth,
    val completedWorkoutsCount: Int,
    val recordsBrokenCount: Int,
    val totalWorkingSets: Int,
    val muscleVolume: List<MuscleVolumeEntry>,
    val exerciseComparisons: List<ExerciseMonthComparison>,
)

data class WeekDayTrainingStatus(
    val date: LocalDate,
    val dayShortLabel: String,
    val hasWorkout: Boolean,
    val isToday: Boolean,
    val workoutCount: Int,
)

data class DashboardSummary(
    val weekDays: List<WeekDayTrainingStatus>,
    val currentWeekWorkouts: List<CompletedSessionSummary>,
    val currentStreakWeeks: Int,
    val trainedThisWeek: Boolean,
    val bestStreakWeeks: Int,
    val recentSessions: List<CompletedSessionSummary>,
)

object WorkoutAnalyticsCalculator {

    private fun exerciseKey(entry: RecordedSetEntry): String {
        return entry.exerciseId?.let { "id:$it" } ?: "name:${entry.exerciseNameSnapshot.lowercase()}"
    }

    private fun toYearMonth(epochMillis: Long, zone: ZoneId): YearMonth {
        return YearMonth.from(Instant.ofEpochMilli(epochMillis).atZone(zone))
    }

    private fun toLocalDate(epochMillis: Long, zone: ZoneId): LocalDate {
        return Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    }

    fun calculateEvolutionMonthly(
        targetMonth: YearMonth,
        completedSessions: List<CompletedSessionSummary>,
        finishedWorkingSets: List<RecordedSetEntry>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): EvolutionMonthlySummary {
        val previousMonth = targetMonth.minusMonths(1)

        val completedInMonth = completedSessions.count { session ->
            toYearMonth(session.startedAt, zone) == targetMonth
        }

        val setsInTargetMonth = finishedWorkingSets.filter { set ->
            !set.isWarmup &&
                PersonalRecordEvaluator.isValidForTrackingType(set.trackingTypeEnum, set) &&
                toYearMonth(set.sessionStartedAt, zone) == targetMonth
        }

        val muscleVolume = aggregateMuscleVolume(setsInTargetMonth)

        // Recordes batidos no mês selecionado:
        // Para cada exercício, avalia a melhor série de cada sessão em ordem cronológica.
        var recordsBrokenInMonth = 0
        val setsByExercise = finishedWorkingSets
            .filter { !it.isWarmup }
            .groupBy { exerciseKey(it) }

        setsByExercise.values.forEach { exerciseSets ->
            val trackingType = exerciseSets.last().trackingTypeEnum
            val sessionBests = exerciseSets
                .groupBy { it.sessionId }
                .values
                .mapNotNull { sessionSets ->
                    val best = PersonalRecordEvaluator.findBest(trackingType, sessionSets) ?: return@mapNotNull null
                    best
                }
                .sortedWith(compareBy<RecordedSetEntry> { it.sessionStartedAt }.thenBy { it.sessionId })

            var runningBest: RecordedSetEntry? = null
            for (sessionBest in sessionBests) {
                val beat = runningBest == null ||
                    PersonalRecordEvaluator.compare(trackingType, sessionBest, runningBest) > 0
                if (beat) {
                    runningBest = sessionBest
                    if (toYearMonth(sessionBest.sessionStartedAt, zone) == targetMonth) {
                        recordsBrokenInMonth++
                    }
                }
            }
        }

        // Tabela comparativa: Mês passado vs Mês atual por exercício
        val comparisons = setsByExercise.mapNotNull { (key, allExerciseSets) ->
            val trackingType = allExerciseSets.last().trackingTypeEnum
            val prevSets = allExerciseSets.filter { toYearMonth(it.sessionStartedAt, zone) == previousMonth }
            val currSets = allExerciseSets.filter { toYearMonth(it.sessionStartedAt, zone) == targetMonth }
            val prevBest = PersonalRecordEvaluator.findBest(trackingType, prevSets)
            val currBest = PersonalRecordEvaluator.findBest(trackingType, currSets)
            if (prevBest == null && currBest == null) return@mapNotNull null

            val reference = currBest ?: prevBest ?: allExerciseSets.last()
            ExerciseMonthComparison(
                exerciseKey = key,
                exerciseId = reference.exerciseId,
                exerciseName = reference.exerciseNameSnapshot,
                trackingType = trackingType,
                previousMonthBest = prevBest,
                currentMonthBest = currBest,
            )
        }.sortedWith(
            compareByDescending<ExerciseMonthComparison> { it.currentMonthBest != null }
                .thenBy { it.exerciseName.lowercase() }
        )

        return EvolutionMonthlySummary(
            month = targetMonth,
            completedWorkoutsCount = completedInMonth,
            recordsBrokenCount = recordsBrokenInMonth,
            totalWorkingSets = setsInTargetMonth.size,
            muscleVolume = muscleVolume,
            exerciseComparisons = comparisons,
        )
    }

    fun calculateDashboard(
        completedSessions: List<CompletedSessionSummary>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): DashboardSummary {
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val thisSunday = thisMonday.plusDays(6)

        val dayLabels = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
        val sessionDates = completedSessions.associateBy(
            keySelector = { it.id },
            valueTransform = { toLocalDate(it.startedAt, zone) },
        )

        val currentWeekWorkouts = completedSessions.filter { session ->
            val date = sessionDates[session.id] ?: return@filter false
            !date.isBefore(thisMonday) && !date.isAfter(thisSunday)
        }

        val weekCountsByDate = currentWeekWorkouts
            .groupingBy { sessionDates[it.id]!! }
            .eachCount()

        val weekDays = (0L..6L).map { offset ->
            val date = thisMonday.plusDays(offset)
            val count = weekCountsByDate[date] ?: 0
            WeekDayTrainingStatus(
                date = date,
                dayShortLabel = dayLabels[offset.toInt()],
                hasWorkout = count > 0,
                isToday = date == today,
                workoutCount = count,
            )
        }

        val trainedMondays = completedSessions
            .map { toLocalDate(it.startedAt, zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSet()

        val trainedThisWeek = thisMonday in trainedMondays
        val streakStart = when {
            trainedThisWeek -> thisMonday
            thisMonday.minusWeeks(1) in trainedMondays -> thisMonday.minusWeeks(1)
            else -> null
        }

        var currentStreak = 0
        var cursor = streakStart
        while (cursor != null && cursor in trainedMondays) {
            currentStreak++
            cursor = cursor.minusWeeks(1)
        }

        var bestStreak = 0
        val sortedMondays = trainedMondays.sorted()
        var running = 0
        var prevMonday: LocalDate? = null
        for (monday in sortedMondays) {
            running = if (prevMonday != null && monday == prevMonday.plusWeeks(1)) {
                running + 1
            } else {
                1
            }
            if (running > bestStreak) bestStreak = running
            prevMonday = monday
        }

        return DashboardSummary(
            weekDays = weekDays,
            currentWeekWorkouts = currentWeekWorkouts,
            currentStreakWeeks = currentStreak,
            trainedThisWeek = trainedThisWeek,
            bestStreakWeeks = bestStreak,
            recentSessions = completedSessions,
        )
    }

    /**
     * Agrega séries válidas por grupo muscular com ID padronizado de `muscle_groups`.
     */
    fun aggregateMuscleVolume(workingSets: List<RecordedSetEntry>): List<MuscleVolumeEntry> {
        if (workingSets.isEmpty()) return emptyList()
        return workingSets
            .groupBy { set ->
                val resolvedId = ExerciseCategoryResolver.resolveMuscleGroupId(
                    exerciseName = set.exerciseNameSnapshot,
                    currentMuscleGroupId = set.muscleGroupNamePt,
                )
                val resolvedNamePt = ExerciseCategoryResolver.resolveMuscleGroupNamePt(
                    exerciseName = set.exerciseNameSnapshot,
                    currentMuscleGroupNamePt = set.muscleGroupNamePt,
                )
                resolvedId to resolvedNamePt
            }
            .map { (groupKey, sets) ->
                MuscleVolumeEntry(
                    muscleGroupName = groupKey.second,
                    workingSets = sets.size,
                    muscleGroupId = groupKey.first,
                )
            }
            .sortedWith(compareByDescending<MuscleVolumeEntry> { it.workingSets }.thenBy { it.muscleGroupName })
    }

    /**
     * Calcula o volume de séries válidas por grupo muscular nos últimos [days] dias (incluindo [today]).
     */
    fun calculateMuscleVolumeLastDays(
        days: Int = 7,
        finishedWorkingSets: List<RecordedSetEntry>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<MuscleVolumeEntry> {
        if (days <= 0 || finishedWorkingSets.isEmpty()) return emptyList()
        val cutoffDate = today.minusDays((days - 1).toLong())
        val setsInWindow = finishedWorkingSets.filter { set ->
            !set.isWarmup &&
                PersonalRecordEvaluator.isValidForTrackingType(set.trackingTypeEnum, set) &&
                !toLocalDate(set.sessionStartedAt, zone).isBefore(cutoffDate) &&
                !toLocalDate(set.sessionStartedAt, zone).isAfter(today)
        }
        return aggregateMuscleVolume(setsInWindow)
    }

    /**
     * Calcula o volume de séries válidas concluídas por grupo muscular em uma sessão específica
     * (usado no resumo pós-treino).
     */
    fun calculateSessionMuscleVolume(
        exercises: List<WorkoutExerciseEntity>,
        sets: List<WorkoutSetEntity>,
        allExercises: List<ExerciseWithMuscle>,
    ): List<MuscleVolumeEntry> {
        if (exercises.isEmpty() || sets.isEmpty()) return emptyList()
        val catalogById = allExercises.associateBy { it.id }
        val completedSetsByExercise = sets
            .filter { it.isCompleted && !it.isWarmup }
            .groupBy { it.workoutExerciseId }

        val countsByGroup = LinkedHashMap<Pair<String, String>, Int>()
        for (workoutEx in exercises) {
            val workingSetsCount = completedSetsByExercise[workoutEx.id]?.size ?: 0
            if (workingSetsCount <= 0) continue

            val catalogMatch = workoutEx.exerciseId?.let { catalogById[it] }
            val resolvedId = ExerciseCategoryResolver.resolveMuscleGroupId(
                exerciseName = workoutEx.exerciseNameSnapshot,
                alternateName = catalogMatch?.nameEn.orEmpty(),
                currentMuscleGroupId = catalogMatch?.primaryMuscleGroupId,
            )
            val resolvedNamePt = ExerciseCategoryResolver.STANDARD_MUSCLE_GROUP_NAMES_PT[resolvedId]
                ?: catalogMatch?.primaryMuscleNamePt
                ?: "Outro"
            val key = resolvedId to resolvedNamePt
            countsByGroup[key] = (countsByGroup[key] ?: 0) + workingSetsCount
        }

        return countsByGroup.entries
            .map { (key, count) ->
                MuscleVolumeEntry(
                    muscleGroupName = key.second,
                    workingSets = count,
                    muscleGroupId = key.first,
                )
            }
            .sortedWith(compareByDescending<MuscleVolumeEntry> { it.workingSets }.thenBy { it.muscleGroupName })
    }
}
