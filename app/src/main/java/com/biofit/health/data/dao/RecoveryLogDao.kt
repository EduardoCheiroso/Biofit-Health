package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.biofit.health.data.entity.RecoveryLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecoveryLogDao {
    @Query("SELECT * FROM recovery_logs ORDER BY recordedAt DESC, id DESC")
    fun observeAll(): Flow<List<RecoveryLogEntity>>

    @Query("SELECT * FROM recovery_logs ORDER BY recordedAt DESC, id DESC")
    suspend fun getAllOnce(): List<RecoveryLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: RecoveryLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<RecoveryLogEntity>)

    @Query("DELETE FROM recovery_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recovery_logs")
    suspend fun deleteAll()
}
