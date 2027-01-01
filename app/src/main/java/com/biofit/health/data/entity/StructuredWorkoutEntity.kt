package com.biofit.health.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class StructuredModality(val labelPt: String) {
    CORRIDA("Corrida"),
    NATACAO("Natação"),
    ;

    companion object {
        fun fromName(name: String?): StructuredModality {
            return entries.firstOrNull { it.name == name } ?: CORRIDA
        }
    }
}

enum class IntervalPhaseType(val labelPt: String) {
    AQUECIMENTO("Aquecimento"),
    TIRO("Tiro"),
    DESCANSO("Descanso"),
    DESAQUECIMENTO("Desaquecimento"),
    ;

    companion object {
        fun fromName(name: String?): IntervalPhaseType {
            return entries.firstOrNull { it.name == name } ?: TIRO
        }
    }
}

enum class IntervalRestMode(val labelPt: String) {
    FIXED_REST("Descanso fixo"),
    SEND_OFF("Intervalo de saída (Send-off)"),
    ;

    companion object {
        fun fromName(name: String?): IntervalRestMode {
            return entries.firstOrNull { it.name == name } ?: FIXED_REST
        }
    }
}

enum class IntervalTargetType(val labelPt: String) {
    TIME("Tempo"),
    DISTANCE("Distância"),
    OPEN("Livre"),
    ;

    companion object {
        fun fromName(name: String?): IntervalTargetType {
            return entries.firstOrNull { it.name == name } ?: TIME
        }
    }
}

enum class SwimStrokeStyle(val labelPt: String) {
    CRAWL("Crawl"),
    COSTAS("Costas"),
    PEITO("Peito"),
    BORBOLETA("Borboleta"),
    MEDLEY("Medley"),
    ;

    companion object {
        fun fromName(name: String?): SwimStrokeStyle? {
            return entries.firstOrNull { it.name == name }
        }
    }
}

enum class SwimEquipmentFocus(val labelPt: String) {
    NADO_COMPLETO("Nado completo"),
    PERNA_PRANCHA("Perna / Prancha"),
    BRACO_PALMAR_PULLBUOY("Braço / Palmar / Pullbuoy"),
    NADADEIRA("Nadadeira"),
    EDUCATIVO("Educativo"),
    ;

    companion object {
        fun fromName(name: String?): SwimEquipmentFocus? {
            return entries.firstOrNull { it.name == name }
        }
    }
}

/**
 * Treino estruturado/intervalado compartilhado entre Corrida e Natação.
 * Arquitetura inspirada no conceito de Workout/Step do RunnerUp (GPL-3.0),
 * reescrita em Kotlin enxuto para Room offline.
 */
@Entity(
    tableName = "structured_workouts",
    indices = [
        Index(value = ["modality"]),
        Index(value = ["updatedAt"]),
    ],
)
data class StructuredWorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val modality: String = StructuredModality.CORRIDA.name,
    val description: String = "",
    val restMode: String = IntervalRestMode.FIXED_REST.name,
    val poolLengthMeters: Int? = null,
    val cssPaceSecondsPer100m: Int? = null,
    val defaultPaceToleranceSeconds: Int = 5,
    val isTemplate: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
