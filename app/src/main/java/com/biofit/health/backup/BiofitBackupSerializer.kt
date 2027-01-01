package com.biofit.health.backup

import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.DailyStepEntity
import com.biofit.health.data.entity.DeloadWeekEntity
import com.biofit.health.data.entity.ExerciseEntity
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.ProgressionLadderEntity
import com.biofit.health.data.entity.ProgressionStepEntity
import com.biofit.health.data.entity.RecipeEntity
import com.biofit.health.data.entity.RecipeIngredientEntity
import com.biofit.health.data.entity.RecoveryLogEntity
import com.biofit.health.data.entity.RoutineEntity
import com.biofit.health.data.entity.RoutineExerciseEntity
import com.biofit.health.data.entity.RoutineSetEntity
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.UserPreferenceEntity
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSessionEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import org.json.JSONArray
import org.json.JSONObject

data class CatalogExerciseOverride(
    val externalId: String,
    val minIncrementKg: Double?,
    val isArchived: Boolean,
    val isFavorite: Boolean = false,
    val tags: String = "",
    val technicalNotes: String = "",
)

data class BiofitBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: List<UserPreferenceEntity> = emptyList(),
    val customExercises: List<ExerciseEntity> = emptyList(),
    val catalogExerciseOverrides: List<CatalogExerciseOverride> = emptyList(),
    val exerciseIdToExternalId: Map<Long, String> = emptyMap(),
    val routines: List<RoutineEntity> = emptyList(),
    val routineExercises: List<RoutineExerciseEntity> = emptyList(),
    val routineSets: List<RoutineSetEntity> = emptyList(),
    val progressionLadders: List<ProgressionLadderEntity> = emptyList(),
    val progressionSteps: List<ProgressionStepEntity> = emptyList(),
    val workoutSessions: List<WorkoutSessionEntity> = emptyList(),
    val workoutExercises: List<WorkoutExerciseEntity> = emptyList(),
    val workoutSets: List<WorkoutSetEntity> = emptyList(),
    val recoveryLogs: List<RecoveryLogEntity> = emptyList(),
    val customFoods: List<FoodEntity> = emptyList(),
    val foodIdToExternalId: Map<Long, String> = emptyMap(),
    val recipes: List<RecipeEntity> = emptyList(),
    val recipeIngredients: List<RecipeIngredientEntity> = emptyList(),
    val mealPlanEntries: List<MealPlanEntryEntity> = emptyList(),
    val runSessions: List<RunSessionEntity> = emptyList(),
    val runPlanEntries: List<RunPlanEntryEntity> = emptyList(),
    val calendarEvents: List<CalendarEventEntity> = emptyList(),
    val deloadWeeks: List<DeloadWeekEntity> = emptyList(),
    val bodyMeasurements: List<BodyMeasurementEntity> = emptyList(),
    val customBodyMetrics: List<CustomBodyMetricEntity> = emptyList(),
    val customBodyMetricValues: List<CustomBodyMetricValueEntity> = emptyList(),
    val dailySteps: List<DailyStepEntity> = emptyList(),
) {
    companion object {
        const val APP_SIGNATURE = "Biofit-Health"
        const val CURRENT_SCHEMA_VERSION = 3
    }
}

data class BackupFileCandidate(
    val name: String,
    val lastModifiedMs: Long,
)

/**
 * Política pura de retenção para o backup automático semanal:
 * mantém somente as [maxToKeep] cópias mais recentes (padrão 4) e retorna as mais antigas para exclusão.
 */
object BackupRetentionPolicy {
    const val DEFAULT_MAX_BACKUPS = 4
    const val FILE_PREFIX = "biofit-backup-"
    const val FILE_SUFFIX = ".json"

    fun isManagedBackupFile(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX)
    }

    fun selectFilesToDelete(
        candidates: List<BackupFileCandidate>,
        maxToKeep: Int = DEFAULT_MAX_BACKUPS,
    ): List<BackupFileCandidate> {
        val managed = candidates
            .filter { isManagedBackupFile(it.name) }
            .sortedWith(
                compareByDescending<BackupFileCandidate> { it.lastModifiedMs }
                    .thenByDescending { it.name }
            )
        val keep = maxToKeep.coerceAtLeast(1)
        return if (managed.size <= keep) emptyList() else managed.drop(keep)
    }
}

/**
 * Serializador/desserializador JSON completo e enxuto (org.json nativo) para Backup e Restauração.
 */
object BiofitBackupSerializer {

