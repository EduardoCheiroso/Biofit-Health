package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.ProgressionLadderEntity
import com.biofit.health.data.entity.ProgressionStepEntity
import kotlinx.coroutines.flow.Flow

data class ProgressionLadderSummary(
    val id: Long,
    val externalKey: String?,
    val name: String,
    val description: String,
    val primaryMuscleGroupId: String,
    val primaryMuscleNamePt: String,
    val defaultTrackingType: String,
    val isCustom: Boolean,
    val stepCount: Int,
    val completedStepCount: Int,
) {
    val trackingTypeEnum: ExerciseTrackingType
        get() = ExerciseTrackingType.fromName(defaultTrackingType)
}

data class ProgressionStepDetail(
    val id: Long,
    val ladderId: Long,
    val stepOrder: Int,
    val title: String,
    val targetHint: String,
    val trackingType: String,
    val exerciseId: Long?,
    val exerciseNamePt: String?,
    val isCompleted: Boolean,
    val notes: String,
) {
    val trackingTypeEnum: ExerciseTrackingType
        get() = ExerciseTrackingType.fromName(trackingType)
}

@Dao
interface ProgressionLadderDao {
    @Query(
        """
        SELECT l.id, l.externalKey, l.name, l.description, l.primaryMuscleGroupId,
               m.namePt AS primaryMuscleNamePt, l.defaultTrackingType, l.isCustom,
               COUNT(s.id) AS stepCount,
               COALESCE(SUM(CASE WHEN s.isCompleted = 1 THEN 1 ELSE 0 END), 0) AS completedStepCount
        FROM progression_ladders l
        INNER JOIN muscle_groups m ON m.id = l.primaryMuscleGroupId
        LEFT JOIN progression_steps s ON s.ladderId = l.id
        GROUP BY l.id
        ORDER BY l.isCustom DESC, l.name ASC
        """
    )
    fun observeLadders(): Flow<List<ProgressionLadderSummary>>

    @Query(
        """
        SELECT s.id, s.ladderId, s.stepOrder, s.title, s.targetHint, s.trackingType,
               s.exerciseId, e.namePt AS exerciseNamePt, s.isCompleted, s.notes
        FROM progression_steps s
        LEFT JOIN exercises e ON e.id = s.exerciseId
        WHERE s.ladderId = :ladderId
        ORDER BY s.stepOrder ASC
        """
    )
    fun observeSteps(ladderId: Long): Flow<List<ProgressionStepDetail>>

    @Query("SELECT COUNT(*) FROM progression_ladders")
    suspend fun countLadders(): Int

    @Query("SELECT * FROM progression_ladders WHERE id = :ladderId LIMIT 1")
    suspend fun getLadderById(ladderId: Long): ProgressionLadderEntity?

    @Query("SELECT * FROM progression_ladders WHERE externalKey = :key LIMIT 1")
    suspend fun getLadderByExternalKey(key: String): ProgressionLadderEntity?

    @Query("SELECT * FROM progression_steps ORDER BY ladderId ASC, stepOrder ASC")
    fun observeAllSteps(): Flow<List<ProgressionStepEntity>>

    @Query("SELECT * FROM progression_steps WHERE ladderId = :ladderId ORDER BY stepOrder ASC")
    suspend fun getStepsOnce(ladderId: Long): List<ProgressionStepEntity>

    @Query("SELECT * FROM progression_steps WHERE id = :stepId LIMIT 1")
    suspend fun getStepById(stepId: Long): ProgressionStepEntity?

    @Query("SELECT * FROM progression_steps WHERE exerciseId = :exerciseId ORDER BY ladderId ASC, stepOrder ASC LIMIT 1")
    suspend fun findStepByExerciseId(exerciseId: Long): ProgressionStepEntity?

    @Query(
        """
        SELECT * FROM progression_steps
        WHERE ladderId = :ladderId AND stepOrder > :currentStepOrder
        ORDER BY stepOrder ASC
        LIMIT 1
        """
    )
    suspend fun findNextStep(ladderId: Long, currentStepOrder: Int): ProgressionStepEntity?

    @Query("SELECT COALESCE(MAX(stepOrder), -1) + 1 FROM progression_steps WHERE ladderId = :ladderId")
    suspend fun getNextStepOrder(ladderId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLadder(ladder: ProgressionLadderEntity): Long

    @Update
    suspend fun updateLadder(ladder: ProgressionLadderEntity)

    @Query("UPDATE progression_ladders SET updatedAt = :timestamp WHERE id = :ladderId")
    suspend fun touchLadder(ladderId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM progression_ladders WHERE id = :ladderId")
    suspend fun deleteLadderById(ladderId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: ProgressionStepEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<ProgressionStepEntity>)

    @Update
    suspend fun updateStep(step: ProgressionStepEntity)

    @Query("DELETE FROM progression_steps WHERE id = :stepId")
    suspend fun deleteStepById(stepId: Long)
}
