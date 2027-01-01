package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Marca uma semana (identificada pela segunda-feira no formato ISO YYYY-MM-DD) como Semana de Deload.
 */
@Entity(tableName = "deload_weeks")
data class DeloadWeekEntity(
    @PrimaryKey val weekStartIso: String,
    val notes: String = "",
    val markedAt: Long = System.currentTimeMillis(),
)