    fun toJsonString(payload: BiofitBackupPayload): String {
        val root = JSONObject()
        root.put("app", BiofitBackupPayload.APP_SIGNATURE)
        root.put("schemaVersion", payload.schemaVersion)
        root.put("exportedAt", payload.exportedAt)

        root.put("preferences", JSONArray().apply {
            payload.preferences.forEach { p ->
                put(JSONObject().put("key", p.key).put("value", p.value))
            }
        })

        root.put("customExercises", JSONArray().apply {
            payload.customExercises.forEach { e ->
                put(
                    JSONObject()
                        .put("id", e.id)
                        .put("externalId", e.externalId)
                        .put("namePt", e.namePt)
                        .put("nameEn", e.nameEn)
                        .put("primaryMuscleGroupId", e.primaryMuscleGroupId)
                        .put("secondaryMusclesPt", e.secondaryMusclesPt)
                        .put("equipmentPt", e.equipmentPt)
                        .put("categoryPt", e.categoryPt)
                        .put("trackingType", e.trackingType)
                        .put("minIncrementKg", e.minIncrementKg)
                        .put("instructions", e.instructions)
                        .put("technicalNotes", e.technicalNotes)
                        .put("isFavorite", e.isFavorite)
                        .put("tags", e.tags)
                        .put("isCustom", e.isCustom)
                        .put("isArchived", e.isArchived)
                        .put("createdAt", e.createdAt)
                )
            }
        })

        root.put("catalogExerciseOverrides", JSONArray().apply {
            payload.catalogExerciseOverrides.forEach { o ->
                put(
                    JSONObject()
                        .put("externalId", o.externalId)
                        .put("minIncrementKg", o.minIncrementKg)
                        .put("isArchived", o.isArchived)
                        .put("isFavorite", o.isFavorite)
                        .put("tags", o.tags)
                        .put("technicalNotes", o.technicalNotes)
                )
            }
        })

        root.put("exerciseIdToExternalId", JSONObject().apply {
            payload.exerciseIdToExternalId.forEach { (id, ext) -> put(id.toString(), ext) }
        })

        root.put("routines", JSONArray().apply {
            payload.routines.forEach { r ->
                put(
                    JSONObject()
                        .put("id", r.id)
                        .put("name", r.name)
                        .put("notes", r.notes)
                        .put("isArchived", r.isArchived)
                        .put("createdAt", r.createdAt)
                        .put("updatedAt", r.updatedAt)
                )
            }
        })

        root.put("routineExercises", JSONArray().apply {
            payload.routineExercises.forEach { re ->
                put(
                    JSONObject()
                        .put("id", re.id)
                        .put("routineId", re.routineId)
                        .put("exerciseId", re.exerciseId)
                        .put("position", re.position)
                        .put("targetSets", re.targetSets)
                        .put("targetRepsMin", re.targetRepsMin)
                        .put("targetRepsMax", re.targetRepsMax)
                        .put("targetDurationSeconds", re.targetDurationSeconds)
                        .put("restSeconds", re.restSeconds)
                        .put("notes", re.notes)
                )
            }
        })

        root.put("routineSets", JSONArray().apply {
            payload.routineSets.forEach { rs ->
                put(
                    JSONObject()
                        .put("id", rs.id)
                        .put("routineExerciseId", rs.routineExerciseId)
                        .put("setIndex", rs.setIndex)
                        .put("setType", rs.setType)
                        .put("targetWeightKg", rs.targetWeightKg)
                        .put("targetReps", rs.targetReps)
                        .put("targetDurationSeconds", rs.targetDurationSeconds)
                        .put("targetAssistanceKg", rs.targetAssistanceKg)
                )
            }
        })

        root.put("progressionLadders", JSONArray().apply {
            payload.progressionLadders.forEach { l ->
                put(
                    JSONObject()
                        .put("id", l.id)
                        .put("externalKey", l.externalKey)
                        .put("name", l.name)
                        .put("description", l.description)
                        .put("primaryMuscleGroupId", l.primaryMuscleGroupId)
                        .put("defaultTrackingType", l.defaultTrackingType)
                        .put("isCustom", l.isCustom)
                        .put("createdAt", l.createdAt)
                        .put("updatedAt", l.updatedAt)
                )
            }
        })

        root.put("progressionSteps", JSONArray().apply {
            payload.progressionSteps.forEach { s ->
                put(
                    JSONObject()
                        .put("id", s.id)
                        .put("ladderId", s.ladderId)
                        .put("stepOrder", s.stepOrder)
                        .put("title", s.title)
                        .put("targetHint", s.targetHint)
                        .put("trackingType", s.trackingType)
                        .put("exerciseId", s.exerciseId)
                        .put("isCompleted", s.isCompleted)
                        .put("notes", s.notes)
                )
            }
        })

        root.put("workoutSessions", JSONArray().apply {
            payload.workoutSessions.forEach { s ->
                put(
                    JSONObject()
                        .put("id", s.id)
                        .put("routineId", s.routineId)
                        .put("routineNameSnapshot", s.routineNameSnapshot)
                        .put("startedAt", s.startedAt)
                        .put("finishedAt", s.finishedAt)
                        .put("notes", s.notes)
                )
            }
        })

        root.put("workoutExercises", JSONArray().apply {
            payload.workoutExercises.forEach { we ->
                put(
                    JSONObject()
                        .put("id", we.id)
                        .put("sessionId", we.sessionId)
                        .put("exerciseId", we.exerciseId)
                        .put("exerciseNameSnapshot", we.exerciseNameSnapshot)
                        .put("trackingTypeSnapshot", we.trackingTypeSnapshot)
                        .put("position", we.position)
                        .put("restSeconds", we.restSeconds)
                        .put("targetRepsMin", we.targetRepsMin)
                        .put("targetRepsMax", we.targetRepsMax)
                        .put("targetDurationSeconds", we.targetDurationSeconds)
                        .put("hadPain", we.hadPain)
                        .put("notes", we.notes)
                )
            }
        })

        root.put("workoutSets", JSONArray().apply {
            payload.workoutSets.forEach { ws ->
                put(
                    JSONObject()
                        .put("id", ws.id)
                        .put("workoutExerciseId", ws.workoutExerciseId)
                        .put("setNumber", ws.setNumber)
                        .put("weightKg", ws.weightKg)
                        .put("assistanceKg", ws.assistanceKg)
                        .put("reps", ws.reps)
                        .put("durationSeconds", ws.durationSeconds)
                        .put("isWarmup", ws.isWarmup)
                        .put("isDropSet", ws.isDropSet)
                        .put("reachedFailure", ws.reachedFailure)
                        .put("isCompleted", ws.isCompleted)
                        .put("recordedAt", ws.recordedAt)
                )
            }
        })

        root.put("recoveryLogs", JSONArray().apply {
            payload.recoveryLogs.forEach { log ->
                put(
                    JSONObject()
                        .put("id", log.id)
                        .put("sessionId", log.sessionId)
                        .put("recordedAt", log.recordedAt)
                        .put("painArea", log.painArea)
                        .put("painIntensity", log.painIntensity)
                        .put("sleepQuality", log.sleepQuality)
                        .put("fatigueLevel", log.fatigueLevel)
                        .put("notes", log.notes)
                )
            }
        })

        root.put("customFoods", JSONArray().apply {
            payload.customFoods.forEach { f ->
                put(
                    JSONObject()
                        .put("id", f.id)
                        .put("externalId", f.externalId)
                        .put("name", f.name)
                        .put("category", f.category)
                        .put("servingDescription", f.servingDescription)
                        .put("servingGrams", f.servingGrams)
                        .put("kcalPer100g", f.kcalPer100g)
                        .put("proteinPer100g", f.proteinPer100g)
                        .put("carbsPer100g", f.carbsPer100g)
                        .put("fatPer100g", f.fatPer100g)
                        .put("isCustom", f.isCustom)
                        .put("isArchived", f.isArchived)
                        .put("createdAt", f.createdAt)
                )
            }
        })

        root.put("foodIdToExternalId", JSONObject().apply {
            payload.foodIdToExternalId.forEach { (id, ext) -> put(id.toString(), ext) }
        })

        root.put("recipes", JSONArray().apply {
            payload.recipes.forEach { r ->
                put(
                    JSONObject()
                        .put("id", r.id)
                        .put("name", r.name)
                        .put("notes", r.notes)
                        .put("servings", r.servings)
                        .put("createdAt", r.createdAt)
                        .put("updatedAt", r.updatedAt)
                )
            }
        })

        root.put("recipeIngredients", JSONArray().apply {
            payload.recipeIngredients.forEach { ri ->
                put(
                    JSONObject()
                        .put("id", ri.id)
                        .put("recipeId", ri.recipeId)
                        .put("foodId", ri.foodId)
                        .put("foodNameSnapshot", ri.foodNameSnapshot)
                        .put("quantityGrams", ri.quantityGrams)
                        .put("kcalPer100gSnapshot", ri.kcalPer100gSnapshot)
                        .put("proteinPer100gSnapshot", ri.proteinPer100gSnapshot)
                        .put("carbsPer100gSnapshot", ri.carbsPer100gSnapshot)
                        .put("fatPer100gSnapshot", ri.fatPer100gSnapshot)
                )
            }
        })

        root.put("mealPlanEntries", JSONArray().apply {
            payload.mealPlanEntries.forEach { m ->
                put(
                    JSONObject()
                        .put("id", m.id)
                        .put("dayOfWeek", m.dayOfWeek)
                        .put("mealSlotName", m.mealSlotName)
                        .put("position", m.position)
                        .put("foodId", m.foodId)
                        .put("recipeId", m.recipeId)
                        .put("itemNameSnapshot", m.itemNameSnapshot)
                        .put("isRecipe", m.isRecipe)
                        .put("quantityValue", m.quantityValue)
                        .put("unitLabel", m.unitLabel)
                        .put("kcalTotal", m.kcalTotal)
                        .put("proteinTotal", m.proteinTotal)
                        .put("carbsTotal", m.carbsTotal)
                        .put("fatTotal", m.fatTotal)
                        .put("isConsumed", m.isConsumed)
                        .put("consumedAt", m.consumedAt)
                        .put("notes", m.notes)
                )
            }
        })

        root.put("runSessions", JSONArray().apply {
            payload.runSessions.forEach { rs ->
                put(
                    JSONObject()
                        .put("id", rs.id)
                        .put("startedAt", rs.startedAt)
                        .put("finishedAt", rs.finishedAt)
                        .put("durationSeconds", rs.durationSeconds)
                        .put("distanceMeters", rs.distanceMeters)
                        .put("avgPaceSecondsPerKm", rs.avgPaceSecondsPerKm)
                        .put("notes", rs.notes)
                )
            }
        })

        root.put("runPlanEntries", JSONArray().apply {
            payload.runPlanEntries.forEach { rp ->
                put(
                    JSONObject()
                        .put("id", rp.id)
                        .put("dayOfWeek", rp.dayOfWeek)
                        .put("runType", rp.runType)
                        .put("title", rp.title)
                        .put("targetDistanceKm", rp.targetDistanceKm)
                        .put("targetDurationMinutes", rp.targetDurationMinutes)
                        .put("isCompleted", rp.isCompleted)
                        .put("completedAt", rp.completedAt)
                        .put("notes", rp.notes)
                )
            }
        })

        root.put("calendarEvents", JSONArray().apply {
            payload.calendarEvents.forEach { ce ->
                put(
                    JSONObject()
                        .put("id", ce.id)
                        .put("eventUid", ce.eventUid)
                        .put("type", ce.type)
                        .put("title", ce.title)
                        .put("description", ce.description)
                        .put("dateIso", ce.dateIso)
                        .put("startMinuteOfDay", ce.startMinuteOfDay)
                        .put("durationMinutes", ce.durationMinutes)
                        .put("linkedRoutineId", ce.linkedRoutineId)
                        .put("linkedRunPlanId", ce.linkedRunPlanId)
                        .put("recurrenceRule", ce.recurrenceRule)
                        .put("isCompleted", ce.isCompleted)
                        .put("createdAt", ce.createdAt)
                        .put("updatedAt", ce.updatedAt)
                )
            }
        })

        root.put("deloadWeeks", JSONArray().apply {
            payload.deloadWeeks.forEach { dw ->
                put(
                    JSONObject()
                        .put("weekStartIso", dw.weekStartIso)
                        .put("notes", dw.notes)
                        .put("markedAt", dw.markedAt)
                )
            }
        })

        root.put("bodyMeasurements", JSONArray().apply {
            payload.bodyMeasurements.forEach { bm ->
                put(
                    JSONObject()
                        .put("id", bm.id)
                        .put("dateIso", bm.dateIso)
                        .put("recordedAt", bm.recordedAt)
                        .put("weightKg", bm.weightKg)
                        .put("bodyFatPercent", bm.bodyFatPercent)
                        .put("leanMassKg", bm.leanMassKg)
                        .put("neckCm", bm.neckCm)
                        .put("shouldersCm", bm.shouldersCm)
                        .put("chestCm", bm.chestCm)
                        .put("leftArmCm", bm.leftArmCm)
                        .put("rightArmCm", bm.rightArmCm)
                        .put("leftForearmCm", bm.leftForearmCm)
                        .put("rightForearmCm", bm.rightForearmCm)
                        .put("waistCm", bm.waistCm)
                        .put("abdomenCm", bm.abdomenCm)
                        .put("hipsCm", bm.hipsCm)
                        .put("leftThighCm", bm.leftThighCm)
                        .put("rightThighCm", bm.rightThighCm)
                        .put("leftCalfCm", bm.leftCalfCm)
                        .put("rightCalfCm", bm.rightCalfCm)
                        .put("notes", bm.notes)
                )
            }
        })

        root.put("customBodyMetrics", JSONArray().apply {
            payload.customBodyMetrics.forEach { cm ->
                put(
                    JSONObject()
                        .put("id", cm.id)
                        .put("name", cm.name)
                        .put("unit", cm.unit)
                        .put("notes", cm.notes)
                        .put("createdAt", cm.createdAt)
                )
            }
        })

        root.put("customBodyMetricValues", JSONArray().apply {
            payload.customBodyMetricValues.forEach { mv ->
                put(
                    JSONObject()
                        .put("id", mv.id)
                        .put("metricId", mv.metricId)
                        .put("dateIso", mv.dateIso)
                        .put("recordedAt", mv.recordedAt)
                        .put("value", mv.value)
                        .put("notes", mv.notes)
                )
            }
        })

        root.put("dailySteps", JSONArray().apply {
            payload.dailySteps.forEach { ds ->
                put(
                    JSONObject()
                        .put("dateIso", ds.dateIso)
                        .put("steps", ds.steps)
                        .put("updatedAt", ds.updatedAt)
                )
            }
        })

        return root.toString()
    }

