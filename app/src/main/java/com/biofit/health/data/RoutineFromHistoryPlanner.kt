package com.biofit.health.data

import com.biofit.health.data.entity.RoutineSetType
import java.util.Locale

data class HistorySetCandidate(
    val setNumber: Int,
    val weightKg: Double? = null,
    val assistanceKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val isWarmup: Boolean = false,
    val isDropSet: Boolean = false,
    val isCompleted: Boolean = true,
)

data class HistoryExerciseCandidate(
    val exerciseId: Long,
    val position: Int,
    val restSeconds: Int = 90,
    val targetRepsMin: Int = 8,
    val targetRepsMax: Int = 12,
    val targetDurationSeconds: Int? = null,
    val notes: String = "",
    val sets: List<HistorySetCandidate>,
)

data class HistorySessionCandidate(
    val sessionId: Long,
    val title: String,
    val startedAt: Long,
    val finishedAt: Long,
    val notes: String = "",
    val exercises: List<HistoryExerciseCandidate>,
)

data class PlannedRoutineSet(
    val setIndex: Int,
    val setType: RoutineSetType,
    val targetWeightKg: Double?,
    val targetReps: Int?,
    val targetDurationSeconds: Int?,
    val targetAssistanceKg: Double?,
)

data class PlannedRoutineExercise(
    val exerciseId: Long,
    val position: Int,
    val targetSets: Int,
    val targetRepsMin: Int,
    val targetRepsMax: Int,
    val targetDurationSeconds: Int?,
    val restSeconds: Int,
    val notes: String,
    val sets: List<PlannedRoutineSet>,
)

data class PlannedRoutine(
    val name: String,
    val notes: String,
    val sourceSessionId: Long,
    val exercises: List<PlannedRoutineExercise>,
)

data class SavedRoutineResult(
    val routineId: Long,
    val routineName: String,
    val exerciseCount: Int,
)

/**
 * Planejador puro em Kotlin para derivar rotinas reutilizáveis (com exercícios e routine_sets)
 * a partir de sessões de treino concluídas ou importadas (ex.: CSV do Hevy).
 */
object RoutineFromHistoryPlanner {

    private val genericTitles = setOf(
        "treino",
        "treino livre",
        "treino hevy",
        "registro rápido",
        "registro rapido",
        "workout",
        "free workout",
        "untitled",
        "sem título",
        "sem titulo",
    )

