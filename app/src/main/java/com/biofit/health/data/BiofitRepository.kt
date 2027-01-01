package com.biofit.health.data

import android.content.Context
import androidx.room.withTransaction
import com.biofit.health.backup.BiofitBackupPayload
import com.biofit.health.backup.BiofitBackupSerializer
import com.biofit.health.backup.CatalogExerciseOverride
import com.biofit.health.backup.CsvWorkoutCodec
import com.biofit.health.backup.ExportWorkoutCsvRow
import com.biofit.health.backup.HevyImportSummary
import com.biofit.health.backup.HevyParseResult
import com.biofit.health.backup.ImportFileFormat
import com.biofit.health.calendar.CalendarLogic
import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.PreviousSetSummary
import com.biofit.health.data.dao.ProgressionLadderSummary
import com.biofit.health.data.dao.ProgressionStepDetail
import com.biofit.health.data.dao.RecordedSetEntry
import com.biofit.health.data.dao.RoutineExerciseDetail
import com.biofit.health.data.dao.RoutineSummary
import com.biofit.health.data.dao.SwimmingRecordRow
import com.biofit.health.data.entity.AppThemeMode
import com.biofit.health.ui.theme.BiofitThemePalette
import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CalendarEventType
import com.biofit.health.data.entity.CalendarRecurrence
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseEntity
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.data.entity.ProgressionLadderEntity
import com.biofit.health.data.entity.ProgressionStepEntity
import com.biofit.health.data.entity.RecipeEntity
import com.biofit.health.data.entity.RecipeIngredientEntity
import com.biofit.health.data.entity.RecoveryLogEntity
import com.biofit.health.data.entity.RoutineEntity
import com.biofit.health.data.entity.RoutineExerciseEntity
import com.biofit.health.data.entity.RoutineSetEntity
import com.biofit.health.data.entity.RoutineSetType
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.RunTrainingType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import com.biofit.health.interval.CompletedPhaseSplit
import com.biofit.health.interval.IntervalPerformanceMetrics
import com.biofit.health.interval.StructuredWorkoutBuilders
import com.biofit.health.data.entity.UserPreferenceEntity
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSessionEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Define o escopo de uma alteração feita durante um treino em andamento.
 */
enum class WorkoutChangeScope {
    ONLY_TODAY,
    UPDATE_SAVED_ROUTINE,
}

data class PersonalRecordSummary(
    val sessionId: Long,
    val exerciseId: Long?,
    val exerciseName: String,
    val muscleGroupNamePt: String?,
    val trackingType: ExerciseTrackingType,
    val weightKg: Double?,
    val assistanceKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
    val achievedAt: Long,
) {
    fun formattedValue(unit: WeightUnit = WeightUnit.KG): String = formatSetMetric(
        trackingType = trackingType,
        weightKg = weightKg,
        assistanceKg = assistanceKg,
        reps = reps,
        durationSeconds = durationSeconds,
        unit = unit,
    )
}

data class QuickSetLogResult(
    val isNewRecord: Boolean,
    val formattedMetric: String,
    val previousBestFormatted: String?,
)

data class PersonalRecordHit(
    val exerciseName: String,
    val formattedMetric: String,
    val trackingType: ExerciseTrackingType,
)

fun formatSetMetric(
    trackingType: ExerciseTrackingType,
    weightKg: Double?,
    assistanceKg: Double?,
    reps: Int?,
    durationSeconds: Int?,
    unit: WeightUnit = WeightUnit.KG,
): String {
    return when (trackingType) {
        ExerciseTrackingType.WEIGHT_REPS -> {
            val w = weightKg ?: 0.0
            val r = reps ?: 0
            "${unit.formatWithUnit(w)} × $r reps"
        }
        ExerciseTrackingType.REPS_ONLY -> {
            val r = reps ?: 0
            if (r == 1) "1 rep" else "$r reps"
        }
        ExerciseTrackingType.TIME_SECONDS -> {
            val s = durationSeconds ?: 0
            if (s >= 60) {
                val m = s / 60
                val rem = s % 60
                if (rem == 0) "${m}min (${s}s)" else "${m}min ${rem}s"
            } else {
                "$s s"
            }
        }
        ExerciseTrackingType.EXTRA_WEIGHT -> {
            val w = weightKg ?: 0.0
            val r = reps ?: 0
            "+${unit.formatWithUnit(w)} × $r reps"
        }
        ExerciseTrackingType.ASSISTED -> {
            val a = assistanceKg ?: 0.0
            val r = reps ?: 0
            "-${unit.formatWithUnit(a)} alívio × $r reps"
        }
    }
}

object PersonalRecordEvaluator {
    /**
     * Retorna positivo se [candidate] supera [currentBest] conforme o tipo de registro.
     * - REPS_ONLY: mais repetições (sem exigir carga).
     * - TIME_SECONDS: maior tempo de isometria em segundos (sem exigir carga).
     * - WEIGHT_REPS / EXTRA_WEIGHT: maior carga (desempate por mais repetições).
     * - ASSISTED: menor assistência em kg (menos alívio = mais força; desempate por mais repetições).
     */
    fun compare(
        trackingType: ExerciseTrackingType,
        candidate: RecordedSetEntry,
        currentBest: RecordedSetEntry,
    ): Int {
        return when (trackingType) {
            ExerciseTrackingType.REPS_ONLY -> {
                (candidate.reps ?: 0).compareTo(currentBest.reps ?: 0)
            }
            ExerciseTrackingType.TIME_SECONDS -> {
                (candidate.durationSeconds ?: 0).compareTo(currentBest.durationSeconds ?: 0)
            }
            ExerciseTrackingType.WEIGHT_REPS,
            ExerciseTrackingType.EXTRA_WEIGHT -> {
                val wCmp = (candidate.weightKg ?: 0.0).compareTo(currentBest.weightKg ?: 0.0)
                if (wCmp != 0) wCmp else (candidate.reps ?: 0).compareTo(currentBest.reps ?: 0)
            }
            ExerciseTrackingType.ASSISTED -> {
                val candAssist = candidate.assistanceKg ?: Double.MAX_VALUE
                val bestAssist = currentBest.assistanceKg ?: Double.MAX_VALUE
                val aCmp = bestAssist.compareTo(candAssist)
                if (aCmp != 0) aCmp else (candidate.reps ?: 0).compareTo(currentBest.reps ?: 0)
            }
        }
    }

    fun isValidForTrackingType(
        trackingType: ExerciseTrackingType,
        entry: RecordedSetEntry,
    ): Boolean {
        return when (trackingType) {
            ExerciseTrackingType.REPS_ONLY -> (entry.reps ?: 0) > 0
            ExerciseTrackingType.TIME_SECONDS -> (entry.durationSeconds ?: 0) > 0
            ExerciseTrackingType.WEIGHT_REPS -> (entry.weightKg ?: 0.0) > 0.0 && (entry.reps ?: 0) > 0
            ExerciseTrackingType.EXTRA_WEIGHT -> (entry.weightKg ?: 0.0) >= 0.0 && (entry.reps ?: 0) > 0
            ExerciseTrackingType.ASSISTED -> entry.assistanceKg != null && entry.assistanceKg >= 0.0 && (entry.reps ?: 0) > 0
        }
    }

    fun findBest(
        trackingType: ExerciseTrackingType,
        entries: List<RecordedSetEntry>,
    ): RecordedSetEntry? {
        val valid = entries.filter { isValidForTrackingType(trackingType, it) }
        if (valid.isEmpty()) return null
        var best = valid.first()
        for (i in 1 until valid.size) {
            val candidate = valid[i]
            if (compare(trackingType, candidate, best) > 0) {
                best = candidate
            }
        }
        return best
    }
}

