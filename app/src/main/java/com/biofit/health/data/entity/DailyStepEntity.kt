package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Histórico leve de passos diários (1 linha por dia em YYYY-MM-DD).
 * Alimenta a Retrospectiva do Ano e preserva o acumulado na virada de meia-noite.
 */
@Entity(tableName = "daily_steps")
data class DailyStepEntity(
    @PrimaryKey val dateIso: String, // YYYY-MM-DD
    val steps: Int,
    val updatedAt: Long = System.currentTimeMillis(),
)
