package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Registro opcional de dor/desconforto, sono e cansaço (Estação 7B).
 * Informativo para autogestão de treino — o app não realiza diagnóstico médico.
 */
@Entity(
    tableName = "recovery_logs",
    indices = [
        Index(value = ["recordedAt"]),
        Index(value = ["sessionId"]),
    ],
)
data class RecoveryLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long? = null,
    val recordedAt: Long = System.currentTimeMillis(),
    val painArea: String = "",
    val painIntensity: Int = 0,
    val sleepQuality: Int = 3,
    val fatigueLevel: Int = 3,
    val notes: String = "",
)