    /**
     * Valida integridade e desserializa o backup JSON antes de qualquer alteração no banco.
     * Lança IllegalArgumentException se o arquivo não for um backup válido do Biofit-Health.
     */
    fun fromJsonString(rawJson: String): BiofitBackupPayload {
        val root = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            throw IllegalArgumentException("Arquivo de backup inválido ou corrompido.", e)
        }

        val app = root.optString("app")
        val schemaVersion = root.optInt("schemaVersion", -1)
        if (app != BiofitBackupPayload.APP_SIGNATURE || schemaVersion <= 0) {
            throw IllegalArgumentException("Este arquivo não é um backup válido do Biofit-Health.")
        }

        val preferences = root.optJSONArray("preferences").mapObjects { o ->
            UserPreferenceEntity(key = o.getString("key"), value = o.getString("value"))
        }

        val customExercises = root.optJSONArray("customExercises").mapObjects { o ->
            ExerciseEntity(
                id = o.getLong("id"),
                externalId = o.optNullableString("externalId"),
                namePt = o.getString("namePt"),
                nameEn = o.optString("nameEn", ""),
                primaryMuscleGroupId = o.optNullableString("primaryMuscleGroupId")?.ifBlank { "other" } ?: "other",
                secondaryMusclesPt = o.optString("secondaryMusclesPt", ""),
                equipmentPt = o.optString("equipmentPt", "Peso corporal"),
                categoryPt = o.optString("categoryPt", "Força"),
                trackingType = o.optString("trackingType", "WEIGHT_REPS"),
                minIncrementKg = o.optNullableDouble("minIncrementKg"),
                instructions = o.optString("instructions", ""),
                technicalNotes = o.optString("technicalNotes", ""),
                isFavorite = o.optBoolean("isFavorite", false),
                tags = o.optString("tags", ""),
                isCustom = o.optBoolean("isCustom", true),
                isArchived = o.optBoolean("isArchived", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val catalogOverrides = root.optJSONArray("catalogExerciseOverrides").mapObjects { o ->
            CatalogExerciseOverride(
                externalId = o.getString("externalId"),
                minIncrementKg = o.optNullableDouble("minIncrementKg"),
                isArchived = o.optBoolean("isArchived", false),
                isFavorite = o.optBoolean("isFavorite", false),
                tags = o.optString("tags", ""),
                technicalNotes = o.optString("technicalNotes", ""),
            )
        }

        val exerciseMap = mutableMapOf<Long, String>()
        root.optJSONObject("exerciseIdToExternalId")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                k.toLongOrNull()?.let { id -> exerciseMap[id] = obj.getString(k) }
            }
        }

        val routines = root.optJSONArray("routines").mapObjects { o ->
            RoutineEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                notes = o.optString("notes", ""),
                isArchived = o.optBoolean("isArchived", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val routineExercises = root.optJSONArray("routineExercises").mapObjects { o ->
            RoutineExerciseEntity(
                id = o.getLong("id"),
                routineId = o.getLong("routineId"),
                exerciseId = o.getLong("exerciseId"),
                position = o.getInt("position"),
                targetSets = o.optInt("targetSets", 3),
                targetRepsMin = o.optInt("targetRepsMin", 8),
                targetRepsMax = o.optInt("targetRepsMax", 12),
                targetDurationSeconds = o.optNullableInt("targetDurationSeconds"),
                restSeconds = o.optInt("restSeconds", 90),
                notes = o.optString("notes", ""),
            )
        }

        val routineSets = root.optJSONArray("routineSets").mapObjects { o ->
            RoutineSetEntity(
                id = o.getLong("id"),
                routineExerciseId = o.getLong("routineExerciseId"),
                setIndex = o.optInt("setIndex", 1),
                setType = o.optString("setType", "NORMAL"),
                targetWeightKg = o.optNullableDouble("targetWeightKg"),
                targetReps = o.optNullableInt("targetReps"),
                targetDurationSeconds = o.optNullableInt("targetDurationSeconds"),
                targetAssistanceKg = o.optNullableDouble("targetAssistanceKg"),
            )
        }

        val ladders = root.optJSONArray("progressionLadders").mapObjects { o ->
            ProgressionLadderEntity(
                id = o.getLong("id"),
                externalKey = o.optNullableString("externalKey"),
                name = o.getString("name"),
                description = o.optString("description", ""),
                primaryMuscleGroupId = o.optNullableString("primaryMuscleGroupId")?.ifBlank { "other" } ?: "other",
                defaultTrackingType = o.optString("defaultTrackingType", "REPS_ONLY"),
                isCustom = o.optBoolean("isCustom", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val steps = root.optJSONArray("progressionSteps").mapObjects { o ->
            ProgressionStepEntity(
                id = o.getLong("id"),
                ladderId = o.getLong("ladderId"),
                stepOrder = o.getInt("stepOrder"),
                title = o.getString("title"),
                targetHint = o.optString("targetHint", ""),
                trackingType = o.optString("trackingType", "REPS_ONLY"),
                exerciseId = o.optNullableLong("exerciseId"),
                isCompleted = o.optBoolean("isCompleted", false),
                notes = o.optString("notes", ""),
            )
        }

        val workoutSessions = root.optJSONArray("workoutSessions").mapObjects { o ->
            WorkoutSessionEntity(
                id = o.getLong("id"),
                routineId = o.optNullableLong("routineId"),
                routineNameSnapshot = o.getString("routineNameSnapshot"),
                startedAt = o.getLong("startedAt"),
                finishedAt = o.optNullableLong("finishedAt"),
                notes = o.optString("notes", ""),
            )
        }

        val workoutExercises = root.optJSONArray("workoutExercises").mapObjects { o ->
            WorkoutExerciseEntity(
                id = o.getLong("id"),
                sessionId = o.getLong("sessionId"),
                exerciseId = o.optNullableLong("exerciseId"),
                exerciseNameSnapshot = o.getString("exerciseNameSnapshot"),
                trackingTypeSnapshot = o.optString("trackingTypeSnapshot", "WEIGHT_REPS"),
                position = o.getInt("position"),
                restSeconds = o.optInt("restSeconds", 90),
                targetRepsMin = o.optInt("targetRepsMin", 8),
                targetRepsMax = o.optInt("targetRepsMax", 12),
                targetDurationSeconds = o.optNullableInt("targetDurationSeconds"),
                hadPain = o.optBoolean("hadPain", false),
                notes = o.optString("notes", ""),
            )
        }

        val workoutSets = root.optJSONArray("workoutSets").mapObjects { o ->
            WorkoutSetEntity(
                id = o.getLong("id"),
                workoutExerciseId = o.getLong("workoutExerciseId"),
                setNumber = o.getInt("setNumber"),
                weightKg = o.optNullableDouble("weightKg"),
                assistanceKg = o.optNullableDouble("assistanceKg"),
                reps = o.optNullableInt("reps"),
                durationSeconds = o.optNullableInt("durationSeconds"),
                isWarmup = o.optBoolean("isWarmup", false),
                isDropSet = o.optBoolean("isDropSet", false),
                reachedFailure = o.optBoolean("reachedFailure", false),
                isCompleted = o.optBoolean("isCompleted", false),
                recordedAt = o.optLong("recordedAt", 0L),
            )
        }

        val recoveryLogs = root.optJSONArray("recoveryLogs").mapObjects { o ->
            RecoveryLogEntity(
                id = o.getLong("id"),
                sessionId = o.optNullableLong("sessionId"),
                recordedAt = o.getLong("recordedAt"),
                painArea = o.optString("painArea", ""),
                painIntensity = o.optInt("painIntensity", 0),
                sleepQuality = o.optInt("sleepQuality", 3),
                fatigueLevel = o.optInt("fatigueLevel", 3),
                notes = o.optString("notes", ""),
            )
        }

        val customFoods = root.optJSONArray("customFoods").mapObjects { o ->
            FoodEntity(
                id = o.getLong("id"),
                externalId = o.optNullableString("externalId"),
                name = o.getString("name"),
                category = o.optString("category", "Personalizado"),
                servingDescription = o.optString("servingDescription", "100 g"),
                servingGrams = o.optDouble("servingGrams", 100.0),
                kcalPer100g = o.getDouble("kcalPer100g"),
                proteinPer100g = o.getDouble("proteinPer100g"),
                carbsPer100g = o.getDouble("carbsPer100g"),
                fatPer100g = o.getDouble("fatPer100g"),
                isCustom = o.optBoolean("isCustom", true),
                isArchived = o.optBoolean("isArchived", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val foodMap = mutableMapOf<Long, String>()
        root.optJSONObject("foodIdToExternalId")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                k.toLongOrNull()?.let { id -> foodMap[id] = obj.getString(k) }
            }
        }

        val recipes = root.optJSONArray("recipes").mapObjects { o ->
            RecipeEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                notes = o.optString("notes", ""),
                servings = o.optDouble("servings", 1.0),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val recipeIngredients = root.optJSONArray("recipeIngredients").mapObjects { o ->
            RecipeIngredientEntity(
                id = o.getLong("id"),
                recipeId = o.getLong("recipeId"),
                foodId = o.optNullableLong("foodId"),
                foodNameSnapshot = o.getString("foodNameSnapshot"),
                quantityGrams = o.getDouble("quantityGrams"),
                kcalPer100gSnapshot = o.getDouble("kcalPer100gSnapshot"),
                proteinPer100gSnapshot = o.getDouble("proteinPer100gSnapshot"),
                carbsPer100gSnapshot = o.getDouble("carbsPer100gSnapshot"),
                fatPer100gSnapshot = o.getDouble("fatPer100gSnapshot"),
            )
        }

        val mealPlanEntries = root.optJSONArray("mealPlanEntries").mapObjects { o ->
            MealPlanEntryEntity(
                id = o.getLong("id"),
                dayOfWeek = o.getInt("dayOfWeek"),
                mealSlotName = o.getString("mealSlotName"),
                position = o.optInt("position", 0),
                foodId = o.optNullableLong("foodId"),
                recipeId = o.optNullableLong("recipeId"),
                itemNameSnapshot = o.getString("itemNameSnapshot"),
                isRecipe = o.optBoolean("isRecipe", false),
                quantityValue = o.getDouble("quantityValue"),
                unitLabel = o.getString("unitLabel"),
                kcalTotal = o.getDouble("kcalTotal"),
                proteinTotal = o.getDouble("proteinTotal"),
                carbsTotal = o.getDouble("carbsTotal"),
                fatTotal = o.getDouble("fatTotal"),
                isConsumed = o.optBoolean("isConsumed", false),
                consumedAt = o.optNullableLong("consumedAt"),
                notes = o.optString("notes", ""),
            )
        }

        val runSessions = root.optJSONArray("runSessions").mapObjects { o ->
            RunSessionEntity(
                id = o.getLong("id"),
                startedAt = o.getLong("startedAt"),
                finishedAt = o.getLong("finishedAt"),
                durationSeconds = o.getInt("durationSeconds"),
                distanceMeters = o.getDouble("distanceMeters"),
                avgPaceSecondsPerKm = o.optNullableInt("avgPaceSecondsPerKm"),
                notes = o.optString("notes", ""),
            )
        }

        val runPlanEntries = root.optJSONArray("runPlanEntries").mapObjects { o ->
            RunPlanEntryEntity(
                id = o.getLong("id"),
                dayOfWeek = o.getInt("dayOfWeek"),
                runType = o.optString("runType", "RODAGEM"),
                title = o.getString("title"),
                targetDistanceKm = o.optNullableDouble("targetDistanceKm"),
                targetDurationMinutes = o.optNullableInt("targetDurationMinutes"),
                isCompleted = o.optBoolean("isCompleted", false),
                completedAt = o.optNullableLong("completedAt"),
                notes = o.optString("notes", ""),
            )
        }

        val calendarEvents = root.optJSONArray("calendarEvents").mapObjects { o ->
            CalendarEventEntity(
                id = o.getLong("id"),
                eventUid = o.getString("eventUid"),
                type = o.optString("type", "WORKOUT"),
                title = o.getString("title"),
                description = o.optString("description", ""),
                dateIso = o.getString("dateIso"),
                startMinuteOfDay = o.optNullableInt("startMinuteOfDay"),
                durationMinutes = o.optInt("durationMinutes", 60),
                linkedRoutineId = o.optNullableLong("linkedRoutineId"),
                linkedRunPlanId = o.optNullableLong("linkedRunPlanId"),
                recurrenceRule = o.optString("recurrenceRule", "NONE"),
                isCompleted = o.optBoolean("isCompleted", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val deloadWeeks = root.optJSONArray("deloadWeeks").mapObjects { o ->
            DeloadWeekEntity(
                weekStartIso = o.getString("weekStartIso"),
                notes = o.optString("notes", ""),
                markedAt = o.optLong("markedAt", System.currentTimeMillis()),
            )
        }

        val bodyMeasurements = root.optJSONArray("bodyMeasurements").mapObjects { o ->
            BodyMeasurementEntity(
                id = o.getLong("id"),
                dateIso = o.getString("dateIso"),
                recordedAt = o.optLong("recordedAt", System.currentTimeMillis()),
                weightKg = o.optNullableDouble("weightKg"),
                bodyFatPercent = o.optNullableDouble("bodyFatPercent"),
                leanMassKg = o.optNullableDouble("leanMassKg"),
                neckCm = o.optNullableDouble("neckCm"),
                shouldersCm = o.optNullableDouble("shouldersCm"),
                chestCm = o.optNullableDouble("chestCm"),
                leftArmCm = o.optNullableDouble("leftArmCm"),
                rightArmCm = o.optNullableDouble("rightArmCm"),
                leftForearmCm = o.optNullableDouble("leftForearmCm"),
                rightForearmCm = o.optNullableDouble("rightForearmCm"),
                waistCm = o.optNullableDouble("waistCm"),
                abdomenCm = o.optNullableDouble("abdomenCm"),
                hipsCm = o.optNullableDouble("hipsCm"),
                leftThighCm = o.optNullableDouble("leftThighCm"),
                rightThighCm = o.optNullableDouble("rightThighCm"),
                leftCalfCm = o.optNullableDouble("leftCalfCm"),
                rightCalfCm = o.optNullableDouble("rightCalfCm"),
                notes = o.optString("notes", ""),
            )
        }

        val customBodyMetrics = root.optJSONArray("customBodyMetrics").mapObjects { o ->
            CustomBodyMetricEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                unit = o.optString("unit", "cm"),
                notes = o.optString("notes", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val customBodyMetricValues = root.optJSONArray("customBodyMetricValues").mapObjects { o ->
            CustomBodyMetricValueEntity(
                id = o.getLong("id"),
                metricId = o.getLong("metricId"),
                dateIso = o.getString("dateIso"),
                recordedAt = o.optLong("recordedAt", System.currentTimeMillis()),
                value = o.getDouble("value"),
                notes = o.optString("notes", ""),
            )
        }

        val dailySteps = root.optJSONArray("dailySteps").mapObjects { o ->
            DailyStepEntity(
                dateIso = o.getString("dateIso"),
                steps = o.optInt("steps", 0),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        return BiofitBackupPayload(
            schemaVersion = schemaVersion,
            exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
            preferences = preferences,
            customExercises = customExercises,
            catalogExerciseOverrides = catalogOverrides,
            exerciseIdToExternalId = exerciseMap,
            routines = routines,
            routineExercises = routineExercises,
            routineSets = routineSets,
            progressionLadders = ladders,
            progressionSteps = steps,
            workoutSessions = workoutSessions,
            workoutExercises = workoutExercises,
            workoutSets = workoutSets,
            recoveryLogs = recoveryLogs,
            customFoods = customFoods,
            foodIdToExternalId = foodMap,
            recipes = recipes,
            recipeIngredients = recipeIngredients,
            mealPlanEntries = mealPlanEntries,
            runSessions = runSessions,
            runPlanEntries = runPlanEntries,
            calendarEvents = calendarEvents,
            deloadWeeks = deloadWeeks,
            bodyMeasurements = bodyMeasurements,
            customBodyMetrics = customBodyMetrics,
            customBodyMetricValues = customBodyMetricValues,
            dailySteps = dailySteps,
        )
    }

    private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val list = ArrayList<T>(length())
        for (i in 0 until length()) {
            list.add(transform(getJSONObject(i)))
        }
        return list
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key)

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key)
}
