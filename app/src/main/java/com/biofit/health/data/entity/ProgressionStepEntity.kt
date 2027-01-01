package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Degrau de uma escada de progressão de calistenia.
 * Pode ser vinculado opcionalmente a um exercício do catálogo.
 */
@Entity(
    tableName = "progression_steps",
    foreignKeys = [
        ForeignKey(
            entity = ProgressionLadderEntity::class,
            parentColumns = ["id"],
            childColumns = ["ladderId"],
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
        Index(value = ["ladderId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class ProgressionStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ladderId: Long,
    val stepOrder: Int,
    val title: String,
    val targetHint: String = "",
    val trackingType: String = ExerciseTrackingType.REPS_ONLY.name,
    val exerciseId: Long? = null,
    val isCompleted: Boolean = false,
    val notes: String = "",
)
