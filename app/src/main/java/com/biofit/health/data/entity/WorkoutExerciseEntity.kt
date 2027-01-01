package com.biofit.health.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Exercício registrado dentro de uma sessão de treino.
 * Usa ForeignKey.SET_NULL + exerciseNameSnapshot para preservar o histórico
 * mesmo se o exercício for editado ou removido do catálogo no futuro.
 */
@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long? = null,
    val exerciseNameSnapshot: String,
    @ColumnInfo(defaultValue = "WEIGHT_REPS")
    val trackingTypeSnapshot: String = ExerciseTrackingType.WEIGHT_REPS.name,
    val position: Int,
    @ColumnInfo(defaultValue = "90")
    val restSeconds: Int = 90,
    @ColumnInfo(defaultValue = "8")
    val targetRepsMin: Int = 8,
    @ColumnInfo(defaultValue = "12")
    val targetRepsMax: Int = 12,
    val targetDurationSeconds: Int? = null,
    @ColumnInfo(defaultValue = "0")
    val hadPain: Boolean = false,
    val notes: String = "",
)
