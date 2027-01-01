package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSessionEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

data class RecordedSetEntry(
    val setId: Long,
    val sessionId: Long = 0L,
    val exerciseId: Long?,
    val exerciseNameSnapshot: String,
    val trackingTypeSnapshot: String,
    val muscleGroupNamePt: String? = null,
    val weightKg: Double?,
    val assistanceKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
    val isWarmup: Boolean,
    val recordedAt: Long,
    val sessionStartedAt: Long,
) {
    val trackingTypeEnum: ExerciseTrackingType
        get() = ExerciseTrackingType.fromName(trackingTypeSnapshot)

    val effectiveTimestamp: Long
        get() = if (recordedAt > 0L) recordedAt else sessionStartedAt
}

data class CompletedSessionSummary(
    val id: Long,
    val routineNameSnapshot: String,
    val startedAt: Long,
    val finishedAt: Long,
    val notes: String,
    val exerciseCount: Int,
    val workingSetCount: Int,
)

data class PreviousSetSummary(
    val sessionId: Long,
    val setNumber: Int,
    val weightKg: Double?,
    val assistanceKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
    val isWarmup: Boolean,
    val isDropSet: Boolean,
    val trackingTypeSnapshot: String,
)

data class HistoricalProgressionSetRow(
    val sessionId: Long,
    val sessionStartedAt: Long,
    val hadPain: Boolean,
    val weightKg: Double?,
    val assistanceKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
    val isWarmup: Boolean,
    val reachedFailure: Boolean,
)

data class SessionExerciseSearchRow(
    val sessionId: Long,
    val exerciseNameSnapshot: String,
    val hadPain: Boolean,
)

