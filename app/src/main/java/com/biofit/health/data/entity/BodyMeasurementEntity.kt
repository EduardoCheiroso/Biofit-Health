package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Registro de medidas corporais com data (composição corporal e circunferências em cm).
 * Peso e massa magra são sempre armazenados em kg (conversão para lb apenas na exibição).
 */
@Entity(
    tableName = "body_measurement_entries",
    indices = [
        Index(value = ["dateIso"]),
        Index(value = ["recordedAt"]),
    ],
)
data class BodyMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String, // YYYY-MM-DD
    val recordedAt: Long = System.currentTimeMillis(),
    // Composição corporal
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null,
    val leanMassKg: Double? = null,
    // Circunferências (cm)
    val neckCm: Double? = null,
    val shouldersCm: Double? = null,
    val chestCm: Double? = null,
    val leftArmCm: Double? = null,
    val rightArmCm: Double? = null,
    val leftForearmCm: Double? = null,
    val rightForearmCm: Double? = null,
    val waistCm: Double? = null,
    val abdomenCm: Double? = null,
    val hipsCm: Double? = null,
    val leftThighCm: Double? = null,
    val rightThighCm: Double? = null,
    val leftCalfCm: Double? = null,
    val rightCalfCm: Double? = null,
    val notes: String = "",
)
