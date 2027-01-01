package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.RoutineEntity
import com.biofit.health.data.entity.RoutineExerciseEntity
import com.biofit.health.data.entity.RoutineSetEntity
import kotlinx.coroutines.flow.Flow

data class RoutineSummary(
    val id: Long,
    val name: String,
    val notes: String,
    val updatedAt: Long,
    val exerciseCount: Int,
)

data class RoutineExerciseDetail(
    val id: Long,
    val routineId: Long,
    val exerciseId: Long,
    val position: Int,
    val targetSets: Int,
    val targetRepsMin: Int,
    val targetRepsMax: Int,
    val targetDurationSeconds: Int?,
    val restSeconds: Int,
    val notes: String,
    val exerciseNamePt: String,
    val exerciseNameEn: String,
    val muscleNamePt: String,
    val equipmentPt: String,
    val trackingType: String,
    val isCustomExercise: Boolean,
) {
    val trackingTypeEnum: ExerciseTrackingType
        get() = ExerciseTrackingType.fromName(trackingType)
}

@Dao
interface RoutineDao {
    @Query(
        """
        SELECT r.id, r.name, r.notes, r.updatedAt,
               COUNT(re.id) AS exerciseCount
        FROM routines r
        LEFT JOIN routine_exercises re ON re.routineId = r.id
        WHERE r.isArchived = 0
        GROUP BY r.id
        ORDER BY r.name ASC
        """
    )
    fun observeActiveRoutines(): Flow<List<RoutineSummary>>

    @Query(
        """
        SELECT re.id, re.routineId, re.exerciseId, re.position,
               re.targetSets, re.targetRepsMin, re.targetRepsMax,
               re.targetDurationSeconds, re.restSeconds, re.notes,
               e.namePt AS exerciseNamePt, e.nameEn AS exerciseNameEn,
               m.namePt AS muscleNamePt, e.equipmentPt,
               e.trackingType, e.isCustom AS isCustomExercise
        FROM routine_exercises re
        INNER JOIN exercises e ON e.id = re.exerciseId
        INNER JOIN muscle_groups m ON m.id = e.primaryMuscleGroupId
        WHERE re.routineId = :routineId
        ORDER BY re.position ASC
        """
    )
    fun observeRoutineExercises(routineId: Long): Flow<List<RoutineExerciseDetail>>

    @Query("SELECT * FROM routines WHERE id = :routineId LIMIT 1")
    suspend fun getRoutineById(routineId: Long): RoutineEntity?

    @Query("SELECT * FROM routine_exercises WHERE routineId = :routineId ORDER BY position ASC")
    suspend fun getRoutineExercisesOnce(routineId: Long): List<RoutineExerciseEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM routine_exercises WHERE routineId = :routineId")
    suspend fun getNextPosition(routineId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Query("UPDATE routines SET updatedAt = :timestamp WHERE id = :routineId")
    suspend fun touchRoutine(routineId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM routines WHERE id = :routineId")
    suspend fun deleteRoutineById(routineId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercise(item: RoutineExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercises(items: List<RoutineExerciseEntity>)

    @Update
    suspend fun updateRoutineExercise(item: RoutineExerciseEntity)

    @Query("SELECT * FROM routine_exercises WHERE id = :id LIMIT 1")
    suspend fun getRoutineExerciseById(id: Long): RoutineExerciseEntity?

    @Query("DELETE FROM routine_exercises WHERE id = :id")
    suspend fun deleteRoutineExerciseById(id: Long)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteAllExercisesForRoutine(routineId: Long)

    // --- Séries planejadas na rotina (routine_sets) ---

    @Query(
        """
        SELECT rs.*
        FROM routine_sets rs
        INNER JOIN routine_exercises re ON re.id = rs.routineExerciseId
        WHERE re.routineId = :routineId
        ORDER BY re.position ASC, rs.setIndex ASC, rs.id ASC
        """
    )
    fun observeRoutineSetsForRoutine(routineId: Long): Flow<List<RoutineSetEntity>>

    @Query("SELECT * FROM routine_sets WHERE routineExerciseId = :routineExerciseId ORDER BY setIndex ASC, id ASC")
    suspend fun getRoutineSetsOnce(routineExerciseId: Long): List<RoutineSetEntity>

    @Query(
        """
        SELECT rs.*
        FROM routine_sets rs
        INNER JOIN routine_exercises re ON re.id = rs.routineExerciseId
        WHERE re.routineId = :routineId
        ORDER BY re.position ASC, rs.setIndex ASC, rs.id ASC
        """
    )
    suspend fun getRoutineSetsForRoutineOnce(routineId: Long): List<RoutineSetEntity>

    @Query("SELECT * FROM routine_sets WHERE id = :setId LIMIT 1")
    suspend fun getRoutineSetById(setId: Long): RoutineSetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineSet(item: RoutineSetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineSets(items: List<RoutineSetEntity>)

    @Update
    suspend fun updateRoutineSet(item: RoutineSetEntity)

    @Query("DELETE FROM routine_sets WHERE id = :setId")
    suspend fun deleteRoutineSetById(setId: Long)

    @Query("DELETE FROM routine_sets WHERE routineExerciseId = :routineExerciseId")
    suspend fun deleteSetsForRoutineExercise(routineExerciseId: Long)
}
