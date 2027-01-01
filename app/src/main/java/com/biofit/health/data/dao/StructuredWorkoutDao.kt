package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StructuredWorkoutDao {
    @Query("SELECT * FROM structured_workouts ORDER BY updatedAt DESC, id DESC")
    fun observeAllWorkouts(): Flow<List<StructuredWorkoutEntity>>

    @Query("SELECT * FROM structured_workouts WHERE modality = :modality ORDER BY updatedAt DESC, id DESC")
    fun observeWorkoutsByModality(modality: String): Flow<List<StructuredWorkoutEntity>>

    @Query("SELECT * FROM structured_workouts WHERE id = :workoutId LIMIT 1")
    suspend fun getWorkoutById(workoutId: Long): StructuredWorkoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkout(workout: StructuredWorkoutEntity): Long

    @Update
    suspend fun updateWorkout(workout: StructuredWorkoutEntity)

    @Query("DELETE FROM structured_workouts WHERE id = :workoutId")
    suspend fun deleteWorkout(workoutId: Long)

    @Query("SELECT * FROM structured_workout_steps WHERE workoutId = :workoutId ORDER BY stepOrder ASC, id ASC")
    fun observeStepsForWorkout(workoutId: Long): Flow<List<StructuredWorkoutStepEntity>>

    @Query("SELECT * FROM structured_workout_steps WHERE workoutId = :workoutId ORDER BY stepOrder ASC, id ASC")
    suspend fun getStepsForWorkout(workoutId: Long): List<StructuredWorkoutStepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<StructuredWorkoutStepEntity>)

    @Query("DELETE FROM structured_workout_steps WHERE workoutId = :workoutId")
    suspend fun deleteStepsForWorkout(workoutId: Long)

    @Query("SELECT * FROM structured_workout_laps WHERE runSessionId = :runSessionId ORDER BY lapIndex ASC, id ASC")
    fun observeLapsForRunSession(runSessionId: Long): Flow<List<StructuredWorkoutLapEntity>>

    @Query("SELECT * FROM structured_workout_laps WHERE sessionTimestamp = :sessionTimestamp ORDER BY lapIndex ASC, id ASC")
    fun observeLapsForSessionTimestamp(sessionTimestamp: Long): Flow<List<StructuredWorkoutLapEntity>>

    @Query("SELECT * FROM structured_workout_laps WHERE modality = :modality ORDER BY sessionTimestamp DESC, lapIndex ASC")
    fun observeLapsByModality(modality: String): Flow<List<StructuredWorkoutLapEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLap(lap: StructuredWorkoutLapEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLaps(laps: List<StructuredWorkoutLapEntity>)

    @Query("DELETE FROM structured_workout_laps WHERE sessionTimestamp = :sessionTimestamp")
    suspend fun deleteLapsForSessionTimestamp(sessionTimestamp: Long)
}
