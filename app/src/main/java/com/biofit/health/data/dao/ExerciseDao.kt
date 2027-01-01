package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.ExerciseEntity
import com.biofit.health.data.entity.ExerciseTrackingType
import kotlinx.coroutines.flow.Flow

data class ExerciseWithMuscle(
    val id: Long,
    val externalId: String?,
    val namePt: String,
    val nameEn: String,
    val primaryMuscleGroupId: String,
    val primaryMuscleNamePt: String,
    val secondaryMusclesPt: String,
    val equipmentPt: String,
    val categoryPt: String,
    val trackingType: String,
    val minIncrementKg: Double?,
    val instructions: String,
    val technicalNotes: String = "",
    val isFavorite: Boolean = false,
    val tags: String = "",
    val isCustom: Boolean,
    val isArchived: Boolean,
) {
    val trackingTypeEnum: ExerciseTrackingType
        get() = ExerciseTrackingType.fromName(trackingType)

    val tagList: List<String>
        get() = tags.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
}

@Dao
interface ExerciseDao {
    @Query(
        """
        SELECT e.id, e.externalId, e.namePt, e.nameEn, e.primaryMuscleGroupId,
               m.namePt AS primaryMuscleNamePt, e.secondaryMusclesPt,
               e.equipmentPt, e.categoryPt, e.trackingType, e.minIncrementKg, e.instructions,
               e.technicalNotes, e.isFavorite, e.tags,
               e.isCustom, e.isArchived
        FROM exercises e
        INNER JOIN muscle_groups m ON m.id = e.primaryMuscleGroupId
        WHERE e.isArchived = 0
        ORDER BY e.isFavorite DESC, e.isCustom DESC, e.namePt ASC
        """
    )
    fun observeActiveExercises(): Flow<List<ExerciseWithMuscle>>

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE externalId = :externalId LIMIT 1")
    suspend fun getByExternalId(externalId: String): ExerciseEntity?

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM exercises WHERE externalId LIKE :prefix || '%'")
    suspend fun countByExternalPrefix(prefix: String): Int

    @Query("SELECT * FROM exercises WHERE externalId LIKE :prefix || '%'")
    suspend fun getByExternalPrefix(prefix: String): List<ExerciseEntity>

    @Query("SELECT COUNT(*) FROM exercises WHERE trackingType != 'WEIGHT_REPS'")
    suspend fun countNonDefaultTrackingType(): Int

    @Query(
        """
        UPDATE exercises
        SET trackingType = :trackingType
        WHERE externalId = :externalId AND isCustom = 0 AND trackingType = 'WEIGHT_REPS'
        """
    )
    suspend fun updateTrackingTypeByExternalId(externalId: String, trackingType: String)

    @Query("SELECT COUNT(*) FROM workout_exercises WHERE exerciseId = :exerciseId")
    suspend fun countHistoryEntries(exerciseId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exercise: ExerciseEntity): Long

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Query("UPDATE exercises SET minIncrementKg = :minIncrementKg WHERE id = :exerciseId")
    suspend fun updateMinIncrementKg(exerciseId: Long, minIncrementKg: Double?)

    @Query("UPDATE exercises SET isFavorite = :isFavorite WHERE id = :exerciseId")
    suspend fun updateFavorite(exerciseId: Long, isFavorite: Boolean)

    @Query("UPDATE exercises SET tags = :tags WHERE id = :exerciseId")
    suspend fun updateTags(exerciseId: Long, tags: String)

    @Query("UPDATE exercises SET primaryMuscleGroupId = :muscleGroupId WHERE id = :exerciseId")
    suspend fun updatePrimaryMuscleGroup(exerciseId: Long, muscleGroupId: String)

    @Query("UPDATE exercises SET isArchived = 1 WHERE id = :id")
    suspend fun archiveById(id: Long)

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: Long)
}
