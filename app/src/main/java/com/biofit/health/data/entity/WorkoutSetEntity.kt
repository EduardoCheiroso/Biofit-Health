package com.biofit.health.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["workoutExerciseId"]),
    ],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val setNumber: Int,
    val weightKg: Double? = null,
    val assistanceKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val isWarmup: Boolean = false,
    val isDropSet: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val reachedFailure: Boolean = false,
    val isCompleted: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val recordedAt: Long = 0L,
)
