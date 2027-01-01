package com.biofit.health.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "exercises",
    foreignKeys = [
        ForeignKey(
            entity = MuscleGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["primaryMuscleGroupId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["externalId"], unique = true),
        Index(value = ["primaryMuscleGroupId"]),
        Index(value = ["namePt"]),
        Index(value = ["nameEn"]),
    ],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalId: String? = null,
    val namePt: String,
    val nameEn: String = "",
    val primaryMuscleGroupId: String,
    val secondaryMusclesPt: String = "",
    val equipmentPt: String = "Peso corporal",
    val categoryPt: String = "Força",
    @ColumnInfo(defaultValue = "WEIGHT_REPS")
    val trackingType: String = ExerciseTrackingType.WEIGHT_REPS.name,
    val minIncrementKg: Double? = null,
    val instructions: String = "",
    @ColumnInfo(defaultValue = "")
    val technicalNotes: String = "",
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "")
    val tags: String = "",
    val isCustom: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)