data class SwimmingRecordRow(
    val setId: Long,
    val sessionId: Long,
    val exerciseId: Long?,
    val exerciseNameSnapshot: String,
    val distanceMeters: Int?,
    val durationSeconds: Int?,
    val recordedAt: Long,
    val sessionStartedAt: Long,
    val notes: String,
) {
    val effectiveTimestamp: Long
        get() = if (recordedAt > 0L) recordedAt else sessionStartedAt
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout_sessions ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSessionById(sessionId: Long): Flow<WorkoutSessionEntity?>

    @Query(
        """
        SELECT s.id AS id,
               s.routineNameSnapshot AS routineNameSnapshot,
               s.startedAt AS startedAt,
               s.finishedAt AS finishedAt,
               s.notes AS notes,
               (SELECT COUNT(*) FROM workout_exercises we WHERE we.sessionId = s.id) AS exerciseCount,
               (SELECT COUNT(*)
                FROM workout_sets ws
                INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
                WHERE we.sessionId = s.id AND ws.isCompleted = 1 AND ws.isWarmup = 0) AS workingSetCount
        FROM workout_sessions s
        WHERE s.finishedAt IS NOT NULL
        ORDER BY s.startedAt DESC, s.id DESC
        """
    )
    fun observeCompletedSessionsSummary(): Flow<List<CompletedSessionSummary>>

    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sessionId ORDER BY position ASC")
    fun observeSessionExercises(sessionId: Long): Flow<List<WorkoutExerciseEntity>>

    @Query(
        """
        SELECT we.sessionId AS sessionId,
               we.exerciseNameSnapshot AS exerciseNameSnapshot,
               we.hadPain AS hadPain
        FROM workout_exercises we
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        WHERE s.finishedAt IS NOT NULL
        """
    )
    fun observeFinishedSessionExerciseSearchRows(): Flow<List<SessionExerciseSearchRow>>

    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sessionId ORDER BY position ASC")
    suspend fun getSessionExercisesOnce(sessionId: Long): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises WHERE id = :id LIMIT 1")
    suspend fun getWorkoutExerciseById(id: Long): WorkoutExerciseEntity?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM workout_exercises WHERE sessionId = :sessionId")
    suspend fun getNextExercisePosition(sessionId: Long): Int

    @Query(
        """
        SELECT ws.*
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        WHERE we.sessionId = :sessionId
        ORDER BY we.position ASC, ws.setNumber ASC, ws.id ASC
        """
    )
    fun observeSessionSets(sessionId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets WHERE workoutExerciseId = :workoutExerciseId ORDER BY setNumber ASC, id ASC")
    suspend fun getSetsForWorkoutExerciseOnce(workoutExerciseId: Long): List<WorkoutSetEntity>

    @Query(
        """
        SELECT ws.*
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        WHERE we.sessionId = :sessionId
        ORDER BY we.position ASC, ws.setNumber ASC, ws.id ASC
        """
    )
    suspend fun getSetsForSessionOnce(sessionId: Long): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE id = :setId LIMIT 1")
    suspend fun getSetById(setId: Long): WorkoutSetEntity?

    @Query(
        """
        SELECT ws.id AS setId,
               s.id AS sessionId,
               we.exerciseId AS exerciseId,
               we.exerciseNameSnapshot AS exerciseNameSnapshot,
               ws.reps AS distanceMeters,
               ws.durationSeconds AS durationSeconds,
               ws.recordedAt AS recordedAt,
               s.startedAt AS sessionStartedAt,
               CASE WHEN TRIM(we.notes) != '' THEN we.notes ELSE s.notes END AS notes
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        LEFT JOIN exercises e ON e.id = we.exerciseId
        WHERE ws.isCompleted = 1
          AND (
              e.tags LIKE '%Natação%'
              OR e.externalId LIKE 'biofit_swim_%'
              OR e.externalId LIKE 'biofit_taf_swim_%'
              OR e.externalId = 'biofit_taf_water_treading'
          )
        ORDER BY CASE WHEN ws.recordedAt > 0 THEN ws.recordedAt ELSE s.startedAt END DESC, ws.id DESC
        """
    )
    fun observeSwimmingRecords(): Flow<List<SwimmingRecordRow>>

    @Query(
        """
        SELECT ws.id AS setId,
               s.id AS sessionId,
               we.exerciseId AS exerciseId,
               we.exerciseNameSnapshot AS exerciseNameSnapshot,
               we.trackingTypeSnapshot AS trackingTypeSnapshot,
               mg.namePt AS muscleGroupNamePt,
               ws.weightKg AS weightKg,
               ws.assistanceKg AS assistanceKg,
               ws.reps AS reps,
               ws.durationSeconds AS durationSeconds,
               ws.isWarmup AS isWarmup,
               ws.recordedAt AS recordedAt,
               s.startedAt AS sessionStartedAt
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        LEFT JOIN exercises e ON e.id = we.exerciseId
        LEFT JOIN muscle_groups mg ON mg.id = e.primaryMuscleGroupId
        WHERE ws.isCompleted = 1 AND ws.isWarmup = 0
        ORDER BY ws.id DESC
        """
    )
    fun observeCompletedSets(): Flow<List<RecordedSetEntry>>

    @Query(
        """
        SELECT ws.id AS setId,
               s.id AS sessionId,
               we.exerciseId AS exerciseId,
               we.exerciseNameSnapshot AS exerciseNameSnapshot,
               we.trackingTypeSnapshot AS trackingTypeSnapshot,
               mg.namePt AS muscleGroupNamePt,
               ws.weightKg AS weightKg,
               ws.assistanceKg AS assistanceKg,
               ws.reps AS reps,
               ws.durationSeconds AS durationSeconds,
               ws.isWarmup AS isWarmup,
               ws.recordedAt AS recordedAt,
               s.startedAt AS sessionStartedAt
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        LEFT JOIN exercises e ON e.id = we.exerciseId
        LEFT JOIN muscle_groups mg ON mg.id = e.primaryMuscleGroupId
        WHERE s.finishedAt IS NOT NULL AND ws.isCompleted = 1 AND ws.isWarmup = 0
        ORDER BY s.startedAt ASC, ws.id ASC
        """
    )
    fun observeFinishedWorkingSets(): Flow<List<RecordedSetEntry>>

    @Query(
        """
        SELECT ws.id AS setId,
               s.id AS sessionId,
               we.exerciseId AS exerciseId,
               we.exerciseNameSnapshot AS exerciseNameSnapshot,
               we.trackingTypeSnapshot AS trackingTypeSnapshot,
               mg.namePt AS muscleGroupNamePt,
               ws.weightKg AS weightKg,
               ws.assistanceKg AS assistanceKg,
               ws.reps AS reps,
               ws.durationSeconds AS durationSeconds,
               ws.isWarmup AS isWarmup,
               ws.recordedAt AS recordedAt,
               s.startedAt AS sessionStartedAt
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        LEFT JOIN exercises e ON e.id = we.exerciseId
        LEFT JOIN muscle_groups mg ON mg.id = e.primaryMuscleGroupId
        WHERE ws.isCompleted = 1 AND ws.isWarmup = 0
          AND ws.id != :excludeSetId
          AND (
              (:exerciseId IS NOT NULL AND we.exerciseId = :exerciseId)
              OR (:exerciseId IS NULL AND we.exerciseNameSnapshot = :exerciseName)
          )
        ORDER BY ws.id DESC
        """
    )
    suspend fun getCompletedSetsForExerciseExcluding(
        exerciseId: Long?,
        exerciseName: String,
        excludeSetId: Long = -1L,
    ): List<RecordedSetEntry>

    @Query(
        """
        SELECT s.id AS sessionId,
               ws.setNumber AS setNumber,
               ws.weightKg AS weightKg,
               ws.assistanceKg AS assistanceKg,
               ws.reps AS reps,
               ws.durationSeconds AS durationSeconds,
               ws.isWarmup AS isWarmup,
               ws.isDropSet AS isDropSet,
               we.trackingTypeSnapshot AS trackingTypeSnapshot
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        WHERE s.finishedAt IS NOT NULL
          AND s.id != :currentSessionId
          AND ws.isCompleted = 1
          AND (
              (:exerciseId IS NOT NULL AND we.exerciseId = :exerciseId)
              OR (:exerciseId IS NULL AND we.exerciseNameSnapshot = :exerciseName)
          )
        ORDER BY s.finishedAt DESC, ws.setNumber ASC
        """
    )
    suspend fun getHistoricalCompletedSetsForExercise(
        exerciseId: Long?,
        exerciseName: String,
        currentSessionId: Long,
    ): List<PreviousSetSummary>

    @Query(
        """
        SELECT s.id AS sessionId,
               s.startedAt AS sessionStartedAt,
               we.hadPain AS hadPain,
               ws.weightKg AS weightKg,
               ws.assistanceKg AS assistanceKg,
               ws.reps AS reps,
               ws.durationSeconds AS durationSeconds,
               ws.isWarmup AS isWarmup,
               ws.reachedFailure AS reachedFailure
        FROM workout_sets ws
        INNER JOIN workout_exercises we ON we.id = ws.workoutExerciseId
        INNER JOIN workout_sessions s ON s.id = we.sessionId
        WHERE s.finishedAt IS NOT NULL
          AND s.id != :currentSessionId
          AND ws.isCompleted = 1
          AND (
              (:exerciseId IS NOT NULL AND we.exerciseId = :exerciseId)
              OR (:exerciseId IS NULL AND we.exerciseNameSnapshot = :exerciseName)
          )
        ORDER BY s.startedAt DESC, ws.setNumber ASC
        """
    )
    suspend fun getCompletedHistorySetsForProgression(
        exerciseId: Long?,
        exerciseName: String,
        currentSessionId: Long,
    ): List<HistoricalProgressionSetRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutExercise(item: WorkoutExerciseEntity): Long

    @Update
    suspend fun updateWorkoutExercise(item: WorkoutExerciseEntity)

    @Query("SELECT * FROM workout_exercises WHERE exerciseId IS NULL")
    suspend fun getUnlinkedWorkoutExercisesOnce(): List<WorkoutExerciseEntity>

    @Query("UPDATE workout_exercises SET exerciseId = :exerciseId WHERE id = :workoutExerciseId")
    suspend fun updateWorkoutExerciseLink(workoutExerciseId: Long, exerciseId: Long)

    @Query("DELETE FROM workout_exercises WHERE id = :workoutExerciseId")
    suspend fun deleteWorkoutExerciseById(workoutExerciseId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    @Query("DELETE FROM workout_sets WHERE id = :setId")
    suspend fun deleteSetById(setId: Long)

    @Query(
        """
        DELETE FROM workout_sets
        WHERE workoutExerciseId IN (
            SELECT id FROM workout_exercises WHERE sessionId = :sessionId
        ) AND isCompleted = 0
        """
    )
    suspend fun deleteIncompleteSetsForSession(sessionId: Long)
}