class BiofitRepository(
    private val db: BiofitDatabase,
) {
    private val muscleGroupDao = db.muscleGroupDao()
    private val exerciseDao = db.exerciseDao()
    private val routineDao = db.routineDao()
    private val workoutDao = db.workoutDao()
    private val progressionLadderDao = db.progressionLadderDao()
    private val userPreferenceDao = db.userPreferenceDao()
    private val dietDao = db.dietDao()
    private val runDao = db.runDao()
    private val structuredWorkoutDao = db.structuredWorkoutDao()
    private val calendarDao = db.calendarDao()
    private val recoveryLogDao = db.recoveryLogDao()
    private val bodyMeasurementDao = db.bodyMeasurementDao()
    private val dailyStepDao = db.dailyStepDao()
    private val backupDao = db.backupDao()

    companion object {
        private const val PREF_WEIGHT_UNIT = "weight_unit"
        private const val PREF_TIMER_SOUND_ENABLED = "timer_sound_enabled"
        private const val PREF_TIMER_VIBRATION_ENABLED = "timer_vibration_enabled"
        private const val PREF_THEME_MODE = "theme_mode"
        private const val PREF_THEME_PALETTE = "theme_palette"
        private const val PREF_DIET_GOAL_KCAL = "diet_goal_kcal"
        private const val PREF_DIET_GOAL_PROTEIN = "diet_goal_protein"
        private const val PREF_DIET_GOAL_CARBS = "diet_goal_carbs"
        private const val PREF_DIET_GOAL_FAT = "diet_goal_fat"
        private const val PREF_DAILY_STEP_GOAL = "daily_step_goal"
        private const val PREF_STEPS_DATE = "steps_date"
        private const val PREF_STEPS_BASELINE_SENSOR = "steps_baseline_sensor"
        private const val PREF_STEPS_ACCUMULATED_REBOOT = "steps_accumulated_reboot"
        private const val PREF_STEPS_TODAY_SAVED = "steps_today_saved"
        private const val PREF_MODULE_DIET_ENABLED = "module_diet_enabled"
        private const val PREF_MODULE_RUNNING_ENABLED = "module_running_enabled"
        private const val PREF_MODULE_CALENDAR_ENABLED = "module_calendar_enabled"
        private const val PREF_DASHBOARD_SHOW_STREAK = "dashboard_show_streak"
        private const val PREF_DASHBOARD_SHOW_WEEKLY = "dashboard_show_weekly"
        private const val PREF_DASHBOARD_SHOW_HISTORY = "dashboard_show_history"
        private const val PREF_KEEP_SCREEN_ON_WORKOUT = "keep_screen_on_workout"
        private const val PREF_AUTO_BACKUP_FOLDER_URI = "auto_backup_folder_uri"
        private const val PREF_LAST_AUTO_BACKUP_AT = "last_auto_backup_at"
        private const val PREF_LAST_AUTO_BACKUP_ERROR = "last_auto_backup_error"
        private const val PREF_EXERCISE_CATEGORY_RECLASSIFICATION_V1 = "exercise_category_reclassification_v1_done"

        const val DEFAULT_DAILY_STEP_GOAL = 8000
        private const val PREF_SWIM_CSS_PACE_SEC = "swim_css_pace_sec_100m"
        private const val PREF_SWIM_CSS_400_SEC = "swim_css_400m_sec"
        private const val PREF_SWIM_CSS_200_SEC = "swim_css_200m_sec"
        private const val PREF_SWIM_CSS_RECORDED_AT = "swim_css_recorded_at"
    }

    // --- Preferências (kg / lb, alertas do cronômetro e tema) ---

    fun observeThemeMode(): Flow<AppThemeMode> =
        userPreferenceDao.observeValue(PREF_THEME_MODE).map { AppThemeMode.fromName(it) }

    suspend fun setThemeMode(mode: AppThemeMode) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_THEME_MODE, mode.name))
    }

    fun observeThemePalette(): Flow<BiofitThemePalette> =
        userPreferenceDao.observeValue(PREF_THEME_PALETTE).map { BiofitThemePalette.fromName(it) }

    suspend fun setThemePalette(palette: BiofitThemePalette) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_THEME_PALETTE, palette.name))
    }

    fun observeWeightUnit(): Flow<WeightUnit> =
        userPreferenceDao.observeValue(PREF_WEIGHT_UNIT).map { WeightUnit.fromName(it) }

    suspend fun getWeightUnitOnce(): WeightUnit =
        WeightUnit.fromName(userPreferenceDao.getValue(PREF_WEIGHT_UNIT))

    suspend fun setWeightUnit(unit: WeightUnit) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_WEIGHT_UNIT, unit.name))
    }

    fun observeTimerSoundEnabled(): Flow<Boolean> =
        userPreferenceDao.observeValue(PREF_TIMER_SOUND_ENABLED).map { it?.toBooleanStrictOrNull() ?: true }

    suspend fun setTimerSoundEnabled(enabled: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_TIMER_SOUND_ENABLED, enabled.toString()))
    }

    fun observeTimerVibrationEnabled(): Flow<Boolean> =
        userPreferenceDao.observeValue(PREF_TIMER_VIBRATION_ENABLED).map { it?.toBooleanStrictOrNull() ?: true }

    suspend fun setTimerVibrationEnabled(enabled: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_TIMER_VIBRATION_ENABLED, enabled.toString()))
    }

    // --- Observação de dados ---

    fun observeMuscleGroups(): Flow<List<MuscleGroupEntity>> = muscleGroupDao.observeAll()

    fun observeActiveExercises(): Flow<List<ExerciseWithMuscle>> = exerciseDao.observeActiveExercises()

    fun observeActiveRoutines(): Flow<List<RoutineSummary>> = routineDao.observeActiveRoutines()

    fun observeRoutineExercises(routineId: Long): Flow<List<RoutineExerciseDetail>> =
        routineDao.observeRoutineExercises(routineId)

    fun observeRoutineSets(routineId: Long): Flow<List<RoutineSetEntity>> =
        routineDao.observeRoutineSetsForRoutine(routineId)

    suspend fun getLastRecordedSetsByExerciseIds(
        exerciseIds: List<Long>,
    ): Map<Long, List<PreviousSetSummary>> {
        val result = mutableMapOf<Long, List<PreviousSetSummary>>()
        exerciseIds.distinct().forEach { exId ->
            val all = workoutDao.getHistoricalCompletedSetsForExercise(
                exerciseId = exId,
                exerciseName = "",
                currentSessionId = -1L,
            )
            if (all.isNotEmpty()) {
                val lastSessionId = all.first().sessionId
                result[exId] = all.filter { it.sessionId == lastSessionId }
            }
        }
        return result
    }

    fun observeProgressionLadders(): Flow<List<ProgressionLadderSummary>> =
        progressionLadderDao.observeLadders()

    fun observeProgressionSteps(ladderId: Long): Flow<List<ProgressionStepDetail>> =
        progressionLadderDao.observeSteps(ladderId)

    fun observeActiveSession(): Flow<WorkoutSessionEntity?> = workoutDao.observeActiveSession()

    fun observeSessionExercises(sessionId: Long): Flow<List<WorkoutExerciseEntity>> =
        workoutDao.observeSessionExercises(sessionId)

    fun observeSessionSets(sessionId: Long): Flow<List<WorkoutSetEntity>> =
        workoutDao.observeSessionSets(sessionId)

    fun observeSessionById(sessionId: Long): Flow<WorkoutSessionEntity?> =
        workoutDao.observeSessionById(sessionId)

    fun observeCompletedSessionsSummary(): Flow<List<CompletedSessionSummary>> =
        workoutDao.observeCompletedSessionsSummary()

    fun observeSwimmingRecords(): Flow<List<SwimmingRecordRow>> =
        workoutDao.observeSwimmingRecords()

    fun observeEvolutionMonthly(month: YearMonth): Flow<EvolutionMonthlySummary> {
        return combine(
            workoutDao.observeCompletedSessionsSummary(),
            workoutDao.observeFinishedWorkingSets(),
        ) { sessions, workingSets ->
            WorkoutAnalyticsCalculator.calculateEvolutionMonthly(
                targetMonth = month,
                completedSessions = sessions,
                finishedWorkingSets = workingSets,
            )
        }
    }

    fun observeMuscleVolumeLastDays(days: Int = 7): Flow<List<MuscleVolumeEntry>> {
        return workoutDao.observeFinishedWorkingSets().map { workingSets ->
            WorkoutAnalyticsCalculator.calculateMuscleVolumeLastDays(
                days = days,
                finishedWorkingSets = workingSets,
            )
        }
    }

    fun observeDashboardSummary(): Flow<DashboardSummary> {
        return workoutDao.observeCompletedSessionsSummary().map { sessions ->
            WorkoutAnalyticsCalculator.calculateDashboard(
                completedSessions = sessions,
            )
        }
    }

    fun observePersonalRecords(): Flow<List<PersonalRecordSummary>> {
        return workoutDao.observeCompletedSets().map { entries ->
            val grouped = entries.groupBy { entry ->
                entry.exerciseId?.let { "id:$it" } ?: "name:${entry.exerciseNameSnapshot.lowercase()}"
            }
            grouped.values.mapNotNull { group ->
                val latest = group.first()
                val type = latest.trackingTypeEnum
                val chronological = group.sortedWith(
                    compareBy<RecordedSetEntry> { it.effectiveTimestamp }.thenBy { it.setId }
                )
                val best = PersonalRecordEvaluator.findBest(type, chronological) ?: return@mapNotNull null
                PersonalRecordSummary(
                    sessionId = best.sessionId,
                    exerciseId = best.exerciseId,
                    exerciseName = best.exerciseNameSnapshot,
                    muscleGroupNamePt = ExerciseCategoryResolver.resolveMuscleGroupNamePt(
                        exerciseName = best.exerciseNameSnapshot,
                        currentMuscleGroupNamePt = best.muscleGroupNamePt ?: latest.muscleGroupNamePt,
                    ),
                    trackingType = type,
                    weightKg = best.weightKg,
                    assistanceKg = best.assistanceKg,
                    reps = best.reps,
                    durationSeconds = best.durationSeconds,
                    achievedAt = best.effectiveTimestamp,
                )
            }.sortedByDescending { it.achievedAt }
        }
    }

    suspend fun ensureSeeded(context: Context) {
        DatabaseSeeder.seedIfNeeded(context, db)
        reclassifyUncategorizedExercisesOnce()
    }

    /**
     * Rotina automática única executada ao atualizar/abrir o app (Etapa R1):
     * varre exercícios e vínculos de treino salvos com categoria "other"/"Outro"/"Outros" (ou vazia)
     * e reclassifica automaticamente usando a base local + dicionário PT/EN,
     * preservando 100% das cargas, repetições, datas, notas e IDs.
     */
    suspend fun reclassifyUncategorizedExercisesOnce(): Int {
        val alreadyDone = userPreferenceDao.getValue(PREF_EXERCISE_CATEGORY_RECLASSIFICATION_V1)
            ?.toBooleanStrictOrNull() == true
        if (alreadyDone) return 0

        val updatedCount = reclassifyUncategorizedExercisesAndHistory()
        userPreferenceDao.upsert(
            UserPreferenceEntity(PREF_EXERCISE_CATEGORY_RECLASSIFICATION_V1, "true")
        )
        return updatedCount
    }

    suspend fun reclassifyUncategorizedExercisesAndHistory(): Int = db.withTransaction {
        val existingMuscleGroups = muscleGroupDao.getAllOnce()
        val validMuscleIds = existingMuscleGroups.map { it.id }.toSet()
        if (validMuscleIds.isEmpty()) return@withTransaction 0

        val fallbackMuscleGroupId = existingMuscleGroups.firstOrNull {
            it.id == ExerciseCategoryResolver.OTHER_MUSCLE_GROUP_ID
        }?.id ?: existingMuscleGroups.first().id

        val allExercises = backupDao.getAllExercises().toMutableList()
        val knownCatalog = allExercises.filter {
            !ExerciseCategoryResolver.needsResolution(it.primaryMuscleGroupId, validMuscleIds)
        }.toMutableList()

        var updatedCount = 0
        for (idx in allExercises.indices) {
            val ex = allExercises[idx]
            if (!ExerciseCategoryResolver.needsResolution(ex.primaryMuscleGroupId, validMuscleIds)) {
                continue
            }
            val resolvedId = ExerciseCategoryResolver.resolveMuscleGroupId(
                exerciseName = ex.namePt,
                alternateName = ex.nameEn,
                currentMuscleGroupId = ex.primaryMuscleGroupId,
                existingExercises = knownCatalog,
                validMuscleGroupIds = validMuscleIds,
                fallbackMuscleGroupId = fallbackMuscleGroupId,
            )
            if (resolvedId != ex.primaryMuscleGroupId && resolvedId in validMuscleIds) {
                exerciseDao.updatePrimaryMuscleGroup(ex.id, resolvedId)
                val updated = ex.copy(primaryMuscleGroupId = resolvedId)
                allExercises[idx] = updated
                knownCatalog.add(updated)
                updatedCount++
            }
        }

        // Re-vincula workout_exercises sem exerciseId quando houver exercício correspondente no catálogo,
        // preservando 100% das séries, cargas, repetições, datas, notas e IDs existentes.
        val unlinkedWorkoutExercises = workoutDao.getUnlinkedWorkoutExercisesOnce()
        if (unlinkedWorkoutExercises.isNotEmpty()) {
            val byNormalizedName = mutableMapOf<String, ExerciseEntity>()
            allExercises.forEach { ex ->
                val ptNorm = ExerciseCategoryResolver.normalizeText(ex.namePt)
                val enNorm = ExerciseCategoryResolver.normalizeText(ex.nameEn)
                if (ptNorm.isNotEmpty() && ptNorm !in byNormalizedName) byNormalizedName[ptNorm] = ex
                if (enNorm.isNotEmpty() && enNorm !in byNormalizedName) byNormalizedName[enNorm] = ex
            }
            unlinkedWorkoutExercises.forEach { we ->
                val snapNorm = ExerciseCategoryResolver.normalizeText(we.exerciseNameSnapshot)
                val matched = byNormalizedName[snapNorm]
                if (matched != null && matched.id > 0L) {
                    workoutDao.updateWorkoutExerciseLink(we.id, matched.id)
                    updatedCount++
                }
            }
        }

        updatedCount
    }

    // --- Treino de hoje (Sessão ativa com salvamento automático) ---

    suspend fun startSessionFromRoutine(routineId: Long): Long? = db.withTransaction {
        val routine = routineDao.getRoutineById(routineId) ?: return@withTransaction null
        val routineItems = routineDao.getRoutineExercisesOnce(routineId)
        val plannedSetsByItem = routineDao.getRoutineSetsForRoutineOnce(routineId)
            .groupBy { it.routineExerciseId }
        val sessionId = workoutDao.insertSession(
            WorkoutSessionEntity(
                routineId = routine.id,
                routineNameSnapshot = routine.name,
                startedAt = System.currentTimeMillis(),
                finishedAt = null,
            )
        )
        routineItems.forEachIndexed { idx, item ->
            val ex = exerciseDao.getById(item.exerciseId) ?: return@forEachIndexed
            val workoutExerciseId = workoutDao.insertWorkoutExercise(
                WorkoutExerciseEntity(
                    sessionId = sessionId,
                    exerciseId = ex.id,
                    exerciseNameSnapshot = ex.namePt,
                    trackingTypeSnapshot = ex.trackingType,
                    position = idx,
                    restSeconds = item.restSeconds,
                    targetRepsMin = item.targetRepsMin,
                    targetRepsMax = item.targetRepsMax,
                    targetDurationSeconds = item.targetDurationSeconds,
                    hadPain = false,
                    notes = item.notes,
                )
            )
            val plannedSets = plannedSetsByItem[item.id].orEmpty().sortedBy { it.setIndex }
            val initialSets = if (plannedSets.isNotEmpty()) {
                plannedSets.mapIndexed { setIdx, planned ->
                    val type = planned.setTypeEnum
                    WorkoutSetEntity(
                        workoutExerciseId = workoutExerciseId,
                        setNumber = setIdx + 1,
                        weightKg = planned.targetWeightKg,
                        assistanceKg = planned.targetAssistanceKg,
                        reps = planned.targetReps,
                        durationSeconds = planned.targetDurationSeconds,
                        isWarmup = type == RoutineSetType.WARMUP,
                        isDropSet = type == RoutineSetType.DROP,
                        isCompleted = false,
                    )
                }
            } else {
                val setsCount = item.targetSets.coerceIn(1, 20)
                (1..setsCount).map { setNum ->
                    WorkoutSetEntity(
                        workoutExerciseId = workoutExerciseId,
                        setNumber = setNum,
                        reps = if (item.targetDurationSeconds == null) item.targetRepsMin else null,
                        durationSeconds = item.targetDurationSeconds,
                        isCompleted = false,
                    )
                }
            }
            workoutDao.insertSets(initialSets)
        }
        sessionId
    }

    suspend fun startFreeWorkout(name: String = "Treino livre"): Long {
        return workoutDao.insertSession(
            WorkoutSessionEntity(
                routineId = null,
                routineNameSnapshot = name.trim().ifBlank { "Treino livre" },
                startedAt = System.currentTimeMillis(),
                finishedAt = null,
            )
        )
    }

    suspend fun getLastSessionSetsForExercise(
        exerciseId: Long?,
        exerciseName: String,
        currentSessionId: Long,
    ): List<PreviousSetSummary> {
        val all = workoutDao.getHistoricalCompletedSetsForExercise(
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            currentSessionId = currentSessionId,
        )
        if (all.isEmpty()) return emptyList()
        val lastSessionId = all.first().sessionId
        return all.filter { it.sessionId == lastSessionId }
    }

    suspend fun addSetToWorkoutExercise(workoutExerciseId: Long): Long = db.withTransaction {
        val existing = workoutDao.getSetsForWorkoutExerciseOnce(workoutExerciseId)
        val last = existing.lastOrNull()
        val nextNum = (last?.setNumber ?: 0) + 1
        workoutDao.insertSet(
            WorkoutSetEntity(
                workoutExerciseId = workoutExerciseId,
                setNumber = nextNum,
                weightKg = last?.weightKg,
                assistanceKg = last?.assistanceKg,
                reps = last?.reps,
                durationSeconds = last?.durationSeconds,
                isWarmup = false,
                isDropSet = false,
                isCompleted = false,
                recordedAt = 0L,
            )
        )
    }

    suspend fun updateWorkoutSetValues(
        setId: Long,
        weightKg: Double?,
        assistanceKg: Double?,
        reps: Int?,
        durationSeconds: Int?,
    ) {
        val existing = workoutDao.getSetById(setId) ?: return
        workoutDao.updateSet(
            existing.copy(
                weightKg = weightKg,
                assistanceKg = assistanceKg,
                reps = reps,
                durationSeconds = durationSeconds,
            )
        )
    }

    suspend fun updateWorkoutSetFlags(
        setId: Long,
        isWarmup: Boolean,
        isDropSet: Boolean,
    ) {
        val existing = workoutDao.getSetById(setId) ?: return
        workoutDao.updateSet(
            existing.copy(
                isWarmup = isWarmup,
                isDropSet = if (isWarmup) false else isDropSet,
            )
        )
    }

    /**
     * Marca ou desmarca uma série como concluída e persiste imediatamente.
     * Se concluída (e não for aquecimento) e superar a melhor marca anterior,
     * retorna [PersonalRecordHit] para exibir o aviso "Novo recorde!".
     */
    suspend fun setWorkoutSetCompleted(
        setId: Long,
        completed: Boolean,
        weightKg: Double?,
        assistanceKg: Double?,
        reps: Int?,
        durationSeconds: Int?,
        displayUnit: WeightUnit,
    ): PersonalRecordHit? = db.withTransaction {
        val existing = workoutDao.getSetById(setId) ?: return@withTransaction null
        val workoutEx = workoutDao.getWorkoutExerciseById(existing.workoutExerciseId)
            ?: return@withTransaction null
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            weightKg = weightKg,
            assistanceKg = assistanceKg,
            reps = reps,
            durationSeconds = durationSeconds,
            isCompleted = completed,
            recordedAt = if (completed) now else 0L,
        )
        workoutDao.updateSet(updated)

        if (!completed || updated.isWarmup) return@withTransaction null

        val trackingType = ExerciseTrackingType.fromName(workoutEx.trackingTypeSnapshot)
        val candidate = RecordedSetEntry(
            setId = updated.id,
            exerciseId = workoutEx.exerciseId,
            exerciseNameSnapshot = workoutEx.exerciseNameSnapshot,
            trackingTypeSnapshot = workoutEx.trackingTypeSnapshot,
            weightKg = updated.weightKg,
            assistanceKg = updated.assistanceKg,
            reps = updated.reps,
            durationSeconds = updated.durationSeconds,
            isWarmup = false,
            recordedAt = now,
            sessionStartedAt = now,
        )
        if (!PersonalRecordEvaluator.isValidForTrackingType(trackingType, candidate)) {
            return@withTransaction null
        }

        val previousEntries = workoutDao.getCompletedSetsForExerciseExcluding(
            exerciseId = workoutEx.exerciseId,
            exerciseName = workoutEx.exerciseNameSnapshot,
            excludeSetId = updated.id,
        )
        val previousBest = PersonalRecordEvaluator.findBest(trackingType, previousEntries)
        val beatRecord = previousBest == null ||
            PersonalRecordEvaluator.compare(trackingType, candidate, previousBest) > 0

        if (beatRecord) {
            PersonalRecordHit(
                exerciseName = workoutEx.exerciseNameSnapshot,
                formattedMetric = formatSetMetric(
                    trackingType = trackingType,
                    weightKg = updated.weightKg,
                    assistanceKg = updated.assistanceKg,
                    reps = updated.reps,
                    durationSeconds = updated.durationSeconds,
                    unit = displayUnit,
                ),
                trackingType = trackingType,
            )
        } else {
            null
        }
    }

    suspend fun deleteWorkoutSet(workoutExerciseId: Long, setId: Long) = db.withTransaction {
        workoutDao.deleteSetById(setId)
        val remaining = workoutDao.getSetsForWorkoutExerciseOnce(workoutExerciseId)
        remaining.forEachIndexed { idx, s ->
            val expectedNum = idx + 1
            if (s.setNumber != expectedNum) {
                workoutDao.updateSet(s.copy(setNumber = expectedNum))
            }
        }
    }

    suspend fun updateWorkoutExerciseNotes(workoutExerciseId: Long, notes: String) {
        val existing = workoutDao.getWorkoutExerciseById(workoutExerciseId) ?: return
        workoutDao.updateWorkoutExercise(existing.copy(notes = notes))
    }

    suspend fun updateWorkoutExerciseRest(workoutExerciseId: Long, restSeconds: Int) {
        val existing = workoutDao.getWorkoutExerciseById(workoutExerciseId) ?: return
        workoutDao.updateWorkoutExercise(existing.copy(restSeconds = restSeconds.coerceIn(0, 600)))
    }

    suspend fun updateWorkoutExercisePain(workoutExerciseId: Long, hadPain: Boolean) {
        val existing = workoutDao.getWorkoutExerciseById(workoutExerciseId) ?: return
        workoutDao.updateWorkoutExercise(existing.copy(hadPain = hadPain))
    }

    suspend fun updateWorkoutSetFailure(setId: Long, reachedFailure: Boolean) {
        val existing = workoutDao.getSetById(setId) ?: return
        workoutDao.updateSet(existing.copy(reachedFailure = reachedFailure))
    }

    suspend fun getExerciseMinIncrementKg(exerciseId: Long?): Double? {
        if (exerciseId == null) return null
        return exerciseDao.getById(exerciseId)?.minIncrementKg
    }

    suspend fun updateExerciseMinIncrement(exerciseId: Long, minIncrementKg: Double?) {
        val sanitized = minIncrementKg?.takeIf { it > 0.0 }
        exerciseDao.updateMinIncrementKg(exerciseId, sanitized)
    }

    suspend fun evaluateProgressionForWorkoutExercise(
        workoutExercise: WorkoutExerciseEntity,
        displayUnit: WeightUnit,
    ): ProgressionSuggestion {
        val trackingType = ExerciseTrackingType.fromName(workoutExercise.trackingTypeSnapshot)
        val exercise = workoutExercise.exerciseId?.let { exerciseDao.getById(it) }

        val historyRows = workoutDao.getCompletedHistorySetsForProgression(
            exerciseId = workoutExercise.exerciseId,
            exerciseName = workoutExercise.exerciseNameSnapshot,
            currentSessionId = workoutExercise.sessionId,
        )

        val sessions = historyRows
            .groupBy { it.sessionId }
            .map { (sessId, rows) ->
                val first = rows.first()
                HistoricalSessionInput(
                    sessionId = sessId,
                    startedAt = first.sessionStartedAt,
                    hadPain = rows.any { it.hadPain },
                    sets = rows.map { row ->
                        HistoricalSetInput(
                            weightKg = row.weightKg,
                            assistanceKg = row.assistanceKg,
                            reps = row.reps,
                            durationSeconds = row.durationSeconds,
                            isWarmup = row.isWarmup,
                            reachedFailure = row.reachedFailure,
                        )
                    },
                )
            }

        val nextStepInfo = workoutExercise.exerciseId?.let { exId ->
            val currentStep = progressionLadderDao.findStepByExerciseId(exId)
            if (currentStep != null) {
                progressionLadderDao.findNextStep(currentStep.ladderId, currentStep.stepOrder)?.let { next ->
                    NextLadderStepInfo(
                        stepId = next.id,
                        title = next.title,
                        exerciseId = next.exerciseId,
                        targetHint = next.targetHint,
                    )
                }
            } else {
                null
            }
        }

        return ProgressionSuggestionEngine.evaluate(
            input = ProgressionEvaluationInput(
                trackingType = trackingType,
                targetRepsMin = workoutExercise.targetRepsMin,
                targetRepsMax = workoutExercise.targetRepsMax,
                targetDurationSeconds = workoutExercise.targetDurationSeconds,
                minIncrementKg = exercise?.minIncrementKg,
                currentExerciseHadPain = workoutExercise.hadPain,
                recentCompletedSessions = sessions,
                nextLadderStep = nextStepInfo,
            ),
            displayUnit = displayUnit,
        )
    }

    /**
     * Aplica opcionalmente a sugestão aceita pelo usuário apenas nas séries pendentes
     * (não concluídas e não aquecimento) do treino atual. Nunca altera histórico nem rotinas sozinho.
     */
    suspend fun applyProgressionSuggestion(
        workoutExercise: WorkoutExerciseEntity,
        suggestion: ProgressionSuggestion,
    ) = db.withTransaction {
        when (suggestion.type) {
            ProgressionSuggestionType.INCREASE_LOAD -> {
                val targetWeight = suggestion.suggestedWeightKg ?: return@withTransaction
                val pendingSets = workoutDao.getSetsForWorkoutExerciseOnce(workoutExercise.id)
                    .filter { !it.isCompleted && !it.isWarmup }
                pendingSets.forEach { set ->
                    workoutDao.updateSet(
                        set.copy(
                            weightKg = targetWeight,
                            reps = suggestion.suggestedReps ?: set.reps,
                        )
                    )
                }
            }
            ProgressionSuggestionType.DECREASE_ASSISTANCE -> {
                val targetAssist = suggestion.suggestedAssistanceKg ?: return@withTransaction
                val pendingSets = workoutDao.getSetsForWorkoutExerciseOnce(workoutExercise.id)
                    .filter { !it.isCompleted && !it.isWarmup }
                pendingSets.forEach { set ->
                    workoutDao.updateSet(
                        set.copy(
                            assistanceKg = targetAssist,
                            reps = suggestion.suggestedReps ?: set.reps,
                        )
                    )
                }
            }
            ProgressionSuggestionType.INCREASE_REPS -> {
                val targetReps = suggestion.suggestedReps ?: return@withTransaction
                val pendingSets = workoutDao.getSetsForWorkoutExerciseOnce(workoutExercise.id)
                    .filter { !it.isCompleted && !it.isWarmup }
                pendingSets.forEach { set ->
                    workoutDao.updateSet(set.copy(reps = targetReps))
                }
            }
            ProgressionSuggestionType.INCREASE_TIME -> {
                val targetSec = suggestion.suggestedDurationSeconds ?: return@withTransaction
                val pendingSets = workoutDao.getSetsForWorkoutExerciseOnce(workoutExercise.id)
                    .filter { !it.isCompleted && !it.isWarmup }
                pendingSets.forEach { set ->
                    workoutDao.updateSet(set.copy(durationSeconds = targetSec))
                }
            }
            ProgressionSuggestionType.NEXT_LADDER_STEP -> {
                val nextExId = suggestion.nextLadderStep?.exerciseId ?: return@withTransaction
                val newEx = exerciseDao.getById(nextExId) ?: return@withTransaction
                workoutDao.updateWorkoutExercise(
                    workoutExercise.copy(
                        exerciseId = newEx.id,
                        exerciseNameSnapshot = newEx.namePt,
                        trackingTypeSnapshot = newEx.trackingType,
                    )
                )
            }
            else -> Unit
        }
    }

    suspend fun addExerciseToActiveSession(
        sessionId: Long,
        exerciseId: Long,
        scope: WorkoutChangeScope = WorkoutChangeScope.ONLY_TODAY,
    ) = db.withTransaction {
        val ex = exerciseDao.getById(exerciseId) ?: return@withTransaction
        val nextPos = workoutDao.getNextExercisePosition(sessionId)
        val workoutExerciseId = workoutDao.insertWorkoutExercise(
            WorkoutExerciseEntity(
                sessionId = sessionId,
                exerciseId = ex.id,
                exerciseNameSnapshot = ex.namePt,
                trackingTypeSnapshot = ex.trackingType,
                position = nextPos,
                restSeconds = 90,
                notes = "",
            )
        )
        workoutDao.insertSets(
            (1..3).map { num ->
                WorkoutSetEntity(
                    workoutExerciseId = workoutExerciseId,
                    setNumber = num,
                    isCompleted = false,
                )
            }
        )
        syncActiveSessionToRoutineIfNeeded(sessionId, scope)
    }

    suspend fun replaceExerciseInActiveSession(
        sessionId: Long,
        workoutExerciseId: Long,
        newExerciseId: Long,
        scope: WorkoutChangeScope = WorkoutChangeScope.ONLY_TODAY,
    ) = db.withTransaction {
        val existing = workoutDao.getWorkoutExerciseById(workoutExerciseId) ?: return@withTransaction
        val newEx = exerciseDao.getById(newExerciseId) ?: return@withTransaction
        workoutDao.updateWorkoutExercise(
            existing.copy(
                exerciseId = newEx.id,
                exerciseNameSnapshot = newEx.namePt,
                trackingTypeSnapshot = newEx.trackingType,
            )
        )
        syncActiveSessionToRoutineIfNeeded(sessionId, scope)
    }

    suspend fun moveWorkoutExercise(
        sessionId: Long,
        workoutExerciseId: Long,
        moveUp: Boolean,
        scope: WorkoutChangeScope = WorkoutChangeScope.ONLY_TODAY,
    ) = db.withTransaction {
        val list = workoutDao.getSessionExercisesOnce(sessionId).toMutableList()
        val index = list.indexOfFirst { it.id == workoutExerciseId }
        if (index == -1) return@withTransaction
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in list.indices) return@withTransaction

        val moved = list.removeAt(index)
        list.add(targetIndex, moved)
        list.forEachIndexed { idx, item ->
            if (item.position != idx) {
                workoutDao.updateWorkoutExercise(item.copy(position = idx))
            }
        }
        syncActiveSessionToRoutineIfNeeded(sessionId, scope)
    }

    suspend fun removeWorkoutExercise(
        sessionId: Long,
        workoutExerciseId: Long,
        scope: WorkoutChangeScope = WorkoutChangeScope.ONLY_TODAY,
    ) = db.withTransaction {
        workoutDao.deleteWorkoutExerciseById(workoutExerciseId)
        val remaining = workoutDao.getSessionExercisesOnce(sessionId)
        remaining.forEachIndexed { idx, item ->
            if (item.position != idx) {
                workoutDao.updateWorkoutExercise(item.copy(position = idx))
            }
        }
        syncActiveSessionToRoutineIfNeeded(sessionId, scope)
    }

    suspend fun syncActiveSessionToRoutineIfNeeded(
        sessionId: Long,
        scope: WorkoutChangeScope,
    ) {
        if (scope != WorkoutChangeScope.UPDATE_SAVED_ROUTINE) return
        val session = workoutDao.getSessionById(sessionId) ?: return
        val routineId = session.routineId ?: return
        val currentExercises = workoutDao.getSessionExercisesOnce(sessionId)
        val existingRoutineMap = routineDao.getRoutineExercisesOnce(routineId)
            .associateBy { it.exerciseId }

        routineDao.deleteAllExercisesForRoutine(routineId)

        currentExercises.forEachIndexed { idx, we ->
            val exId = we.exerciseId ?: return@forEachIndexed
            val prev = existingRoutineMap[exId]
            val sessionSets = workoutDao.getSetsForWorkoutExerciseOnce(we.id)
            val setsCount = sessionSets.size.coerceIn(1, 20)
            val newRoutineExId = routineDao.insertRoutineExercise(
                RoutineExerciseEntity(
                    id = 0,
                    routineId = routineId,
                    exerciseId = exId,
                    position = idx,
                    targetSets = setsCount,
                    targetRepsMin = prev?.targetRepsMin ?: we.targetRepsMin,
                    targetRepsMax = prev?.targetRepsMax ?: we.targetRepsMax,
                    targetDurationSeconds = prev?.targetDurationSeconds ?: we.targetDurationSeconds,
                    restSeconds = we.restSeconds,
                    notes = we.notes,
                )
            )
            val plannedSets = if (sessionSets.isNotEmpty()) {
                sessionSets.mapIndexed { setIdx, ws ->
                    val setType = when {
                        ws.isWarmup -> RoutineSetType.WARMUP.name
                        ws.isDropSet -> RoutineSetType.DROP.name
                        else -> RoutineSetType.NORMAL.name
                    }
                    RoutineSetEntity(
                        routineExerciseId = newRoutineExId,
                        setIndex = setIdx + 1,
                        setType = setType,
                        targetWeightKg = ws.weightKg,
                        targetReps = ws.reps,
                        targetDurationSeconds = ws.durationSeconds,
                        targetAssistanceKg = ws.assistanceKg,
                    )
                }
            } else {
                (1..setsCount).map { setNum ->
                    RoutineSetEntity(
                        routineExerciseId = newRoutineExId,
                        setIndex = setNum,
                        setType = RoutineSetType.NORMAL.name,
                        targetReps = if (we.targetDurationSeconds == null) we.targetRepsMin else null,
                        targetDurationSeconds = we.targetDurationSeconds,
                    )
                }
            }
            routineDao.insertRoutineSets(plannedSets)
        }
        routineDao.touchRoutine(routineId)
    }

    suspend fun finishSession(
        sessionId: Long,
        notes: String = "",
        routineUpdateScope: WorkoutChangeScope = WorkoutChangeScope.ONLY_TODAY,
    ) = db.withTransaction {
        val session = workoutDao.getSessionById(sessionId) ?: return@withTransaction
        if (routineUpdateScope == WorkoutChangeScope.UPDATE_SAVED_ROUTINE) {
            syncActiveSessionToRoutineIfNeeded(sessionId, routineUpdateScope)
        }
        workoutDao.deleteIncompleteSetsForSession(sessionId)
        workoutDao.updateSession(
            session.copy(
                finishedAt = System.currentTimeMillis(),
                notes = notes.trim(),
            )
        )
    }

    suspend fun discardSession(sessionId: Long) {
        workoutDao.deleteSessionById(sessionId)
    }

    // --- Edição de histórico de treinos concluídos (recalcula volume, streak e recordes via Flow) ---

    suspend fun updateSessionMetadata(
        sessionId: Long,
        routineName: String,
        notes: String,
    ) {
        val session = workoutDao.getSessionById(sessionId) ?: return
        val cleanName = routineName.trim().ifBlank { session.routineNameSnapshot }
        workoutDao.updateSession(
            session.copy(
                routineNameSnapshot = cleanName,
                notes = notes.trim(),
            )
        )
    }

    /**
     * Altera a data (ano/mês/dia) de um treino concluído preservando o horário original e a duração,
     * e sincroniza o recordedAt de todas as séries da sessão para que o recálculo de volume mensal,
     * semana, sequência semanal e datas de recordes reflita imediatamente a nova data.
     */
    suspend fun updateSessionDate(
        sessionId: Long,
        newDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ) = db.withTransaction {
        val session = workoutDao.getSessionById(sessionId) ?: return@withTransaction
        val oldStartZoned = Instant.ofEpochMilli(session.startedAt).atZone(zone)
        val newStartZoned = newDate.atTime(oldStartZoned.toLocalTime()).atZone(zone)
        val newStartedAt = newStartZoned.toInstant().toEpochMilli()
        val deltaMillis = newStartedAt - session.startedAt

        val newFinishedAt = session.finishedAt?.let { oldFinished ->
            val duration = (oldFinished - session.startedAt).coerceAtLeast(0L)
            newStartedAt + duration
        }

        workoutDao.updateSession(
            session.copy(
                startedAt = newStartedAt,
                finishedAt = newFinishedAt,
            )
        )

        val sessionSets = workoutDao.getSetsForSessionOnce(sessionId)
        sessionSets.forEach { set ->
            val updatedRecordedAt = if (set.recordedAt > 0L) {
                (set.recordedAt + deltaMillis).coerceAtLeast(1L)
            } else if (set.isCompleted) {
                newStartedAt
            } else {
                0L
            }
            if (updatedRecordedAt != set.recordedAt) {
                workoutDao.updateSet(set.copy(recordedAt = updatedRecordedAt))
            }
        }
    }

    suspend fun addCompletedSetToHistoryExercise(workoutExerciseId: Long): Long = db.withTransaction {
        val workoutEx = workoutDao.getWorkoutExerciseById(workoutExerciseId)
            ?: return@withTransaction -1L
        val session = workoutDao.getSessionById(workoutEx.sessionId)
        val existing = workoutDao.getSetsForWorkoutExerciseOnce(workoutExerciseId)
        val last = existing.lastOrNull()
        val nextNum = (last?.setNumber ?: 0) + 1
        workoutDao.insertSet(
            WorkoutSetEntity(
                workoutExerciseId = workoutExerciseId,
                setNumber = nextNum,
                weightKg = last?.weightKg,
                assistanceKg = last?.assistanceKg,
                reps = last?.reps,
                durationSeconds = last?.durationSeconds,
                isWarmup = false,
                isDropSet = false,
                isCompleted = true,
                recordedAt = session?.startedAt ?: System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteCompletedSession(sessionId: Long) {
        workoutDao.deleteSessionById(sessionId)
    }

    // --- Registro rápido (calistenia / validação de tipos de registro e recordes) ---

    suspend fun logQuickSet(
        exerciseId: Long?,
        exerciseName: String,
        trackingType: ExerciseTrackingType,
        weightKg: Double? = null,
        assistanceKg: Double? = null,
        reps: Int? = null,
        durationSeconds: Int? = null,
        notes: String = "",
    ): QuickSetLogResult = db.withTransaction {
        val now = System.currentTimeMillis()
        val unit = getWeightUnitOnce()
        val previousSets = workoutDao.getCompletedSetsForExerciseExcluding(exerciseId, exerciseName)
        val previousBest = PersonalRecordEvaluator.findBest(trackingType, previousSets)

        val sessionId = workoutDao.insertSession(
            WorkoutSessionEntity(
                routineId = null,
                routineNameSnapshot = "Registro rápido • $exerciseName",
                startedAt = now,
                finishedAt = now,
                notes = notes.trim(),
            )
        )
        val workoutExerciseId = workoutDao.insertWorkoutExercise(
            WorkoutExerciseEntity(
                sessionId = sessionId,
                exerciseId = exerciseId,
                exerciseNameSnapshot = exerciseName,
                trackingTypeSnapshot = trackingType.name,
                position = 0,
                notes = notes.trim(),
            )
        )
        val setId = workoutDao.insertSet(
            WorkoutSetEntity(
                workoutExerciseId = workoutExerciseId,
                setNumber = 1,
                weightKg = weightKg,
                assistanceKg = assistanceKg,
                reps = reps,
                durationSeconds = durationSeconds,
                isWarmup = false,
                isDropSet = false,
                isCompleted = true,
                recordedAt = now,
            )
        )

        val newEntry = RecordedSetEntry(
            setId = setId,
            exerciseId = exerciseId,
            exerciseNameSnapshot = exerciseName,
            trackingTypeSnapshot = trackingType.name,
            weightKg = weightKg,
            assistanceKg = assistanceKg,
            reps = reps,
            durationSeconds = durationSeconds,
            isWarmup = false,
            recordedAt = now,
            sessionStartedAt = now,
        )

        val isNewPr = PersonalRecordEvaluator.isValidForTrackingType(trackingType, newEntry) &&
            (previousBest == null || PersonalRecordEvaluator.compare(trackingType, newEntry, previousBest) > 0)

        QuickSetLogResult(
            isNewRecord = isNewPr,
            formattedMetric = formatSetMetric(trackingType, weightKg, assistanceKg, reps, durationSeconds, unit),
            previousBestFormatted = previousBest?.let {
                formatSetMetric(
                    trackingType = trackingType,
                    weightKg = it.weightKg,
                    assistanceKg = it.assistanceKg,
                    reps = it.reps,
                    durationSeconds = it.durationSeconds,
                    unit = unit,
                )
            },
        )
    }

    /**
     * Registro rápido aquático (distância em metros e/ou tempo em segundos), sem carga.
     * Salva na tabela padrão de histórico (workout_sessions/exercises/sets) e atualiza recordes automaticamente.
     */
    suspend fun logQuickSwim(
        exerciseId: Long?,
        exerciseName: String,
        distanceMeters: Int?,
        durationSeconds: Int?,
        notes: String = "",
    ): QuickSetLogResult {
        val cleanDistance = distanceMeters?.takeIf { it > 0 }
        val cleanDuration = durationSeconds?.takeIf { it > 0 }
        val composedNotes = buildString {
            if (cleanDistance != null) append("${cleanDistance}m")
            if (notes.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(notes.trim())
            }
        }
        val baseResult = logQuickSet(
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            trackingType = ExerciseTrackingType.TIME_SECONDS,
            weightKg = null,
            assistanceKg = null,
            reps = cleanDistance,
            durationSeconds = cleanDuration,
            notes = composedNotes,
        )
        val formattedSwim = buildString {
            if (cleanDistance != null) append("${cleanDistance} m")
            if (cleanDuration != null) {
                if (isNotEmpty()) append(" • ")
                append(
                    formatSetMetric(
                        trackingType = ExerciseTrackingType.TIME_SECONDS,
                        weightKg = null,
                        assistanceKg = null,
                        reps = null,
                        durationSeconds = cleanDuration,
                    )
                )
            }
        }.ifBlank { baseResult.formattedMetric }
        return baseResult.copy(formattedMetric = formattedSwim)
    }

    // --- Escadas de Progressão (Calistenia) ---

    suspend fun createProgressionLadder(
        name: String,
        description: String,
        primaryMuscleGroupId: String,
        defaultTrackingType: ExerciseTrackingType,
    ): Long {
        val now = System.currentTimeMillis()
        return progressionLadderDao.insertLadder(
            ProgressionLadderEntity(
                externalKey = null,
                name = name.trim(),
                description = description.trim(),
                primaryMuscleGroupId = primaryMuscleGroupId,
                defaultTrackingType = defaultTrackingType.name,
                isCustom = true,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun updateProgressionLadder(
        ladderId: Long,
        name: String,
        description: String,
        primaryMuscleGroupId: String,
        defaultTrackingType: ExerciseTrackingType,
    ) {
        val existing = progressionLadderDao.getLadderById(ladderId) ?: return
        progressionLadderDao.updateLadder(
            existing.copy(
                name = name.trim(),
                description = description.trim(),
                primaryMuscleGroupId = primaryMuscleGroupId,
                defaultTrackingType = defaultTrackingType.name,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteProgressionLadder(ladderId: Long) {
        progressionLadderDao.deleteLadderById(ladderId)
    }

    suspend fun addProgressionStep(
        ladderId: Long,
        title: String,
        targetHint: String,
        trackingType: ExerciseTrackingType,
        exerciseId: Long?,
        notes: String = "",
    ): Long = db.withTransaction {
        val nextOrder = progressionLadderDao.getNextStepOrder(ladderId)
        val id = progressionLadderDao.insertStep(
            ProgressionStepEntity(
                ladderId = ladderId,
                stepOrder = nextOrder,
                title = title.trim(),
                targetHint = targetHint.trim(),
                trackingType = trackingType.name,
                exerciseId = exerciseId,
                isCompleted = false,
                notes = notes.trim(),
            )
        )
        progressionLadderDao.touchLadder(ladderId)
        id
    }

    suspend fun updateProgressionStep(
        stepId: Long,
        title: String,
        targetHint: String,
        trackingType: ExerciseTrackingType,
        exerciseId: Long?,
        notes: String,
    ) = db.withTransaction {
        val existing = progressionLadderDao.getStepById(stepId) ?: return@withTransaction
        progressionLadderDao.updateStep(
            existing.copy(
                title = title.trim(),
                targetHint = targetHint.trim(),
                trackingType = trackingType.name,
                exerciseId = exerciseId,
                notes = notes.trim(),
            )
        )
        progressionLadderDao.touchLadder(existing.ladderId)
    }

    suspend fun toggleProgressionStepCompleted(stepId: Long) = db.withTransaction {
        val existing = progressionLadderDao.getStepById(stepId) ?: return@withTransaction
        progressionLadderDao.updateStep(existing.copy(isCompleted = !existing.isCompleted))
        progressionLadderDao.touchLadder(existing.ladderId)
    }

    suspend fun moveProgressionStep(ladderId: Long, stepId: Long, moveUp: Boolean) = db.withTransaction {
        val list = progressionLadderDao.getStepsOnce(ladderId).toMutableList()
        val index = list.indexOfFirst { it.id == stepId }
        if (index == -1) return@withTransaction
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in list.indices) return@withTransaction

        val moved = list.removeAt(index)
        list.add(targetIndex, moved)
        list.forEachIndexed { idx, step ->
            if (step.stepOrder != idx) {
                progressionLadderDao.updateStep(step.copy(stepOrder = idx))
            }
        }
        progressionLadderDao.touchLadder(ladderId)
    }

    suspend fun deleteProgressionStep(ladderId: Long, stepId: Long) = db.withTransaction {
        progressionLadderDao.deleteStepById(stepId)
        val remaining = progressionLadderDao.getStepsOnce(ladderId)
        remaining.forEachIndexed { idx, step ->
            if (step.stepOrder != idx) {
                progressionLadderDao.updateStep(step.copy(stepOrder = idx))
            }
        }
        progressionLadderDao.touchLadder(ladderId)
    }

    // --- Rotinas ---

    suspend fun createRoutine(name: String, notes: String = ""): Long {
        val now = System.currentTimeMillis()
        return routineDao.insertRoutine(
            RoutineEntity(
                name = name.trim(),
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun updateRoutine(routineId: Long, name: String, notes: String) {
        val existing = routineDao.getRoutineById(routineId) ?: return
        routineDao.updateRoutine(
            existing.copy(
                name = name.trim(),
                notes = notes.trim(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun duplicateRoutine(routineId: Long): Long? = db.withTransaction {
        val original = routineDao.getRoutineById(routineId) ?: return@withTransaction null
        val items = routineDao.getRoutineExercisesOnce(routineId)
        val setsByOldItem = routineDao.getRoutineSetsForRoutineOnce(routineId)
            .groupBy { it.routineExerciseId }
        val now = System.currentTimeMillis()
        val newId = routineDao.insertRoutine(
            original.copy(
                id = 0,
                name = "${original.name} (cópia)",
                createdAt = now,
                updatedAt = now,
            )
        )
        items.forEachIndexed { idx, item ->
            val newItemId = routineDao.insertRoutineExercise(
                item.copy(id = 0, routineId = newId, position = idx)
            )
            val originalSets = setsByOldItem[item.id].orEmpty()
            if (originalSets.isNotEmpty()) {
                routineDao.insertRoutineSets(
                    originalSets.mapIndexed { setIdx, s ->
                        s.copy(id = 0, routineExerciseId = newItemId, setIndex = setIdx + 1)
                    }
                )
            }
        }
        newId
    }

    suspend fun deleteRoutine(routineId: Long) {
        routineDao.deleteRoutineById(routineId)
    }

    /**
     * Gera rotinas salvas automaticamente a partir dos títulos únicos já presentes no histórico
     * concluído (ou em um subconjunto específico de sessões, como após a importação do Hevy).
     * Usa sempre a sessão mais recente de cada título e nunca duplica rotinas existentes.
     */
    suspend fun generateRoutinesFromHistory(onlySessionIds: Set<Long>? = null): Int {
        val finishedSessions = backupDao.getAllWorkoutSessions()
            .filter { session ->
                session.finishedAt != null &&
                    (onlySessionIds == null || session.id in onlySessionIds)
            }
        if (finishedSessions.isEmpty()) return 0

        val existingRoutineNames = backupDao.getAllRoutines()
            .filter { !it.isArchived }
            .map { it.name }
            .toSet()

        val candidates = buildHistorySessionCandidates(finishedSessions)
        val planned = RoutineFromHistoryPlanner.planRoutinesFromSessions(
            sessions = candidates,
            existingRoutineNames = existingRoutineNames,
        )
        if (planned.isEmpty()) return 0

        return insertPlannedRoutines(planned)
    }

    /**
     * Salva uma sessão concluída específica do histórico como uma rotina reutilizável com 1 toque.
     */
    suspend fun saveSessionAsRoutine(
        sessionId: Long,
        customName: String? = null,
    ): SavedRoutineResult? {
        val session = workoutDao.getSessionById(sessionId) ?: return null
        val candidate = buildHistorySessionCandidates(listOf(session)).firstOrNull() ?: return null
        val existingRoutineNames = backupDao.getAllRoutines()
            .filter { !it.isArchived }
            .map { it.name }
            .toSet()
        val uniqueName = RoutineFromHistoryPlanner.resolveUniqueRoutineName(
            baseName = customName?.takeIf { it.isNotBlank() } ?: session.routineNameSnapshot,
            existingRoutineNames = existingRoutineNames,
        )
        val planned = RoutineFromHistoryPlanner.planSingleRoutine(
            session = candidate,
            overrideName = uniqueName,
        ) ?: return null

        val createdId = insertPlannedRoutineSingle(planned)
        return SavedRoutineResult(
            routineId = createdId,
            routineName = planned.name,
            exerciseCount = planned.exercises.size,
        )
    }

    private suspend fun buildHistorySessionCandidates(
        sessions: List<WorkoutSessionEntity>,
    ): List<HistorySessionCandidate> {
        if (sessions.isEmpty()) return emptyList()
        val allExercises = backupDao.getAllExercises()
        val exerciseIdByName = buildMap<String, Long> {
            allExercises.forEach { ex ->
                if (ex.id > 0L) {
                    val pt = ex.namePt.trim().lowercase()
                    val en = ex.nameEn.trim().lowercase()
                    if (pt.isNotBlank()) putIfAbsent(pt, ex.id)
                    if (en.isNotBlank()) putIfAbsent(en, ex.id)
                }
            }
        }
        val validExerciseIds = allExercises.asSequence().filter { it.id > 0L }.map { it.id }.toSet()

        return sessions.map { session ->
            val sessionExercises = workoutDao.getSessionExercisesOnce(session.id)
            val setsByWorkoutEx = workoutDao.getSetsForSessionOnce(session.id)
                .groupBy { it.workoutExerciseId }

            val mappedExercises = sessionExercises.mapNotNull { we ->
                val resolvedId = we.exerciseId?.takeIf { it in validExerciseIds }
                    ?: exerciseIdByName[we.exerciseNameSnapshot.trim().lowercase()]
                    ?: return@mapNotNull null

                val sets = setsByWorkoutEx[we.id].orEmpty().map { ws ->
                    HistorySetCandidate(
                        setNumber = ws.setNumber,
                        weightKg = ws.weightKg,
                        assistanceKg = ws.assistanceKg,
                        reps = ws.reps,
                        durationSeconds = ws.durationSeconds,
                        isWarmup = ws.isWarmup,
                        isDropSet = ws.isDropSet,
                        isCompleted = ws.isCompleted,
                    )
                }

                HistoryExerciseCandidate(
                    exerciseId = resolvedId,
                    position = we.position,
                    restSeconds = we.restSeconds,
                    targetRepsMin = we.targetRepsMin,
                    targetRepsMax = we.targetRepsMax,
                    targetDurationSeconds = we.targetDurationSeconds,
                    notes = we.notes,
                    sets = sets,
                )
            }

            HistorySessionCandidate(
                sessionId = session.id,
                title = session.routineNameSnapshot,
                startedAt = session.startedAt,
                finishedAt = session.finishedAt ?: session.startedAt,
                notes = session.notes,
                exercises = mappedExercises,
            )
        }
    }

    private suspend fun insertPlannedRoutines(planned: List<PlannedRoutine>): Int {
        var createdCount = 0
        db.withTransaction {
            planned.forEach { plan ->
                insertPlannedRoutineInsideTransaction(plan)
                createdCount++
            }
        }
        return createdCount
    }

    private suspend fun insertPlannedRoutineSingle(plan: PlannedRoutine): Long = db.withTransaction {
        insertPlannedRoutineInsideTransaction(plan)
    }

    private suspend fun insertPlannedRoutineInsideTransaction(plan: PlannedRoutine): Long {
        val now = System.currentTimeMillis()
        val routineId = routineDao.insertRoutine(
            RoutineEntity(
                name = plan.name,
                notes = plan.notes,
                isArchived = false,
                createdAt = now,
                updatedAt = now,
            )
        )
        plan.exercises.forEach { ex ->
            val routineExId = routineDao.insertRoutineExercise(
                RoutineExerciseEntity(
                    routineId = routineId,
                    exerciseId = ex.exerciseId,
                    position = ex.position,
                    targetSets = ex.targetSets,
                    targetRepsMin = ex.targetRepsMin,
                    targetRepsMax = ex.targetRepsMax,
                    targetDurationSeconds = ex.targetDurationSeconds,
                    restSeconds = ex.restSeconds,
                    notes = ex.notes,
                )
            )
            if (ex.sets.isNotEmpty()) {
                routineDao.insertRoutineSets(
                    ex.sets.map { s ->
                        RoutineSetEntity(
                            routineExerciseId = routineExId,
                            setIndex = s.setIndex,
                            setType = s.setType.name,
                            targetWeightKg = s.targetWeightKg,
                            targetReps = s.targetReps,
                            targetDurationSeconds = s.targetDurationSeconds,
                            targetAssistanceKg = s.targetAssistanceKg,
                        )
                    }
                )
            }
        }
        return routineId
    }

    suspend fun addExerciseToRoutine(
        routineId: Long,
        exerciseId: Long,
        targetSets: Int = 3,
        targetRepsMin: Int = 8,
        targetRepsMax: Int = 12,
        targetDurationSeconds: Int? = null,
        restSeconds: Int = 90,
        notes: String = "",
    ): Long = db.withTransaction {
        val ex = exerciseDao.getById(exerciseId)
        val isTime = ExerciseTrackingType.fromName(ex?.trackingType) == ExerciseTrackingType.TIME_SECONDS
        val resolvedDuration = targetDurationSeconds ?: if (isTime) 30 else null
        val safeSets = targetSets.coerceIn(1, 20)
        val safeRepsMin = targetRepsMin.coerceIn(1, 100)
        val safeRepsMax = targetRepsMax.coerceAtLeast(safeRepsMin).coerceAtMost(100)
        val safeDuration = resolvedDuration?.coerceIn(5, 3600)
        val nextPos = routineDao.getNextPosition(routineId)
        val id = routineDao.insertRoutineExercise(
            RoutineExerciseEntity(
                routineId = routineId,
                exerciseId = exerciseId,
                position = nextPos,
                targetSets = safeSets,
                targetRepsMin = safeRepsMin,
                targetRepsMax = safeRepsMax,
                targetDurationSeconds = safeDuration,
                restSeconds = restSeconds.coerceIn(0, 600),
                notes = notes.trim(),
            )
        )
        val defaultSets = (1..safeSets).map { setNum ->
            RoutineSetEntity(
                routineExerciseId = id,
                setIndex = setNum,
                setType = RoutineSetType.NORMAL.name,
                targetWeightKg = null,
                targetReps = if (isTime) null else safeRepsMin,
                targetDurationSeconds = if (isTime) safeDuration else null,
                targetAssistanceKg = null,
            )
        }
        routineDao.insertRoutineSets(defaultSets)
        routineDao.touchRoutine(routineId)
        id
    }

    suspend fun updateRoutineExercise(
        itemId: Long,
        targetSets: Int,
        targetRepsMin: Int,
        targetRepsMax: Int,
        targetDurationSeconds: Int?,
        restSeconds: Int,
        notes: String,
    ) = db.withTransaction {
        val existing = routineDao.getRoutineExerciseById(itemId) ?: return@withTransaction
        val safeSets = targetSets.coerceIn(1, 20)
        val safeRepsMin = targetRepsMin.coerceIn(1, 100)
        val safeRepsMax = targetRepsMax.coerceAtLeast(safeRepsMin).coerceAtMost(100)
        val safeDuration = targetDurationSeconds?.coerceIn(5, 3600)
        routineDao.updateRoutineExercise(
            existing.copy(
                targetSets = safeSets,
                targetRepsMin = safeRepsMin,
                targetRepsMax = safeRepsMax,
                targetDurationSeconds = safeDuration,
                restSeconds = restSeconds.coerceIn(0, 600),
                notes = notes.trim(),
            )
        )
        val currentSets = routineDao.getRoutineSetsOnce(itemId)
        if (currentSets.size < safeSets) {
            val last = currentSets.lastOrNull()
            val toAdd = ((currentSets.size + 1)..safeSets).map { idx ->
                RoutineSetEntity(
                    routineExerciseId = itemId,
                    setIndex = idx,
                    setType = RoutineSetType.NORMAL.name,
                    targetWeightKg = last?.targetWeightKg,
                    targetReps = last?.targetReps ?: if (safeDuration == null) safeRepsMin else null,
                    targetDurationSeconds = last?.targetDurationSeconds ?: safeDuration,
                    targetAssistanceKg = last?.targetAssistanceKg,
                )
            }
            routineDao.insertRoutineSets(toAdd)
        } else if (currentSets.size > safeSets) {
            currentSets.drop(safeSets).forEach { extra ->
                routineDao.deleteRoutineSetById(extra.id)
            }
        }
        routineDao.touchRoutine(existing.routineId)
    }

    suspend fun addRoutineSet(routineExerciseId: Long): Long = db.withTransaction {
        val routineEx = routineDao.getRoutineExerciseById(routineExerciseId) ?: return@withTransaction -1L
        val existing = routineDao.getRoutineSetsOnce(routineExerciseId)
        val last = existing.lastOrNull()
        val nextIndex = existing.size + 1
        val newId = routineDao.insertRoutineSet(
            RoutineSetEntity(
                routineExerciseId = routineExerciseId,
                setIndex = nextIndex,
                setType = RoutineSetType.NORMAL.name,
                targetWeightKg = last?.targetWeightKg,
                targetReps = last?.targetReps ?: if (routineEx.targetDurationSeconds == null) routineEx.targetRepsMin else null,
                targetDurationSeconds = last?.targetDurationSeconds ?: routineEx.targetDurationSeconds,
                targetAssistanceKg = last?.targetAssistanceKg,
            )
        )
        routineDao.updateRoutineExercise(routineEx.copy(targetSets = nextIndex.coerceIn(1, 20)))
        routineDao.touchRoutine(routineEx.routineId)
        newId
    }

    suspend fun updateRoutineSet(
        setId: Long,
        setType: RoutineSetType,
        targetWeightKg: Double?,
        targetReps: Int?,
        targetDurationSeconds: Int?,
        targetAssistanceKg: Double?,
    ) = db.withTransaction {
        val existing = routineDao.getRoutineSetById(setId) ?: return@withTransaction
        val routineEx = routineDao.getRoutineExerciseById(existing.routineExerciseId)
        routineDao.updateRoutineSet(
            existing.copy(
                setType = setType.name,
                targetWeightKg = targetWeightKg?.takeIf { it >= 0.0 },
                targetReps = targetReps?.takeIf { it > 0 },
                targetDurationSeconds = targetDurationSeconds?.takeIf { it > 0 },
                targetAssistanceKg = targetAssistanceKg?.takeIf { it >= 0.0 },
            )
        )
        if (routineEx != null) {
            routineDao.touchRoutine(routineEx.routineId)
        }
    }

    suspend fun deleteRoutineSet(routineExerciseId: Long, setId: Long) = db.withTransaction {
        val routineEx = routineDao.getRoutineExerciseById(routineExerciseId) ?: return@withTransaction
        val existing = routineDao.getRoutineSetsOnce(routineExerciseId)
        if (existing.size <= 1) return@withTransaction
        routineDao.deleteRoutineSetById(setId)
        val remaining = routineDao.getRoutineSetsOnce(routineExerciseId)
        remaining.forEachIndexed { idx, s ->
            val expectedIdx = idx + 1
            if (s.setIndex != expectedIdx) {
                routineDao.updateRoutineSet(s.copy(setIndex = expectedIdx))
            }
        }
        routineDao.updateRoutineExercise(routineEx.copy(targetSets = remaining.size.coerceIn(1, 20)))
        routineDao.touchRoutine(routineEx.routineId)
    }

    suspend fun moveRoutineExercise(routineId: Long, itemId: Long, moveUp: Boolean) = db.withTransaction {
        val list = routineDao.getRoutineExercisesOnce(routineId).toMutableList()
        val index = list.indexOfFirst { it.id == itemId }
        if (index == -1) return@withTransaction
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in list.indices) return@withTransaction

        val moved = list.removeAt(index)
        list.add(targetIndex, moved)
        list.forEachIndexed { idx, item ->
            if (item.position != idx) {
                routineDao.updateRoutineExercise(item.copy(position = idx))
            }
        }
        routineDao.touchRoutine(routineId)
    }

    suspend fun removeExerciseFromRoutine(routineId: Long, itemId: Long) = db.withTransaction {
        routineDao.deleteRoutineExerciseById(itemId)
        val remaining = routineDao.getRoutineExercisesOnce(routineId)
        remaining.forEachIndexed { idx, item ->
            if (item.position != idx) {
                routineDao.updateRoutineExercise(item.copy(position = idx))
            }
        }
        routineDao.touchRoutine(routineId)
    }

    // --- Exercícios ---

    suspend fun createCustomExercise(
        namePt: String,
        nameEn: String,
        primaryMuscleGroupId: String,
        equipmentPt: String,
        trackingType: ExerciseTrackingType,
        instructions: String,
        minIncrementKg: Double? = null,
        secondaryMusclesPt: String = "",
        technicalNotes: String = "",
        tags: String = "",
        isFavorite: Boolean = false,
    ): Long {
        return exerciseDao.insert(
            ExerciseEntity(
                externalId = null,
                namePt = namePt.trim(),
                nameEn = nameEn.trim(),
                primaryMuscleGroupId = primaryMuscleGroupId,
                secondaryMusclesPt = secondaryMusclesPt.trim(),
                equipmentPt = equipmentPt.trim().ifBlank { "Peso corporal" },
                categoryPt = if (trackingType.isCalisthenicsFriendly) "Calistenia" else "Força",
                trackingType = trackingType.name,
                minIncrementKg = minIncrementKg?.takeIf { it > 0.0 },
                instructions = instructions.trim(),
                technicalNotes = technicalNotes.trim(),
                isFavorite = isFavorite,
                tags = normalizeTagsString(tags),
                isCustom = true,
                isArchived = false,
            )
        )
    }

    suspend fun updateExercise(
        exerciseId: Long,
        namePt: String,
        nameEn: String,
        primaryMuscleGroupId: String,
        equipmentPt: String,
        trackingType: ExerciseTrackingType,
        instructions: String,
        minIncrementKg: Double? = null,
        secondaryMusclesPt: String? = null,
        technicalNotes: String? = null,
        tags: String? = null,
        isFavorite: Boolean? = null,
    ) {
        val existing = exerciseDao.getById(exerciseId) ?: return
        exerciseDao.update(
            existing.copy(
                namePt = namePt.trim(),
                nameEn = nameEn.trim(),
                primaryMuscleGroupId = primaryMuscleGroupId,
                secondaryMusclesPt = secondaryMusclesPt?.trim() ?: existing.secondaryMusclesPt,
                equipmentPt = equipmentPt.trim().ifBlank { existing.equipmentPt },
                trackingType = trackingType.name,
                minIncrementKg = minIncrementKg?.takeIf { it > 0.0 },
                instructions = instructions.trim(),
                technicalNotes = technicalNotes?.trim() ?: existing.technicalNotes,
                tags = tags?.let { normalizeTagsString(it) } ?: existing.tags,
                isFavorite = isFavorite ?: existing.isFavorite,
            )
        )
    }

    suspend fun setExerciseFavorite(exerciseId: Long, isFavorite: Boolean) {
        exerciseDao.updateFavorite(exerciseId, isFavorite)
    }

    suspend fun updateExerciseTags(exerciseId: Long, tags: String) {
        exerciseDao.updateTags(exerciseId, normalizeTagsString(tags))
    }

    private fun normalizeTagsString(raw: String): String {
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .joinToString(", ")
    }

    suspend fun duplicateExercise(exerciseId: Long): Long? {
        val original = exerciseDao.getById(exerciseId) ?: return null
        return exerciseDao.insert(
            original.copy(
                id = 0,
                externalId = null,
                namePt = "${original.namePt} (cópia)",
                isCustom = true,
                isArchived = false,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun countExerciseHistory(exerciseId: Long): Int =
        exerciseDao.countHistoryEntries(exerciseId)

    suspend fun deleteExercise(exerciseId: Long, forceHardDelete: Boolean = false) {
        val historyCount = exerciseDao.countHistoryEntries(exerciseId)
        if (historyCount > 0 && !forceHardDelete) {
            exerciseDao.archiveById(exerciseId)
        } else {
            exerciseDao.deleteById(exerciseId)
        }
    }

    // =========================================================================
    // Estação 5: Dieta (TACO offline, alimentos próprios, receitas e planner)
    // =========================================================================

    fun observeDietGoals(): Flow<DietGoals> = combine(
        userPreferenceDao.observeValue(PREF_DIET_GOAL_KCAL),
        userPreferenceDao.observeValue(PREF_DIET_GOAL_PROTEIN),
        userPreferenceDao.observeValue(PREF_DIET_GOAL_CARBS),
        userPreferenceDao.observeValue(PREF_DIET_GOAL_FAT),
    ) { kcal, protein, carbs, fat ->
        DietGoals(
            kcal = kcal?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            protein = protein?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            carbs = carbs?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            fat = fat?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
        )
    }

    suspend fun saveDietGoals(goals: DietGoals) {
        db.withTransaction {
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_DIET_GOAL_KCAL, goals.kcal.coerceAtLeast(0.0).toString()))
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_DIET_GOAL_PROTEIN, goals.protein.coerceAtLeast(0.0).toString()))
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_DIET_GOAL_CARBS, goals.carbs.coerceAtLeast(0.0).toString()))
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_DIET_GOAL_FAT, goals.fat.coerceAtLeast(0.0).toString()))
        }
    }

    fun observeActiveFoods(): Flow<List<FoodEntity>> = dietDao.observeActiveFoods()

    suspend fun createCustomFood(
        name: String,
        category: String,
        servingDescription: String,
        servingGrams: Double,
        kcalPer100g: Double,
        proteinPer100g: Double,
        carbsPer100g: Double,
        fatPer100g: Double,
    ): Long {
        return dietDao.insertFood(
            FoodEntity(
                externalId = null,
                name = name.trim(),
                category = category.trim().ifBlank { "Alimentos próprios" },
                servingDescription = servingDescription.trim().ifBlank { "100 g" },
                servingGrams = servingGrams.coerceAtLeast(1.0),
                kcalPer100g = kcalPer100g.coerceAtLeast(0.0),
                proteinPer100g = proteinPer100g.coerceAtLeast(0.0),
                carbsPer100g = carbsPer100g.coerceAtLeast(0.0),
                fatPer100g = fatPer100g.coerceAtLeast(0.0),
                isCustom = true,
                isArchived = false,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateFood(
        foodId: Long,
        name: String,
        category: String,
        servingDescription: String,
        servingGrams: Double,
        kcalPer100g: Double,
        proteinPer100g: Double,
        carbsPer100g: Double,
        fatPer100g: Double,
    ) {
        val existing = dietDao.getFoodById(foodId) ?: return
        dietDao.updateFood(
            existing.copy(
                name = name.trim().ifBlank { existing.name },
                category = category.trim().ifBlank { existing.category },
                servingDescription = servingDescription.trim().ifBlank { "100 g" },
                servingGrams = servingGrams.coerceAtLeast(1.0),
                kcalPer100g = kcalPer100g.coerceAtLeast(0.0),
                proteinPer100g = proteinPer100g.coerceAtLeast(0.0),
                carbsPer100g = carbsPer100g.coerceAtLeast(0.0),
                fatPer100g = fatPer100g.coerceAtLeast(0.0),
            )
        )
    }

    suspend fun deleteOrArchiveFood(foodId: Long) {
        val existing = dietDao.getFoodById(foodId) ?: return
        if (existing.isCustom) {
            dietDao.deleteCustomFood(foodId)
        } else {
            dietDao.archiveFood(foodId)
        }
    }

    fun observeRecipesWithSummary(): Flow<List<RecipeWithSummary>> = combine(
        dietDao.observeRecipes(),
        dietDao.observeAllRecipeIngredients(),
    ) { recipes, allIngredients ->
        val byRecipe = allIngredients.groupBy { it.recipeId }
        recipes.map { recipe ->
            val ings = byRecipe[recipe.id].orEmpty()
            RecipeWithSummary(
                recipe = recipe,
                ingredients = ings,
                summary = DietCalculator.calculateRecipeTotalsFromEntities(ings, recipe.servings),
            )
        }
    }

    suspend fun saveRecipe(
        recipeId: Long?,
        name: String,
        notes: String,
        servings: Double,
        ingredients: List<RecipeIngredientDraft>,
    ): Long {
        val now = System.currentTimeMillis()
        val safeServings = servings.coerceAtLeast(0.5)
        return db.withTransaction {
            val targetId = if (recipeId == null) {
                dietDao.insertRecipe(
                    RecipeEntity(
                        name = name.trim(),
                        notes = notes.trim(),
                        servings = safeServings,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            } else {
                val existing = dietDao.getRecipeById(recipeId)
                if (existing != null) {
                    dietDao.updateRecipe(
                        existing.copy(
                            name = name.trim().ifBlank { existing.name },
                            notes = notes.trim(),
                            servings = safeServings,
                            updatedAt = now,
                        )
                    )
                }
                dietDao.deleteIngredientsForRecipe(recipeId)
                recipeId
            }

            if (ingredients.isNotEmpty()) {
                dietDao.insertRecipeIngredients(
                    ingredients.map { ing ->
                        RecipeIngredientEntity(
                            recipeId = targetId,
                            foodId = ing.foodId,
                            foodNameSnapshot = ing.foodName,
                            quantityGrams = ing.quantityGrams.coerceAtLeast(0.0),
                            kcalPer100gSnapshot = ing.kcalPer100g.coerceAtLeast(0.0),
                            proteinPer100gSnapshot = ing.proteinPer100g.coerceAtLeast(0.0),
                            carbsPer100gSnapshot = ing.carbsPer100g.coerceAtLeast(0.0),
                            fatPer100gSnapshot = ing.fatPer100g.coerceAtLeast(0.0),
                        )
                    }
                )
            }
            targetId
        }
    }

    suspend fun deleteRecipe(recipeId: Long) {
        dietDao.deleteRecipe(recipeId)
    }

    fun observeMealPlanForDay(dayOfWeek: Int): Flow<List<MealPlanEntryEntity>> =
        dietDao.observeEntriesForDay(dayOfWeek)

    suspend fun addFoodToMealPlan(
        dayOfWeek: Int,
        mealSlotName: String,
        food: FoodEntity,
        grams: Double,
        notes: String = "",
    ): Long {
        val safeGrams = grams.coerceAtLeast(1.0)
        val macros = DietCalculator.calculateFoodMacros(food, safeGrams)
        val nextPos = dietDao.nextPositionForDay(dayOfWeek)
        return dietDao.insertMealPlanEntry(
            MealPlanEntryEntity(
                dayOfWeek = dayOfWeek,
                mealSlotName = mealSlotName.trim().ifBlank { "Refeição" },
                position = nextPos,
                foodId = food.id,
                recipeId = null,
                itemNameSnapshot = food.name,
                isRecipe = false,
                quantityValue = safeGrams,
                unitLabel = "g",
                kcalTotal = macros.kcal,
                proteinTotal = macros.protein,
                carbsTotal = macros.carbs,
                fatTotal = macros.fat,
                isConsumed = false,
                consumedAt = null,
                notes = notes.trim(),
            )
        )
    }

    suspend fun addRecipeToMealPlan(
        dayOfWeek: Int,
        mealSlotName: String,
        recipeWithSummary: RecipeWithSummary,
        portions: Double,
        notes: String = "",
    ): Long {
        val safePortions = portions.coerceAtLeast(0.1)
        val macros = DietCalculator.calculateRecipePortionMacros(
            perServing = recipeWithSummary.summary.perServing,
            portions = safePortions,
        )
        val nextPos = dietDao.nextPositionForDay(dayOfWeek)
        return dietDao.insertMealPlanEntry(
            MealPlanEntryEntity(
                dayOfWeek = dayOfWeek,
                mealSlotName = mealSlotName.trim().ifBlank { "Refeição" },
                position = nextPos,
                foodId = null,
                recipeId = recipeWithSummary.recipe.id,
                itemNameSnapshot = recipeWithSummary.recipe.name,
                isRecipe = true,
                quantityValue = safePortions,
                unitLabel = if (safePortions == 1.0) "porção" else "porções",
                kcalTotal = macros.kcal,
                proteinTotal = macros.protein,
                carbsTotal = macros.carbs,
                fatTotal = macros.fat,
                isConsumed = false,
                consumedAt = null,
                notes = notes.trim(),
            )
        )
    }

    suspend fun updateMealPlanEntryQuantity(
        entryId: Long,
        newMealSlotName: String,
        newQuantity: Double,
        notes: String = "",
    ) {
        val existing = dietDao.getMealPlanEntryById(entryId) ?: return
        val safeQty = newQuantity.coerceAtLeast(0.1)
        val oldQty = existing.quantityValue.coerceAtLeast(0.1)
        val ratio = safeQty / oldQty
        dietDao.updateMealPlanEntry(
            existing.copy(
                mealSlotName = newMealSlotName.trim().ifBlank { existing.mealSlotName },
                quantityValue = safeQty,
                unitLabel = if (existing.isRecipe) {
                    if (safeQty == 1.0) "porção" else "porções"
                } else {
                    "g"
                },
                kcalTotal = kotlin.math.round(existing.kcalTotal * ratio * 10.0) / 10.0,
                proteinTotal = kotlin.math.round(existing.proteinTotal * ratio * 10.0) / 10.0,
                carbsTotal = kotlin.math.round(existing.carbsTotal * ratio * 10.0) / 10.0,
                fatTotal = kotlin.math.round(existing.fatTotal * ratio * 10.0) / 10.0,
                notes = notes.trim(),
            )
        )
    }

    suspend fun toggleMealPlanEntryConsumed(entryId: Long, consumed: Boolean) {
        dietDao.updateEntryConsumed(
            id = entryId,
            consumed = consumed,
            consumedAt = if (consumed) System.currentTimeMillis() else null,
        )
    }

    suspend fun deleteMealPlanEntry(entryId: Long) {
        dietDao.deleteMealPlanEntry(entryId)
    }

    suspend fun copyMealPlanDay(
        sourceDayOfWeek: Int,
        targetDayOfWeek: Int,
        replaceTarget: Boolean,
    ) {
        if (sourceDayOfWeek == targetDayOfWeek) return
        db.withTransaction {
            val sourceEntries = dietDao.getEntriesForDayOnce(sourceDayOfWeek)
            if (replaceTarget) {
                dietDao.deleteEntriesForDay(targetDayOfWeek)
            }
            var nextPos = dietDao.nextPositionForDay(targetDayOfWeek)
            val copies = sourceEntries.map { src ->
                src.copy(
                    id = 0,
                    dayOfWeek = targetDayOfWeek,
                    position = nextPos++,
                    isConsumed = false,
                    consumedAt = null,
                )
            }
            if (copies.isNotEmpty()) {
                dietDao.insertMealPlanEntries(copies)
            }
        }
    }

    // --- Estação 6: Corrida, Planner Semanal e Passos do Dia ---

    fun observeDailyStepGoal(): Flow<Int> =
        userPreferenceDao.observeValue(PREF_DAILY_STEP_GOAL).map {
            it?.toIntOrNull()?.coerceIn(500, 100_000) ?: DEFAULT_DAILY_STEP_GOAL
        }

    suspend fun setDailyStepGoal(goal: Int) {
        val safeGoal = goal.coerceIn(500, 100_000)
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_DAILY_STEP_GOAL, safeGoal.toString()))
    }

    suspend fun getStepSnapshot(): DailyStepStorageSnapshot {
        return DailyStepStorageSnapshot(
            dateIso = userPreferenceDao.getValue(PREF_STEPS_DATE),
            baselineSensorSteps = userPreferenceDao.getValue(PREF_STEPS_BASELINE_SENSOR)?.toLongOrNull(),
            accumulatedBeforeReboot = userPreferenceDao.getValue(PREF_STEPS_ACCUMULATED_REBOOT)?.toIntOrNull() ?: 0,
            savedTodaySteps = userPreferenceDao.getValue(PREF_STEPS_TODAY_SAVED)?.toIntOrNull() ?: 0,
        )
    }

    suspend fun saveStepSnapshot(snapshot: DailyStepStorageSnapshot) {
        db.withTransaction {
            snapshot.dateIso?.let { dateIso ->
                userPreferenceDao.upsert(UserPreferenceEntity(PREF_STEPS_DATE, dateIso))
                // Persiste automaticamente na tabela daily_steps para histórico anual
                val existing = dailyStepDao.getByDate(dateIso)
                val bestSteps = maxOf(existing?.steps ?: 0, snapshot.savedTodaySteps.coerceAtLeast(0))
                if (bestSteps > 0 || existing != null) {
                    dailyStepDao.upsert(
                        DailyStepEntity(
                            dateIso = dateIso,
                            steps = bestSteps,
                            updatedAt = System.currentTimeMillis(),
                        )
                    )
                }
            }
            snapshot.baselineSensorSteps?.let {
                userPreferenceDao.upsert(UserPreferenceEntity(PREF_STEPS_BASELINE_SENSOR, it.toString()))
            }
            userPreferenceDao.upsert(
                UserPreferenceEntity(PREF_STEPS_ACCUMULATED_REBOOT, snapshot.accumulatedBeforeReboot.toString())
            )
            userPreferenceDao.upsert(
                UserPreferenceEntity(PREF_STEPS_TODAY_SAVED, snapshot.savedTodaySteps.toString())
            )
        }
    }

    suspend fun recordDailySteps(dateIso: String, steps: Int) {
        if (dateIso.isBlank() || steps < 0) return
        val existing = dailyStepDao.getByDate(dateIso)
        val best = maxOf(existing?.steps ?: 0, steps)
        dailyStepDao.upsert(
            DailyStepEntity(
                dateIso = dateIso,
                steps = best,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    fun observeDailySteps(): Flow<List<DailyStepEntity>> = dailyStepDao.observeAll()

    fun observeRunSessions(): Flow<List<RunSessionEntity>> = runDao.observeRunSessions()

    suspend fun saveRunSession(
        startedAt: Long,
        finishedAt: Long,
        durationSeconds: Int,
        distanceMeters: Double,
        avgPaceSecondsPerKm: Int?,
        notes: String = "",
    ): Long {
        return runDao.insertRunSession(
            RunSessionEntity(
                startedAt = startedAt,
                finishedAt = finishedAt,
                durationSeconds = durationSeconds.coerceAtLeast(1),
                distanceMeters = distanceMeters.coerceAtLeast(0.0),
                avgPaceSecondsPerKm = avgPaceSecondsPerKm,
                notes = notes.trim(),
            )
        )
    }

    suspend fun saveRunSessionWithLaps(
        startedAt: Long,
        finishedAt: Long,
        durationSeconds: Int,
        distanceMeters: Double,
        avgPaceSecondsPerKm: Int?,
        notes: String = "",
        workoutId: Long? = null,
        splits: List<CompletedPhaseSplit> = emptyList(),
    ): Long {
        return db.withTransaction {
            val sessionId = runDao.insertRunSession(
                RunSessionEntity(
                    startedAt = startedAt,
                    finishedAt = finishedAt,
                    durationSeconds = durationSeconds.coerceAtLeast(1),
                    distanceMeters = distanceMeters.coerceAtLeast(0.0),
                    avgPaceSecondsPerKm = avgPaceSecondsPerKm,
                    notes = notes.trim(),
                )
            )
            if (splits.isNotEmpty()) {
                val lapEntities = splits.mapIndexed { idx, split ->
                    val zoneNote = if (split.paceZoneStatus.name != "NO_TARGET") {
                        listOf(split.paceZoneStatus.labelPt, split.notes)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                    } else {
                        split.notes
                    }
                    StructuredWorkoutLapEntity(
                        workoutId = workoutId,
                        runSessionId = sessionId,
                        sessionTimestamp = startedAt,
                        modality = StructuredModality.CORRIDA.name,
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
                        poolLengthMeters = null,
                        strokeCount = null,
                        swolfScore = null,
                        swimStrokeStyle = null,
                        swimEquipmentFocus = null,
                        notes = zoneNote,
                    )
                }
                structuredWorkoutDao.insertLaps(lapEntities)
            }
            sessionId
        }
    }

    fun observeStructuredWorkouts(modality: StructuredModality): Flow<List<StructuredWorkoutEntity>> =
        structuredWorkoutDao.observeWorkoutsByModality(modality.name)

    fun observeStructuredWorkoutSteps(workoutId: Long): Flow<List<StructuredWorkoutStepEntity>> =
        structuredWorkoutDao.observeStepsForWorkout(workoutId)

    suspend fun getStructuredWorkoutSteps(workoutId: Long): List<StructuredWorkoutStepEntity> =
        structuredWorkoutDao.getStepsForWorkout(workoutId)

    suspend fun saveStructuredWorkout(
        workout: StructuredWorkoutEntity,
        steps: List<StructuredWorkoutStepEntity>,
    ): Long {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val savedId = if (workout.id == 0L) {
                structuredWorkoutDao.insertWorkout(
                    workout.copy(
                        name = workout.name.trim().ifBlank { "Treino de tiros" },
                        createdAt = now,
                        updatedAt = now,
                    )
                )
            } else {
                structuredWorkoutDao.updateWorkout(
                    workout.copy(
                        name = workout.name.trim().ifBlank { "Treino de tiros" },
                        updatedAt = now,
                    )
                )
                workout.id
            }
            structuredWorkoutDao.deleteStepsForWorkout(savedId)
            if (steps.isNotEmpty()) {
                structuredWorkoutDao.insertSteps(
                    steps.mapIndexed { idx, step ->
                        step.copy(
                            id = 0,
                            workoutId = savedId,
                            stepOrder = idx,
                        )
                    }
                )
            }
            savedId
        }
    }

    suspend fun deleteStructuredWorkout(workoutId: Long) {
        structuredWorkoutDao.deleteWorkout(workoutId)
    }

    fun observeLapsByModality(modality: StructuredModality): Flow<List<StructuredWorkoutLapEntity>> =
        structuredWorkoutDao.observeLapsByModality(modality.name)

    fun observeLapsForRunSession(runSessionId: Long): Flow<List<StructuredWorkoutLapEntity>> =
        structuredWorkoutDao.observeLapsForRunSession(runSessionId)

    suspend fun saveSwimStructuredSessionLaps(
        workoutId: Long?,
        sessionTimestamp: Long,
        poolLengthMeters: Int,
        splits: List<CompletedPhaseSplit>,
    ): Int {
        if (splits.isEmpty()) return 0
        val entities = StructuredWorkoutBuilders.mapSwimSplitsToLapEntities(
            workoutId = workoutId,
            sessionTimestamp = sessionTimestamp,
            poolLengthMeters = poolLengthMeters,
            splits = splits,
        )
        structuredWorkoutDao.insertLaps(entities)
        return entities.size
    }

    fun observeSwimCssPaceSecondsPer100m(): Flow<Int?> =
        userPreferenceDao.observeValue(PREF_SWIM_CSS_PACE_SEC).map { it?.toIntOrNull()?.takeIf { v -> v > 0 } }

    suspend fun saveSwimCssTest(
        time400mSeconds: Int,
        time200mSeconds: Int,
        poolLengthMeters: Int,
    ): Int? {
        val cssPace = IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(
            time400mSeconds = time400mSeconds,
            time200mSeconds = time200mSeconds,
        ) ?: return null
        val now = System.currentTimeMillis()
        db.withTransaction {
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_SWIM_CSS_PACE_SEC, cssPace.toString()))
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_SWIM_CSS_400_SEC, time400mSeconds.toString()))
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_SWIM_CSS_200_SEC, time200mSeconds.toString()))
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_SWIM_CSS_RECORDED_AT, now.toString()))

            val laps = listOf(
                StructuredWorkoutLapEntity(
                    workoutId = null,
                    runSessionId = null,
                    sessionTimestamp = now,
                    modality = StructuredModality.NATACAO.name,
                    lapIndex = 1,
                    phaseType = IntervalPhaseType.TIRO.name,
                    repetitionIndex = 1,
                    repetitionTotal = 2,
                    durationSeconds = time400mSeconds,
                    distanceMeters = 400.0,
                    paceSecondsPerUnit = IntervalPerformanceMetrics.calculatePaceSecondsPerUnit(
                        StructuredModality.NATACAO, 400.0, time400mSeconds,
                    ),
                    restMode = IntervalRestMode.FIXED_REST.name,
                    poolLengthMeters = poolLengthMeters,
                    swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
                    swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO.name,
                    notes = "Teste CSS 400m",
                ),
                StructuredWorkoutLapEntity(
                    workoutId = null,
                    runSessionId = null,
                    sessionTimestamp = now,
                    modality = StructuredModality.NATACAO.name,
                    lapIndex = 2,
                    phaseType = IntervalPhaseType.TIRO.name,
                    repetitionIndex = 2,
                    repetitionTotal = 2,
                    durationSeconds = time200mSeconds,
                    distanceMeters = 200.0,
                    paceSecondsPerUnit = IntervalPerformanceMetrics.calculatePaceSecondsPerUnit(
                        StructuredModality.NATACAO, 200.0, time200mSeconds,
                    ),
                    restMode = IntervalRestMode.FIXED_REST.name,
                    poolLengthMeters = poolLengthMeters,
                    swimStrokeStyle = SwimStrokeStyle.CRAWL.name,
                    swimEquipmentFocus = SwimEquipmentFocus.NADO_COMPLETO.name,
                    notes = "Teste CSS 200m • CSS ${cssPace}s/100m",
                ),
            )
            structuredWorkoutDao.insertLaps(laps)
        }
        return cssPace
    }

    suspend fun updateRunSessionNotes(sessionId: Long, notes: String) {
        runDao.updateRunSessionNotes(sessionId, notes.trim())
    }

    suspend fun deleteRunSession(sessionId: Long) {
        runDao.deleteRunSession(sessionId)
    }

    fun observeAllRunPlanEntries(): Flow<List<RunPlanEntryEntity>> = runDao.observeAllPlanEntries()

    fun observeRunPlanForDay(dayOfWeek: Int): Flow<List<RunPlanEntryEntity>> =
        runDao.observePlanEntriesForDay(dayOfWeek)

    suspend fun addRunPlanEntry(
        dayOfWeek: Int,
        runType: RunTrainingType,
        title: String,
        targetDistanceKm: Double?,
        targetDurationMinutes: Int?,
        notes: String = "",
    ): Long {
        return runDao.insertPlanEntry(
            RunPlanEntryEntity(
                dayOfWeek = dayOfWeek.coerceIn(1, 7),
                runType = runType.name,
                title = title.trim().ifBlank { runType.labelPt },
                targetDistanceKm = targetDistanceKm?.takeIf { it > 0.0 },
                targetDurationMinutes = targetDurationMinutes?.takeIf { it > 0 },
                isCompleted = false,
                completedAt = null,
                notes = notes.trim(),
            )
        )
    }

    suspend fun updateRunPlanEntry(entry: RunPlanEntryEntity) {
        runDao.updatePlanEntry(
            entry.copy(
                dayOfWeek = entry.dayOfWeek.coerceIn(1, 7),
                title = entry.title.trim().ifBlank { RunTrainingType.fromName(entry.runType).labelPt },
                targetDistanceKm = entry.targetDistanceKm?.takeIf { it > 0.0 },
                targetDurationMinutes = entry.targetDurationMinutes?.takeIf { it > 0 },
                notes = entry.notes.trim(),
            )
        )
    }

    suspend fun toggleRunPlanCompleted(entryId: Long, completed: Boolean) {
        runDao.updatePlanEntryCompleted(
            id = entryId,
            isCompleted = completed,
            completedAt = if (completed) System.currentTimeMillis() else null,
        )
    }

    suspend fun deleteRunPlanEntry(entryId: Long) {
        runDao.deletePlanEntry(entryId)
    }

    // --- Estação 6B: Calendário Unificado e Semana de Deload ---

    fun observeAllMealPlanEntries(): Flow<List<MealPlanEntryEntity>> =
        dietDao.observeAllMealPlanEntries()

    fun observeCalendarEvents(): Flow<List<CalendarEventEntity>> =
        calendarDao.observeAllEvents()

    fun observeDeloadWeeks(): Flow<List<DeloadWeekEntity>> =
        calendarDao.observeAllDeloadWeeks()

    suspend fun createCalendarEvent(
        type: CalendarEventType,
        title: String,
        description: String,
        date: LocalDate,
        startMinuteOfDay: Int?,
        durationMinutes: Int = 60,
        linkedRoutineId: Long? = null,
        linkedRunPlanId: Long? = null,
        recurrence: CalendarRecurrence = CalendarRecurrence.NONE,
    ): Long {
        val now = System.currentTimeMillis()
        return calendarDao.insertEvent(
            CalendarEventEntity(
                eventUid = CalendarLogic.generateStableUid(),
                type = type.name,
                title = title.trim().ifBlank { type.labelPt },
                description = description.trim(),
                dateIso = date.toString(),
                startMinuteOfDay = startMinuteOfDay?.coerceIn(0, 23 * 60 + 59),
                durationMinutes = durationMinutes.coerceIn(5, 720),
                linkedRoutineId = linkedRoutineId,
                linkedRunPlanId = linkedRunPlanId,
                recurrenceRule = recurrence.name,
                isCompleted = false,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun updateCalendarEvent(event: CalendarEventEntity) {
        calendarDao.updateEvent(
            event.copy(
                title = event.title.trim().ifBlank { CalendarEventType.fromName(event.type).labelPt },
                description = event.description.trim(),
                durationMinutes = event.durationMinutes.coerceIn(5, 720),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun moveCalendarEvent(
        eventId: Long,
        newDate: LocalDate,
        newStartMinuteOfDay: Int?,
    ) {
        val existing = calendarDao.getEventById(eventId) ?: return
        val moved = CalendarLogic.moveEvent(
            event = existing,
            newDate = newDate,
            newStartMinuteOfDay = newStartMinuteOfDay,
        )
        calendarDao.updateEvent(moved)
    }

    suspend fun repeatCalendarEventWeekly(
        eventId: Long,
        additionalWeeks: Int,
    ) {
        val existing = calendarDao.getEventById(eventId) ?: return
        val copies = CalendarLogic.generateWeeklyRepeats(
            source = existing,
            additionalWeeks = additionalWeeks,
        )
        if (copies.isNotEmpty()) {
            calendarDao.insertEvents(copies)
        }
    }

    suspend fun toggleCalendarEventCompleted(eventId: Long, completed: Boolean) {
        calendarDao.updateEventCompleted(
            id = eventId,
            isCompleted = completed,
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun deleteCalendarEvent(eventId: Long) {
        calendarDao.deleteEvent(eventId)
    }

    suspend fun setDeloadWeek(weekStartDate: LocalDate, enabled: Boolean, notes: String = "") {
        val key = CalendarLogic.weekStartKey(weekStartDate)
        if (enabled) {
            calendarDao.upsertDeloadWeek(
                DeloadWeekEntity(
                    weekStartIso = key,
                    notes = notes.trim(),
                    markedAt = System.currentTimeMillis(),
                )
            )
        } else {
            calendarDao.deleteDeloadWeek(key)
        }
    }

    // --- Estações 7 e 7B: Configurações, Aquecimento, Dor/Descanso, CSV/Hevy e Backup ---

    fun observeAppSettings(): Flow<AppSettingsState> {
        val modulesFlow = combine(
            userPreferenceDao.observeValue(PREF_MODULE_DIET_ENABLED),
            userPreferenceDao.observeValue(PREF_MODULE_RUNNING_ENABLED),
            userPreferenceDao.observeValue(PREF_MODULE_CALENDAR_ENABLED),
        ) { diet, run, cal ->
            Triple(
                diet?.toBooleanStrictOrNull() ?: true,
                run?.toBooleanStrictOrNull() ?: true,
                cal?.toBooleanStrictOrNull() ?: true,
            )
        }
        val dashboardFlow = combine(
            userPreferenceDao.observeValue(PREF_DASHBOARD_SHOW_STREAK),
            userPreferenceDao.observeValue(PREF_DASHBOARD_SHOW_WEEKLY),
            userPreferenceDao.observeValue(PREF_DASHBOARD_SHOW_HISTORY),
            userPreferenceDao.observeValue(PREF_KEEP_SCREEN_ON_WORKOUT),
        ) { streak, weekly, history, keepOn ->
            listOf(
                streak?.toBooleanStrictOrNull() ?: true,
                weekly?.toBooleanStrictOrNull() ?: true,
                history?.toBooleanStrictOrNull() ?: true,
                keepOn?.toBooleanStrictOrNull() ?: false,
            )
        }
        val backupFlow = combine(
            userPreferenceDao.observeValue(PREF_AUTO_BACKUP_FOLDER_URI),
            userPreferenceDao.observeValue(PREF_LAST_AUTO_BACKUP_AT),
            userPreferenceDao.observeValue(PREF_LAST_AUTO_BACKUP_ERROR),
        ) { uri, lastAt, error ->
            Triple(
                uri?.takeIf { it.isNotBlank() },
                lastAt?.toLongOrNull(),
                error?.takeIf { it.isNotBlank() },
            )
        }
        return combine(modulesFlow, dashboardFlow, backupFlow) { mod, dash, bkp ->
            AppSettingsState(
                moduleDietEnabled = mod.first,
                moduleRunningEnabled = mod.second,
                moduleCalendarEnabled = mod.third,
                dashboardShowStreak = dash[0],
                dashboardShowWeeklyWorkouts = dash[1],
                dashboardShowRecentHistory = dash[2],
                keepScreenOnDuringWorkout = dash[3],
                autoBackupFolderUri = bkp.first,
                lastAutoBackupAt = bkp.second,
                lastAutoBackupError = bkp.third,
            )
        }
    }

    suspend fun setModuleDietEnabled(enabled: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_MODULE_DIET_ENABLED, enabled.toString()))
    }

    suspend fun setModuleRunningEnabled(enabled: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_MODULE_RUNNING_ENABLED, enabled.toString()))
    }

    suspend fun setModuleCalendarEnabled(enabled: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_MODULE_CALENDAR_ENABLED, enabled.toString()))
    }

    suspend fun setDashboardShowStreak(show: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_DASHBOARD_SHOW_STREAK, show.toString()))
    }

    suspend fun setDashboardShowWeeklyWorkouts(show: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_DASHBOARD_SHOW_WEEKLY, show.toString()))
    }

    suspend fun setDashboardShowRecentHistory(show: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_DASHBOARD_SHOW_HISTORY, show.toString()))
    }

    suspend fun setKeepScreenOnDuringWorkout(keepOn: Boolean) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_KEEP_SCREEN_ON_WORKOUT, keepOn.toString()))
    }

    suspend fun getAutoBackupFolderUriOnce(): String? =
        userPreferenceDao.getValue(PREF_AUTO_BACKUP_FOLDER_URI)?.takeIf { it.isNotBlank() }

    suspend fun setAutoBackupFolderUri(uri: String?) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_AUTO_BACKUP_FOLDER_URI, uri.orEmpty()))
        if (uri.isNullOrBlank()) {
            userPreferenceDao.upsert(UserPreferenceEntity(PREF_LAST_AUTO_BACKUP_ERROR, ""))
        }
    }

    suspend fun recordAutoBackupSuccess(timestampMs: Long) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_LAST_AUTO_BACKUP_AT, timestampMs.toString()))
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_LAST_AUTO_BACKUP_ERROR, ""))
    }

    suspend fun recordAutoBackupFailure(errorMessage: String) {
        userPreferenceDao.upsert(UserPreferenceEntity(PREF_LAST_AUTO_BACKUP_ERROR, errorMessage.trim()))
    }

    // --- Calculadora de Aquecimento: insere séries de aquecimento no topo do exercício ---

    suspend fun insertWarmupSetsAtTop(
        workoutExerciseId: Long,
        warmupSets: List<CalculatedWarmupSet>,
    ) {
        if (warmupSets.isEmpty()) return
        db.withTransaction {
            val existing = workoutDao.getSetsForWorkoutExerciseOnce(workoutExerciseId)
                .sortedBy { it.setNumber }
            val shift = warmupSets.size
            // Desloca as séries existentes para baixo preservando dados já digitados
            existing.forEach { set ->
                workoutDao.updateSet(set.copy(setNumber = set.setNumber + shift))
            }
            val newWarmups = warmupSets.mapIndexed { idx, w ->
                WorkoutSetEntity(
                    workoutExerciseId = workoutExerciseId,
                    setNumber = idx + 1,
                    weightKg = w.weightKg,
                    reps = w.reps,
                    isWarmup = true,
                    isDropSet = false,
                    reachedFailure = false,
                    isCompleted = false,
                    recordedAt = 0L,
                )
            }
            workoutDao.insertSets(newWarmups)
        }
    }

    // --- Dor e Descanso (Fisioterapia — sem diagnóstico) ---

    fun observeRecoveryLogs(): Flow<List<RecoveryLogEntity>> = recoveryLogDao.observeAll()

    suspend fun saveRecoveryLog(
        sessionId: Long?,
        painArea: String,
        painIntensity: Int,
        sleepQuality: Int,
        fatigueLevel: Int,
        notes: String,
    ): Long {
        return recoveryLogDao.insert(
            RecoveryLogEntity(
                sessionId = sessionId,
                recordedAt = System.currentTimeMillis(),
                painArea = painArea.trim(),
                painIntensity = painIntensity.coerceIn(0, 10),
                sleepQuality = sleepQuality.coerceIn(1, 5),
                fatigueLevel = fatigueLevel.coerceIn(1, 5),
                notes = notes.trim(),
            )
        )
    }

    suspend fun deleteRecoveryLog(id: Long) {
        recoveryLogDao.deleteById(id)
    }

    // --- Exportar CSV e Importar CSV do Hevy ---

    suspend fun exportWorkoutsToCsv(): String {
        val sessions = backupDao.getAllWorkoutSessions().filter { it.finishedAt != null }
        val exercisesBySession = backupDao.getAllWorkoutExercises().groupBy { it.sessionId }
        val setsByExercise = backupDao.getAllWorkoutSets().groupBy { it.workoutExerciseId }

        val zone = ZoneId.systemDefault()
        val rows = mutableListOf<ExportWorkoutCsvRow>()

        sessions.forEach { session ->
            val dateIso = Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDateTime().toString()
            val exList = exercisesBySession[session.id].orEmpty().sortedBy { it.position }
            exList.forEach { we ->
                val sets = setsByExercise[we.id].orEmpty().sortedBy { it.setNumber }
                sets.forEach { set ->
                    val setType = when {
                        set.isWarmup -> "warmup"
                        set.isDropSet -> "dropset"
                        set.reachedFailure -> "failure"
                        else -> "normal"
                    }
                    rows.add(
                        ExportWorkoutCsvRow(
                            sessionDateIso = dateIso,
                            routineName = session.routineNameSnapshot,
                            exerciseName = we.exerciseNameSnapshot,
                            setNumber = set.setNumber,
                            setType = setType,
                            weightKg = set.weightKg,
                            reps = set.reps,
                            durationSeconds = set.durationSeconds,
                            notes = we.notes.ifBlank { session.notes },
                        )
                    )
                }
            }
        }
        return CsvWorkoutCodec.exportBiofitCsv(rows)
    }

    fun detectImportFormat(rawContent: String): ImportFileFormat =
        CsvWorkoutCodec.detectImportFormat(rawContent)

    suspend fun importBiofitCsv(rawCsv: String): HevyImportSummary {
        val parseResult = CsvWorkoutCodec.parseBiofitCsvDetailed(rawCsv)
        return importParsedCsvSessions(
            parseResult = parseResult,
            defaultSessionNote = "Importado via CSV",
            defaultExerciseEquipment = "Importado (CSV)",
        )
    }

    suspend fun importHevyCsv(rawCsv: String): HevyImportSummary {
        val parseResult = CsvWorkoutCodec.parseHevyCsvDetailed(rawCsv)
        return importParsedCsvSessions(
            parseResult = parseResult,
            defaultSessionNote = "Importado do Hevy",
            defaultExerciseEquipment = "Importado (Hevy)",
        )
    }

    private suspend fun importParsedCsvSessions(
        parseResult: HevyParseResult,
        defaultSessionNote: String,
        defaultExerciseEquipment: String,
    ): HevyImportSummary {
        val parsedSessions = parseResult.sessions
        var skippedIncompatible = parseResult.skippedIncompatibleRows
        if (parsedSessions.isEmpty()) {
            return HevyImportSummary(0, 0, 0, 0, skippedIncompatible)
        }

        var importedSessions = 0
        var skippedDuplicates = 0
        var importedSets = 0
        var createdExercises = 0

        // Garante um muscleGroupId válido existente em muscle_groups (evita FK 787)
        val existingMuscleGroups = muscleGroupDao.getAllOnce()
        val fallbackMuscleGroupId = existingMuscleGroups.firstOrNull { it.id == "other" }?.id
            ?: existingMuscleGroups.firstOrNull()?.id
            ?: run {
                muscleGroupDao.insert(MuscleGroupEntity("other", "Outro", "other"))
                "other"
            }
        val validMuscleIds = (existingMuscleGroups.map { it.id } + fallbackMuscleGroupId).toSet()

        val existingSessions = backupDao.getAllWorkoutSessions().toMutableList()
        val allExercises = backupDao.getAllExercises().toMutableList()
        val importedSessionIds = mutableSetOf<Long>()

        parsedSessions.forEach { parsed ->
            val isDuplicate = existingSessions.any { existing ->
                existing.routineNameSnapshot.equals(parsed.title, ignoreCase = true) &&
                    kotlin.math.abs(existing.startedAt - parsed.startedAtMs) <= 60_000L
            }
            if (isDuplicate) {
                skippedDuplicates++
                return@forEach
            }

            val sessionResult = runCatching {
                var sessionSetsAdded = 0
                var sessionExercisesCreated = 0
                var sessionSkippedItems = 0
                var insertedSessionSnapshot: WorkoutSessionEntity? = null
                val newlyCreatedExercises = mutableListOf<ExerciseEntity>()

                db.withTransaction {
                    val sessionEntity = WorkoutSessionEntity(
                        routineId = null,
                        routineNameSnapshot = parsed.title,
                        startedAt = parsed.startedAtMs,
                        finishedAt = parsed.finishedAtMs,
                        notes = parsed.description.ifBlank { defaultSessionNote },
                    )
                    val sessionId = workoutDao.insertSession(sessionEntity)
                    if (sessionId <= 0L) {
                        error("Falha ao inserir sessão importada via CSV.")
                    }

                    var validExercisePos = 0
                    parsed.exercises.forEach { ex ->
                        val normalized = ex.exerciseTitle.trim().lowercase()
                        if (normalized.isBlank()) {
                            sessionSkippedItems++
                            return@forEach
                        }

                        val hasDurationOnly = ex.sets.all { it.weightKg == null && it.reps == null && it.durationSeconds != null }
                        val hasRepsOnly = ex.sets.all { it.weightKg == null && it.reps != null && it.durationSeconds == null }
                        val inferredTrackingType = when {
                            hasDurationOnly -> ExerciseTrackingType.TIME_SECONDS.name
                            hasRepsOnly -> ExerciseTrackingType.REPS_ONLY.name
                            else -> ExerciseTrackingType.WEIGHT_REPS.name
                        }

                        val catalogSnapshot = allExercises + newlyCreatedExercises
                        val existingEx = catalogSnapshot.firstOrNull {
                            it.id > 0L && (
                                it.nameEn.trim().lowercase() == normalized ||
                                    it.namePt.trim().lowercase() == normalized
                                )
                        }

                        val resolvedExercise = if (existingEx != null) {
                            if (ExerciseCategoryResolver.needsResolution(existingEx.primaryMuscleGroupId, validMuscleIds)) {
                                val resolvedMuscleId = ExerciseCategoryResolver.resolveMuscleGroupId(
                                    exerciseName = existingEx.namePt,
                                    alternateName = existingEx.nameEn,
                                    currentMuscleGroupId = existingEx.primaryMuscleGroupId,
                                    existingExercises = catalogSnapshot,
                                    validMuscleGroupIds = validMuscleIds,
                                    fallbackMuscleGroupId = fallbackMuscleGroupId,
                                )
                                if (resolvedMuscleId != existingEx.primaryMuscleGroupId && resolvedMuscleId in validMuscleIds) {
                                    exerciseDao.updatePrimaryMuscleGroup(existingEx.id, resolvedMuscleId)
                                    val updatedEx = existingEx.copy(primaryMuscleGroupId = resolvedMuscleId)
                                    val idxAll = allExercises.indexOfFirst { it.id == existingEx.id }
                                    if (idxAll >= 0) allExercises[idxAll] = updatedEx
                                    val idxNew = newlyCreatedExercises.indexOfFirst { it.id == existingEx.id }
                                    if (idxNew >= 0) newlyCreatedExercises[idxNew] = updatedEx
                                    updatedEx
                                } else {
                                    existingEx
                                }
                            } else {
                                existingEx
                            }
                        } else {
                            val resolvedMuscleId = ExerciseCategoryResolver.resolveMuscleGroupId(
                                exerciseName = ex.exerciseTitle.trim(),
                                existingExercises = catalogSnapshot,
                                validMuscleGroupIds = validMuscleIds,
                                fallbackMuscleGroupId = fallbackMuscleGroupId,
                            )
                            val resolvedCategoryPt = when {
                                resolvedMuscleId == "cardio_aquatic" -> "Cardio"
                                hasRepsOnly || hasDurationOnly -> "Calistenia"
                                else -> "Força"
                            }
                            val candidate = ExerciseEntity(
                                namePt = ex.exerciseTitle.trim(),
                                nameEn = ex.exerciseTitle.trim(),
                                primaryMuscleGroupId = resolvedMuscleId,
                                equipmentPt = defaultExerciseEquipment,
                                categoryPt = resolvedCategoryPt,
                                trackingType = inferredTrackingType,
                                isCustom = true,
                            )
                            val newId = backupDao.insertExercise(candidate)
                            if (newId <= 0L) {
                                sessionSkippedItems++
                                return@forEach
                            }
                            val inserted = candidate.copy(id = newId)
                            newlyCreatedExercises.add(inserted)
                            sessionExercisesCreated++
                            inserted
                        }

                        if (resolvedExercise.id <= 0L) {
                            sessionSkippedItems++
                            return@forEach
                        }

                        val workoutExerciseId = workoutDao.insertWorkoutExercise(
                            WorkoutExerciseEntity(
                                sessionId = sessionId,
                                exerciseId = resolvedExercise.id,
                                exerciseNameSnapshot = resolvedExercise.namePt,
                                trackingTypeSnapshot = resolvedExercise.trackingType,
                                position = validExercisePos++,
                                restSeconds = 90,
                                notes = ex.notes,
                            )
                        )
                        if (workoutExerciseId <= 0L) {
                            sessionSkippedItems++
                            return@forEach
                        }

                        val setEntities = ex.sets.mapIndexed { idx, s ->
                            WorkoutSetEntity(
                                workoutExerciseId = workoutExerciseId,
                                setNumber = idx + 1,
                                weightKg = s.weightKg,
                                reps = s.reps,
                                durationSeconds = s.durationSeconds,
                                isWarmup = s.isWarmup,
                                isDropSet = s.isDropSet,
                                reachedFailure = s.reachedFailure,
                                isCompleted = true,
                                recordedAt = parsed.finishedAtMs,
                            )
                        }
                        if (setEntities.isNotEmpty()) {
                            workoutDao.insertSets(setEntities)
                            sessionSetsAdded += setEntities.size
                        }
                    }

                    insertedSessionSnapshot = sessionEntity.copy(id = sessionId)
                }

                insertedSessionSnapshot?.let {
                    existingSessions.add(it)
                    importedSessionIds.add(it.id)
                }
                allExercises.addAll(newlyCreatedExercises)
                importedSessions++
                importedSets += sessionSetsAdded
                createdExercises += sessionExercisesCreated
                skippedIncompatible += sessionSkippedItems
            }

            if (sessionResult.isFailure) {
                skippedIncompatible += parsed.exercises.sumOf { it.sets.size }.coerceAtLeast(1)
            }
        }

        val createdRoutines = if (importedSessionIds.isNotEmpty()) {
            generateRoutinesFromHistory(onlySessionIds = importedSessionIds)
        } else {
            0
        }

        return HevyImportSummary(
            importedSessions = importedSessions,
            skippedDuplicateSessions = skippedDuplicates,
            importedSets = importedSets,
            createdExercises = createdExercises,
            skippedIncompatibleItems = skippedIncompatible,
            createdRoutines = createdRoutines,
        )
    }

    // --- Backup Completo e Restauração Transacional ---

    suspend fun exportFullBackupJson(): String {
        val allExercises = backupDao.getAllExercises()
        val customExercises = allExercises.filter { it.isCustom }
        val catalogOverrides = allExercises
            .filter {
                !it.isCustom &&
                    !it.externalId.isNullOrBlank() &&
                    (it.minIncrementKg != null || it.isArchived || it.isFavorite || it.tags.isNotBlank() || it.technicalNotes.isNotBlank())
            }
            .map {
                CatalogExerciseOverride(
                    externalId = it.externalId!!,
                    minIncrementKg = it.minIncrementKg,
                    isArchived = it.isArchived,
                    isFavorite = it.isFavorite,
                    tags = it.tags,
                    technicalNotes = it.technicalNotes,
                )
            }
        val exerciseIdToExternal = allExercises
            .filter { !it.isCustom && !it.externalId.isNullOrBlank() }
            .associate { it.id to it.externalId!! }

        val allFoods = backupDao.getAllFoods()
        val customFoods = allFoods.filter { it.isCustom }
        val foodIdToExternal = allFoods
            .filter { !it.isCustom && !it.externalId.isNullOrBlank() }
            .associate { it.id to it.externalId!! }

        val payload = BiofitBackupPayload(
            exportedAt = System.currentTimeMillis(),
            preferences = backupDao.getAllPreferences(),
            customExercises = customExercises,
            catalogExerciseOverrides = catalogOverrides,
            exerciseIdToExternalId = exerciseIdToExternal,
            routines = backupDao.getAllRoutines(),
            routineExercises = backupDao.getAllRoutineExercises(),
            routineSets = backupDao.getAllRoutineSets(),
            progressionLadders = backupDao.getAllProgressionLadders(),
            progressionSteps = backupDao.getAllProgressionSteps(),
            workoutSessions = backupDao.getAllWorkoutSessions(),
            workoutExercises = backupDao.getAllWorkoutExercises(),
            workoutSets = backupDao.getAllWorkoutSets(),
            recoveryLogs = backupDao.getAllRecoveryLogs(),
            customFoods = customFoods,
            foodIdToExternalId = foodIdToExternal,
            recipes = backupDao.getAllRecipes(),
            recipeIngredients = backupDao.getAllRecipeIngredients(),
            mealPlanEntries = backupDao.getAllMealPlanEntries(),
            runSessions = backupDao.getAllRunSessions(),
            runPlanEntries = backupDao.getAllRunPlanEntries(),
            calendarEvents = backupDao.getAllCalendarEvents(),
            deloadWeeks = backupDao.getAllDeloadWeeks(),
            bodyMeasurements = backupDao.getAllBodyMeasurements(),
            customBodyMetrics = backupDao.getAllCustomBodyMetrics(),
            customBodyMetricValues = backupDao.getAllCustomBodyMetricValues(),
            dailySteps = backupDao.getAllDailySteps(),
        )
        return BiofitBackupSerializer.toJsonString(payload)
    }

    suspend fun restoreFullBackupJson(rawJson: String) {
        // Valida integralmente ANTES de abrir transação ou apagar qualquer dado
        val payload = BiofitBackupSerializer.fromJsonString(rawJson)

        db.withTransaction {
            // 1. Limpa tabelas de usuário em ordem segura de chaves estrangeiras
            backupDao.clearWorkoutSets()
            backupDao.clearWorkoutExercises()
            backupDao.clearWorkoutSessions()
            backupDao.clearRoutineSets()
            backupDao.clearRoutineExercises()
            backupDao.clearRoutines()
            backupDao.clearProgressionSteps()
            backupDao.clearProgressionLadders()
            backupDao.clearRecoveryLogs()
            backupDao.clearMealPlanEntries()
            backupDao.clearRecipeIngredients()
            backupDao.clearRecipes()
            backupDao.clearCustomFoods()
            backupDao.clearCustomExercises()
            backupDao.clearRunSessions()
            backupDao.clearRunPlanEntries()
            backupDao.clearCalendarEvents()
            backupDao.clearDeloadWeeks()
            backupDao.clearCustomBodyMetricValues()
            backupDao.clearCustomBodyMetrics()
            backupDao.clearBodyMeasurements()
            backupDao.clearDailySteps()
            backupDao.clearPreferences()

            // 2. Restaura preferências e metadados do catálogo
            if (payload.preferences.isNotEmpty()) {
                backupDao.insertPreferences(payload.preferences)
            }
            payload.catalogExerciseOverrides.forEach { o ->
                backupDao.updateCatalogExerciseMeta(
                    externalId = o.externalId,
                    minIncrementKg = o.minIncrementKg,
                    isArchived = o.isArchived,
                    isFavorite = o.isFavorite,
                    tags = o.tags,
                    technicalNotes = o.technicalNotes,
                )
            }

            // Mapa de resolução de exerciseId (antigo -> atual) para sobreviver a reinstalações
            val existingMuscleGroups = muscleGroupDao.getAllOnce()
            val fallbackMuscleGroupId = existingMuscleGroups.firstOrNull {
                it.id == ExerciseCategoryResolver.OTHER_MUSCLE_GROUP_ID
            }?.id ?: existingMuscleGroups.firstOrNull()?.id ?: run {
                muscleGroupDao.insert(MuscleGroupEntity(ExerciseCategoryResolver.OTHER_MUSCLE_GROUP_ID, "Outro", "other"))
                ExerciseCategoryResolver.OTHER_MUSCLE_GROUP_ID
            }
            val validMuscleIds = (existingMuscleGroups.map { it.id } + fallbackMuscleGroupId).toSet()

            val currentCatalogExercises = backupDao.getAllExercises()
            val knownCatalogForResolver = currentCatalogExercises.toMutableList()
            val currentCatalogExercisesByExt = currentCatalogExercises
                .filter { !it.externalId.isNullOrBlank() }
                .associateBy { it.externalId!! }
            val exerciseIdRemap = mutableMapOf<Long, Long>()
            payload.exerciseIdToExternalId.forEach { (oldId, extId) ->
                currentCatalogExercisesByExt[extId]?.let { current ->
                    exerciseIdRemap[oldId] = current.id
                }
            }
            payload.customExercises.forEach { custom ->
                val resolvedMuscleGroupId = ExerciseCategoryResolver.resolveMuscleGroupId(
                    exerciseName = custom.namePt,
                    alternateName = custom.nameEn,
                    currentMuscleGroupId = custom.primaryMuscleGroupId,
                    existingExercises = knownCatalogForResolver,
                    validMuscleGroupIds = validMuscleIds,
                    fallbackMuscleGroupId = fallbackMuscleGroupId,
                )
                val sanitizedCustom = custom.copy(
                    id = 0,
                    primaryMuscleGroupId = resolvedMuscleGroupId,
                )
                val newId = backupDao.insertExercise(sanitizedCustom)
                exerciseIdRemap[custom.id] = newId
                knownCatalogForResolver.add(sanitizedCustom.copy(id = newId))
            }

            // Mapa de resolução de foodId (antigo -> atual)
            val currentCatalogFoodsByExt = backupDao.getAllFoods()
                .filter { !it.externalId.isNullOrBlank() }
                .associateBy { it.externalId!! }
            val foodIdRemap = mutableMapOf<Long, Long>()
            payload.foodIdToExternalId.forEach { (oldId, extId) ->
                currentCatalogFoodsByExt[extId]?.let { current ->
                    foodIdRemap[oldId] = current.id
                }
            }
            payload.customFoods.forEach { custom ->
                val newId = backupDao.insertFood(custom.copy(id = 0))
                foodIdRemap[custom.id] = newId
            }

            // 3. Rotinas, exercícios das rotinas e séries planejadas
            val routineIdRemap = mutableMapOf<Long, Long>()
            payload.routines.forEach { r ->
                val newId = backupDao.insertRoutine(r.copy(id = 0))
                routineIdRemap[r.id] = newId
            }
            val routineExerciseIdRemap = mutableMapOf<Long, Long>()
            val restoredRoutineExercises = mutableListOf<RoutineExerciseEntity>()
            payload.routineExercises.forEach { re ->
                val newRoutineId = routineIdRemap[re.routineId] ?: return@forEach
                val newExerciseId = exerciseIdRemap[re.exerciseId] ?: return@forEach
                val entity = re.copy(id = 0, routineId = newRoutineId, exerciseId = newExerciseId)
                val newReId = backupDao.insertRoutineExercise(entity)
                routineExerciseIdRemap[re.id] = newReId
                restoredRoutineExercises.add(entity.copy(id = newReId))
            }
            val remappedRoutineSets = payload.routineSets.mapNotNull { rs ->
                val newReId = routineExerciseIdRemap[rs.routineExerciseId] ?: return@mapNotNull null
                rs.copy(id = 0, routineExerciseId = newReId)
            }
            if (remappedRoutineSets.isNotEmpty()) {
                backupDao.insertRoutineSets(remappedRoutineSets)
            } else if (restoredRoutineExercises.isNotEmpty()) {
                // Retrocompatibilidade com backups anteriores sem routineSets
                val fallbackSets = restoredRoutineExercises.flatMap { re ->
                    val count = re.targetSets.coerceIn(1, 20)
                    (1..count).map { setNum ->
                        RoutineSetEntity(
                            routineExerciseId = re.id,
                            setIndex = setNum,
                            setType = RoutineSetType.NORMAL.name,
                            targetReps = if (re.targetDurationSeconds == null) re.targetRepsMin else null,
                            targetDurationSeconds = re.targetDurationSeconds,
                        )
                    }
                }
                backupDao.insertRoutineSets(fallbackSets)
            }

            // 4. Escadas de calistenia
            val ladderIdRemap = mutableMapOf<Long, Long>()
            payload.progressionLadders.forEach { l ->
                val newId = backupDao.insertProgressionLadder(l.copy(id = 0))
                ladderIdRemap[l.id] = newId
            }
            val remappedSteps = payload.progressionSteps.mapNotNull { s ->
                val newLadderId = ladderIdRemap[s.ladderId] ?: return@mapNotNull null
                s.copy(
                    id = 0,
                    ladderId = newLadderId,
                    exerciseId = s.exerciseId?.let { exerciseIdRemap[it] },
                )
            }
            if (remappedSteps.isNotEmpty()) {
                backupDao.insertProgressionSteps(remappedSteps)
            }

            // 5. Sessões de treino, exercícios e séries
            val sessionIdRemap = mutableMapOf<Long, Long>()
            payload.workoutSessions.forEach { ws ->
                val newId = backupDao.insertWorkoutSession(
                    ws.copy(
                        id = 0,
                        routineId = ws.routineId?.let { routineIdRemap[it] },
                    )
                )
                sessionIdRemap[ws.id] = newId
            }
            val workoutExerciseIdRemap = mutableMapOf<Long, Long>()
            val catalogByNormalizedName = mutableMapOf<String, Long>()
            knownCatalogForResolver.forEach { ex ->
                if (ex.id > 0L) {
                    val ptNorm = ExerciseCategoryResolver.normalizeText(ex.namePt)
                    val enNorm = ExerciseCategoryResolver.normalizeText(ex.nameEn)
                    if (ptNorm.isNotEmpty() && ptNorm !in catalogByNormalizedName) catalogByNormalizedName[ptNorm] = ex.id
                    if (enNorm.isNotEmpty() && enNorm !in catalogByNormalizedName) catalogByNormalizedName[enNorm] = ex.id
                }
            }
            payload.workoutExercises.forEach { we ->
                val newSessionId = sessionIdRemap[we.sessionId] ?: return@forEach
                val resolvedExId = we.exerciseId?.let { exerciseIdRemap[it] }
                    ?: catalogByNormalizedName[ExerciseCategoryResolver.normalizeText(we.exerciseNameSnapshot)]
                val newId = backupDao.insertWorkoutExercise(
                    we.copy(
                        id = 0,
                        sessionId = newSessionId,
                        exerciseId = resolvedExId,
                    )
                )
                workoutExerciseIdRemap[we.id] = newId
            }
            val remappedSets = payload.workoutSets.mapNotNull { s ->
                val newWeId = workoutExerciseIdRemap[s.workoutExerciseId] ?: return@mapNotNull null
                s.copy(id = 0, workoutExerciseId = newWeId)
            }
            if (remappedSets.isNotEmpty()) {
                backupDao.insertWorkoutSets(remappedSets)
            }

            // 6. Dor e descanso
            val remappedRecovery = payload.recoveryLogs.map { log ->
                log.copy(
                    id = 0,
                    sessionId = log.sessionId?.let { sessionIdRemap[it] },
                )
            }
            if (remappedRecovery.isNotEmpty()) {
                backupDao.insertRecoveryLogs(remappedRecovery)
            }

            // 7. Receitas e planner de dieta
            val recipeIdRemap = mutableMapOf<Long, Long>()
            payload.recipes.forEach { r ->
                val newId = backupDao.insertRecipe(r.copy(id = 0))
                recipeIdRemap[r.id] = newId
            }
            val remappedIngredients = payload.recipeIngredients.mapNotNull { ri ->
                val newRecipeId = recipeIdRemap[ri.recipeId] ?: return@mapNotNull null
                ri.copy(
                    id = 0,
                    recipeId = newRecipeId,
                    foodId = ri.foodId?.let { foodIdRemap[it] },
                )
            }
            if (remappedIngredients.isNotEmpty()) {
                backupDao.insertRecipeIngredients(remappedIngredients)
            }
            val remappedMeals = payload.mealPlanEntries.map { m ->
                m.copy(
                    id = 0,
                    foodId = m.foodId?.let { foodIdRemap[it] },
                    recipeId = m.recipeId?.let { recipeIdRemap[it] },
                )
            }
            if (remappedMeals.isNotEmpty()) {
                backupDao.insertMealPlanEntries(remappedMeals)
            }

            // 8. Corridas e planner de corrida
            if (payload.runSessions.isNotEmpty()) {
                backupDao.insertRunSessions(payload.runSessions.map { it.copy(id = 0) })
            }
            if (payload.runPlanEntries.isNotEmpty()) {
                backupDao.insertRunPlanEntries(payload.runPlanEntries.map { it.copy(id = 0) })
            }

            // 9. Calendário e semanas de deload
            if (payload.calendarEvents.isNotEmpty()) {
                backupDao.insertCalendarEvents(
                    payload.calendarEvents.map { ev ->
                        ev.copy(
                            id = 0,
                            linkedRoutineId = ev.linkedRoutineId?.let { routineIdRemap[it] },
                        )
                    }
                )
            }
            if (payload.deloadWeeks.isNotEmpty()) {
                backupDao.insertDeloadWeeks(payload.deloadWeeks)
            }

            // 10. Medidas corporais, métricas personalizadas e histórico diário de passos
            if (payload.bodyMeasurements.isNotEmpty()) {
                backupDao.insertBodyMeasurements(payload.bodyMeasurements.map { it.copy(id = 0) })
            }
            val customMetricIdRemap = mutableMapOf<Long, Long>()
            payload.customBodyMetrics.forEach { metric ->
                val newId = backupDao.insertCustomBodyMetric(metric.copy(id = 0))
                customMetricIdRemap[metric.id] = newId
            }
            val remappedCustomValues = payload.customBodyMetricValues.mapNotNull { value ->
                val newMetricId = customMetricIdRemap[value.metricId] ?: return@mapNotNull null
                value.copy(id = 0, metricId = newMetricId)
            }
            if (remappedCustomValues.isNotEmpty()) {
                backupDao.insertCustomBodyMetricValues(remappedCustomValues)
            }
            if (payload.dailySteps.isNotEmpty()) {
                backupDao.insertDailySteps(payload.dailySteps)
            }
        }
    }

    // =========================================================================
    // Estações 8 e 8B: Medidas Corporais, Histórico Completo e Retrospectiva
    // =========================================================================

    fun observeBodyMeasurements(): Flow<List<BodyMeasurementEntity>> =
        bodyMeasurementDao.observeAllEntries()

    suspend fun saveBodyMeasurement(entry: BodyMeasurementEntity): Long {
        return if (entry.id == 0L) {
            bodyMeasurementDao.insertEntry(entry)
        } else {
            bodyMeasurementDao.updateEntry(entry)
            entry.id
        }
    }

    suspend fun deleteBodyMeasurement(id: Long) {
        bodyMeasurementDao.deleteEntryById(id)
    }

    fun observeCustomBodyMetrics(): Flow<List<CustomBodyMetricEntity>> =
        bodyMeasurementDao.observeCustomMetrics()

    fun observeCustomBodyMetricValues(): Flow<List<CustomBodyMetricValueEntity>> =
        bodyMeasurementDao.observeAllCustomValues()

    suspend fun saveCustomBodyMetric(
        id: Long = 0L,
        name: String,
        unit: String,
        notes: String = "",
    ): Long {
        val entity = CustomBodyMetricEntity(
            id = id,
            name = name.trim(),
            unit = unit.trim().ifBlank { "cm" },
            notes = notes.trim(),
        )
        return if (id == 0L) {
            bodyMeasurementDao.insertCustomMetric(entity)
        } else {
            bodyMeasurementDao.updateCustomMetric(entity)
            id
        }
    }

    suspend fun deleteCustomBodyMetric(id: Long) {
        bodyMeasurementDao.deleteCustomMetricById(id)
    }

    suspend fun saveCustomBodyMetricValue(
        id: Long = 0L,
        metricId: Long,
        dateIso: String,
        value: Double,
        notes: String = "",
    ): Long {
        val entity = CustomBodyMetricValueEntity(
            id = id,
            metricId = metricId,
            dateIso = dateIso.trim(),
            recordedAt = System.currentTimeMillis(),
            value = value,
            notes = notes.trim(),
        )
        return if (id == 0L) {
            bodyMeasurementDao.insertCustomValue(entity)
        } else {
            bodyMeasurementDao.updateCustomValue(entity)
            id
        }
    }

    suspend fun deleteCustomBodyMetricValue(id: Long) {
        bodyMeasurementDao.deleteCustomValueById(id)
    }

    fun observeAllTimeWorkoutHistory(): Flow<Pair<AllTimeWorkoutStats, List<SessionHistoryItem>>> {
        return combine(
            workoutDao.observeCompletedSessionsSummary(),
            workoutDao.observeFinishedWorkingSets(),
            workoutDao.observeFinishedSessionExerciseSearchRows(),
            recoveryLogDao.observeAll(),
        ) { sessions, sets, exRows, recovery ->
            WorkoutHistoryCalculator.calculateAllTimeStatsAndItems(
                completedSessions = sessions,
                finishedWorkingSets = sets,
                sessionExercises = exRows,
                recoveryLogs = recovery,
            )
        }
    }

    fun observeYearReview(targetYear: Int): Flow<YearReviewSummary> {
        val workoutsFlow = combine(
            workoutDao.observeCompletedSessionsSummary(),
            workoutDao.observeFinishedWorkingSets(),
            observeWeightUnit(),
        ) { sessions, sets, unit -> Triple(sessions, sets, unit) }

        val lifestyleFlow = combine(
            dailyStepDao.observeAll(),
            runDao.observeRunSessions(),
            progressionLadderDao.observeAllSteps(),
            calendarDao.observeAllDeloadWeeks(),
        ) { steps, runs, calSteps, deloads ->
            YearReviewLifestyleInputs(steps, runs, calSteps, deloads)
        }

        return combine(workoutsFlow, lifestyleFlow) { (sessions, sets, unit), life ->
            YearReviewCalculator.calculate(
                targetYear = targetYear,
                completedSessions = sessions,
                finishedWorkingSets = sets,
                dailySteps = life.dailySteps,
                runSessions = life.runSessions,
                progressionSteps = life.progressionSteps,
                deloadWeeks = life.deloadWeeks,
                weightUnit = unit,
            )
        }
    }
}

private data class YearReviewLifestyleInputs(
    val dailySteps: List<DailyStepEntity>,
    val runSessions: List<RunSessionEntity>,
    val progressionSteps: List<ProgressionStepEntity>,
    val deloadWeeks: List<DeloadWeekEntity>,
)

data class AppSettingsState(
    val moduleDietEnabled: Boolean = true,
    val moduleRunningEnabled: Boolean = true,
    val moduleCalendarEnabled: Boolean = true,
    val dashboardShowStreak: Boolean = true,
    val dashboardShowWeeklyWorkouts: Boolean = true,
    val dashboardShowRecentHistory: Boolean = true,
    val keepScreenOnDuringWorkout: Boolean = false,
    val autoBackupFolderUri: String? = null,
    val lastAutoBackupAt: Long? = null,
    val lastAutoBackupError: String? = null,
)

data class DailyStepStorageSnapshot(
    val dateIso: String?,
    val baselineSensorSteps: Long?,
    val accumulatedBeforeReboot: Int,
    val savedTodaySteps: Int,
)
