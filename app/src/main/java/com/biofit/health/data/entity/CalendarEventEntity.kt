package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CalendarEventType(val labelPt: String) {
    WORKOUT("Treino"),
    RUN("Corrida"),
    MEAL("Refeição"),
    OTHER("Outro"),
    ;

    companion object {
        fun fromName(name: String?): CalendarEventType {
            return entries.firstOrNull { it.name == name } ?: WORKOUT
        }
    }
}

enum class CalendarRecurrence(val labelPt: String) {
    NONE("Não repete"),
    WEEKLY("Semanal"),
    ;

    companion object {
        fun fromName(name: String?): CalendarRecurrence {
            return entries.firstOrNull { it.name == name } ?: NONE
        }
    }
}

@Entity(
    tableName = "calendar_events",
    indices = [
        Index(value = ["eventUid"], unique = true),
        Index(value = ["dateIso"]),
    ],
)
data class CalendarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventUid: String,
    val type: String = CalendarEventType.WORKOUT.name,
    val title: String,
    val description: String = "",
    val dateIso: String,
    val startMinuteOfDay: Int? = null,
    val durationMinutes: Int = 60,
    val linkedRoutineId: Long? = null,
    val linkedRunPlanId: Long? = null,
    val recurrenceRule: String = CalendarRecurrence.NONE.name,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
