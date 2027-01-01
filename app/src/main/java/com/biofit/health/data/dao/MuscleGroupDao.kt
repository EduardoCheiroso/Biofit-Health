package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.biofit.health.data.entity.MuscleGroupEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MuscleGroupDao {
    @Query("SELECT * FROM muscle_groups ORDER BY namePt ASC")
    fun observeAll(): Flow<List<MuscleGroupEntity>>

    @Query("SELECT * FROM muscle_groups ORDER BY namePt ASC")
    suspend fun getAllOnce(): List<MuscleGroupEntity>

    @Query("SELECT COUNT(*) FROM muscle_groups")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(group: MuscleGroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(groups: List<MuscleGroupEntity>)
}
