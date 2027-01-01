package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "run_sessions",
    indices = [Index(value = ["startedAt"])],
)
data class RunSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val finishedAt: Long,
    val durationSeconds: Int,
    val distanceMeters: Double,
    val avgPaceSecondsPerKm: Int? = null,
    val notes: String = "",
)
