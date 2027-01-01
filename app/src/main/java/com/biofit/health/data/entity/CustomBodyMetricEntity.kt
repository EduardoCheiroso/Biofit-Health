package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Definição de uma métrica corporal personalizada criada pelo usuário
 * (ex.: dobra cutânea tricipital em mm, envergadura em cm, etc.).
 */
@Entity(
    tableName = "custom_body_metrics",
    indices = [Index(value = ["name"])],
)
data class CustomBodyMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String = "cm",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Valor datado de uma métrica corporal personalizada.
 */
@Entity(
    tableName = "custom_body_metric_values",
    foreignKeys = [
        ForeignKey(
            entity = CustomBodyMetricEntity::class,
            parentColumns = ["id"],
            childColumns = ["metricId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["metricId"]),
        Index(value = ["dateIso"]),
    ],
)
data class CustomBodyMetricValueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val metricId: Long,
    val dateIso: String, // YYYY-MM-DD
    val recordedAt: Long = System.currentTimeMillis(),
    val value: Double,
    val notes: String = "",
)