    fun normalizeTitle(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    fun isGenericOrBlankTitle(raw: String): Boolean {
        val normalized = normalizeTitle(raw)
        return normalized.isBlank() || normalized in genericTitles
    }

    /**
     * Agrupa sessões pelo título normalizado, ignora títulos vazios/genéricos ou já existentes
     * como rotina salva, escolhe a sessão mais recente de cada título e monta os exercícios e séries.
     */
    fun planRoutinesFromSessions(
        sessions: List<HistorySessionCandidate>,
        existingRoutineNames: Set<String>,
    ): List<PlannedRoutine> {
        val existingNormalized = existingRoutineNames
            .map { normalizeTitle(it) }
            .filter { it.isNotBlank() }
            .toSet()

        val eligibleSessions = sessions.filter { session ->
            !isGenericOrBlankTitle(session.title) &&
                session.exercises.any { it.exerciseId > 0L } &&
                normalizeTitle(session.title) !in existingNormalized
        }

        if (eligibleSessions.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<String, MutableList<HistorySessionCandidate>>()
        eligibleSessions.forEach { session ->
            val key = normalizeTitle(session.title)
            grouped.getOrPut(key) { mutableListOf() }.add(session)
        }

        return grouped.values.mapNotNull { group ->
            val latest = group.maxWithOrNull(
                compareBy<HistorySessionCandidate> { it.startedAt }
                    .thenBy { it.finishedAt }
                    .thenBy { it.sessionId }
            ) ?: return@mapNotNull null

            planSingleRoutine(
                session = latest,
                overrideName = latest.title.trim(),
            )
        }
    }

    /**
     * Converte uma única sessão em uma rotina planejada (exercícios ordenados + routine_sets).
     */
    fun planSingleRoutine(
        session: HistorySessionCandidate,
        overrideName: String? = null,
    ): PlannedRoutine? {
        val orderedExercises = session.exercises
            .sortedBy { it.position }
            .filter { it.exerciseId > 0L }
        if (orderedExercises.isEmpty()) return null

        val routineName = (overrideName ?: session.title).trim().ifBlank { "Rotina do histórico" }
        val cleanNotes = session.notes.trim().let { note ->
            if (note.equals("Importado do Hevy", ignoreCase = true)) "" else note
        }

        val plannedExercises = orderedExercises.mapIndexed { idx, ex ->
            val completedSets = ex.sets.filter { it.isCompleted }
            val sourceSets = (if (completedSets.isNotEmpty()) completedSets else ex.sets)
                .sortedBy { it.setNumber }

            val workingSets = sourceSets.filter { !it.isWarmup }
            val repValues = workingSets.mapNotNull { it.reps?.takeIf { r -> r > 0 } }
                .ifEmpty { sourceSets.mapNotNull { it.reps?.takeIf { r -> r > 0 } } }
            val durationValues = workingSets.mapNotNull { it.durationSeconds?.takeIf { d -> d > 0 } }
                .ifEmpty { sourceSets.mapNotNull { it.durationSeconds?.takeIf { d -> d > 0 } } }

            val targetRepsMin = (repValues.minOrNull() ?: ex.targetRepsMin).coerceIn(1, 100)
            val targetRepsMax = (repValues.maxOrNull() ?: ex.targetRepsMax).coerceIn(targetRepsMin, 100)
            val targetDurationSeconds = durationValues.maxOrNull()?.coerceIn(5, 3600)
                ?: ex.targetDurationSeconds?.coerceIn(5, 3600)

            val plannedSets = if (sourceSets.isNotEmpty()) {
                sourceSets.mapIndexed { setIdx, s ->
                    val type = when {
                        s.isWarmup -> RoutineSetType.WARMUP
                        s.isDropSet -> RoutineSetType.DROP
                        else -> RoutineSetType.NORMAL
                    }
                    PlannedRoutineSet(
                        setIndex = setIdx + 1,
                        setType = type,
                        targetWeightKg = s.weightKg,
                        targetReps = s.reps,
                        targetDurationSeconds = s.durationSeconds,
                        targetAssistanceKg = s.assistanceKg,
                    )
                }
            } else {
                listOf(
                    PlannedRoutineSet(
                        setIndex = 1,
                        setType = RoutineSetType.NORMAL,
                        targetWeightKg = null,
                        targetReps = if (targetDurationSeconds == null) targetRepsMin else null,
                        targetDurationSeconds = targetDurationSeconds,
                        targetAssistanceKg = null,
                    )
                )
            }

            PlannedRoutineExercise(
                exerciseId = ex.exerciseId,
                position = idx,
                targetSets = plannedSets.size.coerceIn(1, 20),
                targetRepsMin = targetRepsMin,
                targetRepsMax = targetRepsMax,
                targetDurationSeconds = targetDurationSeconds,
                restSeconds = ex.restSeconds.coerceIn(0, 600),
                notes = ex.notes.trim(),
                sets = plannedSets,
            )
        }

        return PlannedRoutine(
            name = routineName,
            notes = cleanNotes,
            sourceSessionId = session.sessionId,
            exercises = plannedExercises,
        )
    }

    fun resolveUniqueRoutineName(baseName: String, existingRoutineNames: Set<String>): String {
        val cleanBase = baseName.trim().ifBlank { "Rotina do histórico" }
        val normalizedExisting = existingRoutineNames.map { normalizeTitle(it) }.toSet()
        if (normalizeTitle(cleanBase) !in normalizedExisting) return cleanBase
        var suffix = 2
        while (true) {
            val candidate = "$cleanBase ($suffix)"
            if (normalizeTitle(candidate) !in normalizedExisting) return candidate
            suffix++
        }
    }
}
