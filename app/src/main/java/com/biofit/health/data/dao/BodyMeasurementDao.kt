package com.biofit.health.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyMeasurementDao {
    @Query("SELECT * FROM body_measurement_entries ORDER BY dateIso DESC, recordedAt DESC, id DESC")
    fun observeAllEntries(): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurement_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: Long): BodyMeasurementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: BodyMeasurementEntity): Long

    @Update
    suspend fun updateEntry(entry: BodyMeasurementEntity)

    @Query("DELETE FROM body_measurement_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)

    // --- Métricas personalizadas ---

    @Query("SELECT * FROM custom_body_metrics ORDER BY name ASC")
    fun observeCustomMetrics(): Flow<List<CustomBodyMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomMetric(metric: CustomBodyMetricEntity): Long

    @Update
    suspend fun updateCustomMetric(metric: CustomBodyMetricEntity)

    @Query("DELETE FROM custom_body_metrics WHERE id = :id")
    suspend fun deleteCustomMetricById(id: Long)

    @Query("SELECT * FROM custom_body_metric_values ORDER BY dateIso DESC, recordedAt DESC, id DESC")
    fun observeAllCustomValues(): Flow<List<CustomBodyMetricValueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomValue(value: CustomBodyMetricValueEntity): Long

    @Update
    suspend fun updateCustomValue(value: CustomBodyMetricValueEntity)

    @Query("DELETE FROM custom_body_metric_values WHERE id = :id")
    suspend fun deleteCustomValueById(id: Long)
}
