package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RoutineSetType(
    val labelPt: String,
    val shortBadge: String,
) {
    NORMAL("Normal", "N"),
    WARMUP("Aquec.", "A"),
    DROP("Drop", "D");

    fun next(): RoutineSetType = when (this) {
        NORMAL -> WARMUP
        WARMUP -> DROP
        DROP -> NORMAL
    }

    companion object {
        fun fromName(raw: String?): RoutineSetType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Série planejada de um exercício dentro de uma rotina salva (estilo Hevy).
 * Permite visualizar e editar carga, repetições, tempo ou assistência diretamente na rotina
 * e pré-preencher automaticamente ao iniciar o treino.
 */
@Entity(
    tableName = "routine_sets",
    foreignKeys = [
        ForeignKey(
            entity = RoutineExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["routineExerciseId"]),
    ],
)
data class RoutineSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineExerciseId: Long,
    val setIndex: Int,
    val setType: String = RoutineSetType.NORMAL.name,
    val targetWeightKg: Double? = null,
    val targetReps: Int? = null,
    val targetDurationSeconds: Int? = null,
    val targetAssistanceKg: Double? = null,
) {
    val setTypeEnum: RoutineSetType
        get() = RoutineSetType.fromName(setType)
}
