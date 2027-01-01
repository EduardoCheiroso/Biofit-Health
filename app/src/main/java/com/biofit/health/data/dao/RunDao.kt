package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RunDao {
    @Query("SELECT * FROM run_sessions ORDER BY startedAt DESC")
    fun observeRunSessions(): Flow<List<RunSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRunSession(session: RunSessionEntity): Long

    @Query("UPDATE run_sessions SET notes = :notes WHERE id = :id")
    suspend fun updateRunSessionNotes(id: Long, notes: String)

    @Query("DELETE FROM run_sessions WHERE id = :id")
    suspend fun deleteRunSession(id: Long)

    @Query("SELECT * FROM run_plan_entries ORDER BY dayOfWeek ASC, id ASC")
    fun observeAllPlanEntries(): Flow<List<RunPlanEntryEntity>>

    @Query("SELECT * FROM run_plan_entries WHERE dayOfWeek = :dayOfWeek ORDER BY id ASC")
    fun observePlanEntriesForDay(dayOfWeek: Int): Flow<List<RunPlanEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlanEntry(entry: RunPlanEntryEntity): Long

    @Update
    suspend fun updatePlanEntry(entry: RunPlanEntryEntity)

    @Query("UPDATE run_plan_entries SET isCompleted = :isCompleted, completedAt = :completedAt WHERE id = :id")
    suspend fun updatePlanEntryCompleted(id: Long, isCompleted: Boolean, completedAt: Long?)

    @Query("DELETE FROM run_plan_entries WHERE id = :id")
    suspend fun deletePlanEntry(id: Long)
}
