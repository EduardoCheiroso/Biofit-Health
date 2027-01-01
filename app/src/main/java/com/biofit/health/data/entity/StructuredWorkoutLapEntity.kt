package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Parcial (volta / split) gravado para cada fase/tiro executado em Corrida ou Natação.
 * Alimenta o histórico detalhado na Etapa R3 e os gráficos comparativos de tiros na Etapa R4.
 */
@Entity(
    tableName = "structured_workout_laps",
    foreignKeys = [
        ForeignKey(
            entity = StructuredWorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = RunSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["runSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["workoutId"]),
        Index(value = ["runSessionId"]),
        Index(value = ["sessionTimestamp"]),
    ],
)
data class StructuredWorkoutLapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long? = null,
    val runSessionId: Long? = null,
    val sessionTimestamp: Long,
    val modality: String = StructuredModality.CORRIDA.name,
    val lapIndex: Int,
    val phaseType: String = IntervalPhaseType.TIRO.name,
    val repetitionIndex: Int = 1,
    val repetitionTotal: Int = 1,
    val durationSeconds: Int,
    val distanceMeters: Double = 0.0,
    val paceSecondsPerUnit: Int? = null,
    val targetPaceSecondsPerUnit: Int? = null,
    val restMode: String = IntervalRestMode.FIXED_REST.name,
    val sendOffSeconds: Int? = null,
    val computedRestSeconds: Int? = null,
    val sendOffOverrunSeconds: Int = 0,
    val poolLengthMeters: Int? = null,
    val strokeCount: Int? = null,
    val swolfScore: Int? = null,
    val swimStrokeStyle: String? = null,
    val swimEquipmentFocus: String? = null,
    val notes: String = "",
)
