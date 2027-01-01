package com.biofit.health.data.entity

/**
 * Define como cada exercício é registrado e comparado para recordes pessoais.
 */
enum class ExerciseTrackingType(
    val labelPt: String,
    val shortLabelPt: String,
    val descriptionPt: String,
) {
    WEIGHT_REPS(
        labelPt = "Carga e repetições",
        shortLabelPt = "Carga + reps",
        descriptionPt = "Padrão de musculação (kg e repetições)",
    ),
    REPS_ONLY(
        labelPt = "Só repetições",
        shortLabelPt = "Só reps",
        descriptionPt = "Peso corporal sem carga (ex.: flexão, barra fixa)",
    ),
    TIME_SECONDS(
        labelPt = "Tempo / isometria (s)",
        shortLabelPt = "Tempo (s)",
        descriptionPt = "Sustentação ou duração em segundos (ex.: prancha, L-sit)",
    ),
    EXTRA_WEIGHT(
        labelPt = "Peso extra (+kg)",
        shortLabelPt = "Peso extra",
        descriptionPt = "Peso corporal com carga adicional (colete, cinto, halter)",
    ),
    ASSISTED(
        labelPt = "Assistência (-kg)",
        shortLabelPt = "Assistência",
        descriptionPt = "Peso corporal com alívio (elástico ou graviton)",
    ),
    ;

    val isCalisthenicsFriendly: Boolean
        get() = this != WEIGHT_REPS

    companion object {
        fun fromName(raw: String?): ExerciseTrackingType {
            return entries.firstOrNull { it.name == raw } ?: WEIGHT_REPS
        }
    }
}
