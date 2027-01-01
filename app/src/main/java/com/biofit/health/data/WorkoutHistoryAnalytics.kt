package com.biofit.health.data

import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.dao.SessionExerciseSearchRow
import com.biofit.health.data.entity.RecoveryLogEntity
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class AllTimeWorkoutStats(
    val totalWorkouts: Int,
    val totalVolumeKg: Double,
    val totalWorkingSets: Int,
    val totalDurationMinutes: Long,
    val totalRecordsBroken: Int,
)

data class SessionHistoryItem(
    val session: CompletedSessionSummary,
    val yearMonth: YearMonth,
    val durationMinutes: Int,
    val volumeKg: Double,
    val recordsBrokenCount: Int,
    val exerciseNames: List<String>,
    val hasPainRecorded: Boolean,
)

data class HistoryMonthGroup(
    val yearMonth: YearMonth,
    val items: List<SessionHistoryItem>,
)

object WorkoutHistoryCalculator {

    private fun exerciseKey(entry: RecordedSetEntry): String {
        return entry.exerciseId?.let { "id:$it" } ?: "name:${entry.exerciseNameSnapshot.lowercase()}"
    }

    fun calculateAllTimeStatsAndItems(
        completedSessions: List<CompletedSessionSummary>,
        finishedWorkingSets: List<RecordedSetEntry>,
        sessionExercises: List<SessionExerciseSearchRow>,
        recoveryLogs: List<RecoveryLogEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Pair<AllTimeWorkoutStats, List<SessionHistoryItem>> {
        val validWorkingSets = finishedWorkingSets.filter { !it.isWarmup }

        // Volume por sessão (somente séries com carga > 0 e reps > 0)
        val volumeBySession = mutableMapOf<Long, Double>()
        var totalVolumeKg = 0.0
        for (set in validWorkingSets) {
            val w = set.weightKg ?: 0.0
            val r = set.reps ?: 0
            if (w > 0.0 && r > 0) {
                val vol = w * r
                volumeBySession[set.sessionId] = (volumeBySession[set.sessionId] ?: 0.0) + vol
                totalVolumeKg += vol
            }
        }

        // Recordes batidos por sessão (cronológico por exercício)
        val recordsBySession = mutableMapOf<Long, Int>()
        var totalRecords = 0
        val setsByExercise = validWorkingSets.groupBy { exerciseKey(it) }
        setsByExercise.values.forEach { exerciseSets ->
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
                    totalRecords++
                    recordsBySession[best.sessionId] = (recordsBySession[best.sessionId] ?: 0) + 1
                }
            }
        }

        val exercisesBySession = sessionExercises.groupBy { it.sessionId }
        val painSessionIdsFromRecovery = recoveryLogs
            .filter { it.sessionId != null && it.painIntensity > 0 }
            .mapNotNull { it.sessionId }
            .toSet()

        var totalDurationMinutes = 0L
        val items = completedSessions
            .sortedWith(compareByDescending<CompletedSessionSummary> { it.startedAt }.thenByDescending { it.id })
            .map { session ->
                val durMin = ((session.finishedAt - session.startedAt).coerceAtLeast(0L) / 60_000L).toInt()
                totalDurationMinutes += durMin
                val exRows = exercisesBySession[session.id].orEmpty()
                val exNames = exRows.map { it.exerciseNameSnapshot }.distinct()
                val hasPain = exRows.any { it.hadPain } || session.id in painSessionIdsFromRecovery
                val ym = YearMonth.from(Instant.ofEpochMilli(session.startedAt).atZone(zone))
                SessionHistoryItem(
                    session = session,
                    yearMonth = ym,
                    durationMinutes = durMin,
                    volumeKg = volumeBySession[session.id] ?: 0.0,
                    recordsBrokenCount = recordsBySession[session.id] ?: 0,
                    exerciseNames = exNames,
                    hasPainRecorded = hasPain,
                )
            }

        val stats = AllTimeWorkoutStats(
            totalWorkouts = completedSessions.size,
            totalVolumeKg = totalVolumeKg,
            totalWorkingSets = validWorkingSets.size,
            totalDurationMinutes = totalDurationMinutes,
            totalRecordsBroken = totalRecords,
        )

        return stats to items
    }

    fun filterHistoryItems(
        items: List<SessionHistoryItem>,
        query: String = "",
        selectedYearMonth: YearMonth? = null,
        selectedYear: Int? = null,
        onlyWithPain: Boolean = false,
    ): List<SessionHistoryItem> {
        val q = query.trim().lowercase()
        return items.filter { item ->
            val matchesMonth = selectedYearMonth == null || item.yearMonth == selectedYearMonth
            val matchesYear = selectedYear == null || item.yearMonth.year == selectedYear
            val matchesPain = !onlyWithPain || item.hasPainRecorded
            val matchesQuery = q.isEmpty() ||
                item.session.routineNameSnapshot.lowercase().contains(q) ||
                item.session.notes.lowercase().contains(q) ||
                item.exerciseNames.any { it.lowercase().contains(q) }
            matchesMonth && matchesYear && matchesPain && matchesQuery
        }
    }

    fun groupByMonth(items: List<SessionHistoryItem>): List<HistoryMonthGroup> {
        return items
            .groupBy { it.yearMonth }
            .entries
            .sortedByDescending { it.key }
            .map { (ym, list) -> HistoryMonthGroup(yearMonth = ym, items = list) }
    }
}
