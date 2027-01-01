package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseEntity
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.ProgressionLadderEntity
import com.biofit.health.data.entity.ProgressionStepEntity
import com.biofit.health.data.entity.RecipeEntity
import com.biofit.health.data.entity.RecipeIngredientEntity
import com.biofit.health.data.entity.RecoveryLogEntity
import com.biofit.health.data.entity.RoutineEntity
import com.biofit.health.data.entity.RoutineExerciseEntity
import com.biofit.health.data.entity.RoutineSetEntity
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.UserPreferenceEntity
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSessionEntity
import com.biofit.health.data.entity.WorkoutSetEntity

/**
 * DAO centralizado para operações de backup completo, restauração transacional e exportação CSV.
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM user_preferences")
    suspend fun getAllPreferences(): List<UserPreferenceEntity>

    @Query("SELECT * FROM exercises")
    suspend fun getAllExercises(): List<ExerciseEntity>

    @Query("SELECT * FROM routines")
    suspend fun getAllRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_exercises")
    suspend fun getAllRoutineExercises(): List<RoutineExerciseEntity>

    @Query("SELECT * FROM routine_sets ORDER BY routineExerciseId ASC, setIndex ASC")
    suspend fun getAllRoutineSets(): List<RoutineSetEntity>

    @Query("SELECT * FROM progression_ladders")
    suspend fun getAllProgressionLadders(): List<ProgressionLadderEntity>

    @Query("SELECT * FROM progression_steps")
    suspend fun getAllProgressionSteps(): List<ProgressionStepEntity>

    @Query("SELECT * FROM workout_sessions ORDER BY startedAt ASC")
    suspend fun getAllWorkoutSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_exercises ORDER BY sessionId ASC, position ASC")
    suspend fun getAllWorkoutExercises(): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_sets ORDER BY workoutExerciseId ASC, setNumber ASC")
    suspend fun getAllWorkoutSets(): List<WorkoutSetEntity>

    @Query("SELECT * FROM recovery_logs ORDER BY recordedAt ASC")
    suspend fun getAllRecoveryLogs(): List<RecoveryLogEntity>

    @Query("SELECT * FROM foods WHERE isCustom = 1")
    suspend fun getCustomFoods(): List<FoodEntity>

    @Query("SELECT * FROM foods")
    suspend fun getAllFoods(): List<FoodEntity>

    @Query("SELECT * FROM recipes")
    suspend fun getAllRecipes(): List<RecipeEntity>

    @Query("SELECT * FROM recipe_ingredients")
    suspend fun getAllRecipeIngredients(): List<RecipeIngredientEntity>

    @Query("SELECT * FROM meal_plan_entries")
    suspend fun getAllMealPlanEntries(): List<MealPlanEntryEntity>

    @Query("SELECT * FROM run_sessions")
    suspend fun getAllRunSessions(): List<RunSessionEntity>

    @Query("SELECT * FROM run_plan_entries")
    suspend fun getAllRunPlanEntries(): List<RunPlanEntryEntity>

    @Query("SELECT * FROM calendar_events")
    suspend fun getAllCalendarEvents(): List<CalendarEventEntity>

    @Query("SELECT * FROM deload_weeks")
    suspend fun getAllDeloadWeeks(): List<DeloadWeekEntity>

    @Query("SELECT * FROM body_measurement_entries ORDER BY dateIso ASC, recordedAt ASC")
    suspend fun getAllBodyMeasurements(): List<BodyMeasurementEntity>

    @Query("SELECT * FROM custom_body_metrics ORDER BY id ASC")
    suspend fun getAllCustomBodyMetrics(): List<CustomBodyMetricEntity>

    @Query("SELECT * FROM custom_body_metric_values ORDER BY dateIso ASC, recordedAt ASC")
    suspend fun getAllCustomBodyMetricValues(): List<CustomBodyMetricValueEntity>

    @Query("SELECT * FROM daily_steps ORDER BY dateIso ASC")
    suspend fun getAllDailySteps(): List<DailyStepEntity>

    // --- Limpeza controlada para restauração completa (mantém catálogo base) ---

    @Query("DELETE FROM workout_sets")
    suspend fun clearWorkoutSets()

    @Query("DELETE FROM workout_exercises")
    suspend fun clearWorkoutExercises()

    @Query("DELETE FROM workout_sessions")
    suspend fun clearWorkoutSessions()

    @Query("DELETE FROM routine_sets")
    suspend fun clearRoutineSets()

    @Query("DELETE FROM routine_exercises")
    suspend fun clearRoutineExercises()

    @Query("DELETE FROM routines")
    suspend fun clearRoutines()

    @Query("DELETE FROM progression_steps")
    suspend fun clearProgressionSteps()

    @Query("DELETE FROM progression_ladders")
    suspend fun clearProgressionLadders()

    @Query("DELETE FROM recovery_logs")
    suspend fun clearRecoveryLogs()

    @Query("DELETE FROM meal_plan_entries")
    suspend fun clearMealPlanEntries()

    @Query("DELETE FROM recipe_ingredients")
    suspend fun clearRecipeIngredients()

    @Query("DELETE FROM recipes")
    suspend fun clearRecipes()

    @Query("DELETE FROM foods WHERE isCustom = 1")
    suspend fun clearCustomFoods()

    @Query("DELETE FROM exercises WHERE isCustom = 1")
    suspend fun clearCustomExercises()

    @Query("DELETE FROM run_sessions")
    suspend fun clearRunSessions()

    @Query("DELETE FROM run_plan_entries")
    suspend fun clearRunPlanEntries()

    @Query("DELETE FROM calendar_events")
    suspend fun clearCalendarEvents()

    @Query("DELETE FROM deload_weeks")
    suspend fun clearDeloadWeeks()

    @Query("DELETE FROM custom_body_metric_values")
    suspend fun clearCustomBodyMetricValues()

    @Query("DELETE FROM custom_body_metrics")
    suspend fun clearCustomBodyMetrics()

    @Query("DELETE FROM body_measurement_entries")
    suspend fun clearBodyMeasurements()

    @Query("DELETE FROM daily_steps")
    suspend fun clearDailySteps()

    @Query("DELETE FROM user_preferences")
    suspend fun clearPreferences()

    // --- Inserções em lote para restauração ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreferences(items: List<UserPreferenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(item: ExerciseEntity): Long

    @Query(
        """
        UPDATE exercises
        SET minIncrementKg = :minIncrementKg,
            isArchived = :isArchived,
            isFavorite = :isFavorite,
            tags = :tags,
            technicalNotes = :technicalNotes
        WHERE externalId = :externalId
        """
    )
    suspend fun updateCatalogExerciseMeta(
        externalId: String,
        minIncrementKg: Double?,
        isArchived: Boolean,
        isFavorite: Boolean = false,
        tags: String = "",
        technicalNotes: String = "",
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(item: RoutineEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercise(item: RoutineExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercises(items: List<RoutineExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineSets(items: List<RoutineSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgressionLadder(item: ProgressionLadderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgressionSteps(items: List<ProgressionStepEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutSession(item: WorkoutSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutExercise(item: WorkoutExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutSets(items: List<WorkoutSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecoveryLogs(items: List<RecoveryLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFood(item: FoodEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipe(item: RecipeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipeIngredients(items: List<RecipeIngredientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealPlanEntries(items: List<MealPlanEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRunSessions(items: List<RunSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRunPlanEntries(items: List<RunPlanEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalendarEvents(items: List<CalendarEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeloadWeeks(items: List<DeloadWeekEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBodyMeasurements(items: List<BodyMeasurementEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomBodyMetric(item: CustomBodyMetricEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomBodyMetricValues(items: List<CustomBodyMetricValueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailySteps(items: List<DailyStepEntity>)
}
