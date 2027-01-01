package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Escada de progressão de calistenia (ex.: Flexão, Barra fixa, Paralelas, Agachamento, Prancha).
 * Totalmente editável pelo usuário.
 */
@Entity(
    tableName = "progression_ladders",
    foreignKeys = [
        ForeignKey(
            entity = MuscleGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["primaryMuscleGroupId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["externalKey"], unique = true),
        Index(value = ["primaryMuscleGroupId"]),
    ],
)
data class ProgressionLadderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalKey: String? = null,
    val name: String,
    val description: String = "",
    val primaryMuscleGroupId: String,
    val defaultTrackingType: String = ExerciseTrackingType.REPS_ONLY.name,
    val isCustom: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
