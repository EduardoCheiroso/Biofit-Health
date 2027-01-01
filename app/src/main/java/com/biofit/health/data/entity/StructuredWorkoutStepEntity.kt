package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Etapa de um treino estruturado (Aquecimento, Tiro, Descanso ou Desaquecimento).
 *
 * - Suporta pace alvo único (`targetPaceSecondsPerUnit` +/- `paceToleranceSeconds`)
 *   ou faixa explícita (`targetPaceMinSecondsPerUnit`..`targetPaceMaxSecondsPerUnit`).
 * - Passos consecutivos com o mesmo `repeatGroupId` e `repetitions > 1` são repetidos em bloco
 *   (ex.: 8 x [Tiro 400m + Descanso 90s] ou 10 x [Tiro 100m @ send-off 1:45]).
 * - Campos de natação (`sendOffSeconds`, `swimStrokeStyle`, `swimEquipmentFocus`) já ficam
 *   prontos para o Modo Piscina / Modo Borda da Etapa R3.
 */
@Entity(
    tableName = "structured_workout_steps",
    foreignKeys = [
        ForeignKey(
            entity = StructuredWorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["workoutId"]),
    ],
)
data class StructuredWorkoutStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val stepOrder: Int,
    val phaseType: String = IntervalPhaseType.TIRO.name,
    val repetitions: Int = 1,
    val repeatGroupId: Int? = null,
    val targetType: String = IntervalTargetType.TIME.name,
    val targetDurationSeconds: Int? = null,
    val targetDistanceMeters: Int? = null,
    val restModeOverride: String? = null,
    val sendOffSeconds: Int? = null,
    val targetPaceSecondsPerUnit: Int? = null,
    val targetPaceMinSecondsPerUnit: Int? = null,
    val targetPaceMaxSecondsPerUnit: Int? = null,
    val paceToleranceSeconds: Int? = null,
    val swimStrokeStyle: String? = null,
    val swimEquipmentFocus: String? = null,
    val notes: String = "",
)
