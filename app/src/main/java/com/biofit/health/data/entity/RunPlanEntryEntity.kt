package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RunTrainingType(val labelPt: String) {
    RODAGEM("Rodagem"),
    TIRO("Tiro / Intervalado"),
    LONGAO("Longão"),
    CAMINHADA("Caminhada"),
    OUTRO("Outro"),
    ;

    companion object {
        fun fromName(name: String?): RunTrainingType {
            return entries.firstOrNull { it.name == name } ?: RODAGEM
        }
    }
}

@Entity(
    tableName = "run_plan_entries",
    indices = [Index(value = ["dayOfWeek"])],
)
data class RunPlanEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOfWeek: Int,
    val runType: String = RunTrainingType.RODAGEM.name,
    val title: String = "",
    val targetDistanceKm: Double? = null,
    val targetDurationMinutes: Int? = null,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val notes: String = "",
)
