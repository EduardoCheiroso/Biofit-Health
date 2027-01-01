package com.biofit.health.data

import android.content.Context
import androidx.room.withTransaction
import com.biofit.health.data.entity.ExerciseEntity
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.data.entity.ProgressionLadderEntity
import com.biofit.health.data.entity.ProgressionStepEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

object DatabaseSeeder {

    private val defaultMuscleGroups = listOf(
        MuscleGroupEntity("abdominals", "Abdômen", "abdominals"),
        MuscleGroupEntity("abductors", "Abdutores", "abductors"),
        MuscleGroupEntity("adductors", "Adutores", "adductors"),
        MuscleGroupEntity("biceps", "Bíceps", "biceps"),
        MuscleGroupEntity("calves", "Panturrilhas", "calves"),
        MuscleGroupEntity("chest", "Peitoral", "chest"),
        MuscleGroupEntity("forearms", "Antebraços", "forearms"),
        MuscleGroupEntity("glutes", "Glúteos", "glutes"),
        MuscleGroupEntity("hamstrings", "Posteriores de coxa", "hamstrings"),
        MuscleGroupEntity("lats", "Dorsais", "lats"),
        MuscleGroupEntity("lower back", "Lombar", "lower back"),
        MuscleGroupEntity("middle back", "Costas médias", "middle back"),
        MuscleGroupEntity("neck", "Pescoço", "neck"),
        MuscleGroupEntity("quadriceps", "Quadríceps", "quadriceps"),
        MuscleGroupEntity("shoulders", "Ombros", "shoulders"),
        MuscleGroupEntity("traps", "Trapézio", "traps"),
        MuscleGroupEntity("triceps", "Tríceps", "triceps"),
        MuscleGroupEntity("full_body", "Corpo inteiro", "full body"),
        MuscleGroupEntity("cardio_aquatic", "Cardio / Aquático", "cardio / aquatic"),
        MuscleGroupEntity("other", "Outro", "other"),
    )

    private val calisthenicsTafOverlapIds = setOf(
        "cal_standard_pushup",
        "cal_knee_pushup",
        "cal_strict_pullup",
        "cal_dip_support_hold",
        "cal_full_dip",
        "cal_front_plank",
    )

    private const val CATALOG_EXPANSION_EXPECTED_COUNT = 75

    private val validMuscleIds = defaultMuscleGroups.map { it.id }.toSet()

    suspend fun seedIfNeeded(context: Context, db: BiofitDatabase) = withContext(Dispatchers.IO) {
        val muscleDao = db.muscleGroupDao()
        val exerciseDao = db.exerciseDao()
        val ladderDao = db.progressionLadderDao()

        // Garante que todos os grupos musculares padrão existam (INSERT OR IGNORE é idempotente)
        muscleDao.insertAll(defaultMuscleGroups)

        // 1. Base principal (free-exercise-db)
        if (exerciseDao.count() == 0) {
            val baseExercises = parseExercisesAsset(context, "free_exercise_db_pt.json")
            db.withTransaction {
                muscleDao.insertAll(defaultMuscleGroups)
                exerciseDao.insertAll(baseExercises)
            }
        } else if (exerciseDao.countNonDefaultTrackingType() == 0) {
            // Usuário atualizou da v1 -> v2: classifica exercícios já importados do free-exercise-db
            val baseExercises = parseExercisesAsset(context, "free_exercise_db_pt.json")
            db.withTransaction {
                baseExercises.forEach { ex ->
                    val extId = ex.externalId
                    if (!extId.isNullOrBlank() && ex.trackingType != ExerciseTrackingType.WEIGHT_REPS.name) {
                        exerciseDao.updateTrackingTypeByExternalId(extId, ex.trackingType)
                    }
                }
            }
        }

        // 2. Base enxuta complementar de calistenia / peso corporal (referência MoveKit CC BY 4.0)
        if (exerciseDao.countByExternalPrefix("cal_") == 0) {
            val calisthenics = parseExercisesAsset(context, "calisthenics_movekit_pt.json")
            db.withTransaction {
                exerciseDao.insertAll(calisthenics)
            }
        }

        // 2B. Garante tag "Calistenia" (e "TAF" nos movimentos compartilhados) na base cal_* sem perder tags do usuário
        val existingCalExercises = exerciseDao.getByExternalPrefix("cal_")
        if (existingCalExercises.isNotEmpty()) {
            db.withTransaction {
                existingCalExercises.forEach { ex ->
                    val currentTags = ex.tags.split(",")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                    val currentNorms = currentTags.map { ExerciseCatalogSearchEngine.normalizeText(it) }.toSet()
                    val required = buildList {
                        add("Calistenia")
                        if (ex.externalId in calisthenicsTafOverlapIds) add("TAF")
                    }
                    val missing = required.filter { req ->
                        ExerciseCatalogSearchEngine.normalizeText(req) !in currentNorms
                    }
                    if (missing.isNotEmpty()) {
                        val merged = (currentTags + missing).joinToString(", ")
                        exerciseDao.updateTags(ex.id, merged)
                    }
                }
            }
        }

        // 2C. Ampliação do catálogo BR (Calistenia skills, Musculação, TAF Brasil + Exército e Natação)
        if (exerciseDao.countByExternalPrefix("biofit_") < CATALOG_EXPANSION_EXPECTED_COUNT) {
            val expanded = parseExercisesAsset(context, "catalog_expansion_br_pt.json")
            db.withTransaction {
                exerciseDao.insertAll(expanded)
            }
        }

        // 3. Escadas de progressão de calistenia pré-cadastradas (editáveis)
        if (ladderDao.countLadders() == 0) {
            seedDefaultProgressionLadders(db)
        }

        // 4. Tabela TACO offline (NEPA/Unicamp via raulfdm/taco-api, MIT)
        val dietDao = db.dietDao()
        if (dietDao.countFoods() == 0) {
            val tacoFoods = parseTacoFoodsAsset(context, "taco_foods_pt.json")
            db.withTransaction {
                dietDao.insertFoods(tacoFoods)
            }
        }
    }

    private fun parseTacoFoodsAsset(context: Context, assetName: String): List<FoodEntity> {
        val rawJson = context.assets.open(assetName)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val array = JSONArray(rawJson)
        val now = System.currentTimeMillis()
        val batch = ArrayList<FoodEntity>(array.length())

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val extId = obj.optString("id").takeIf { it.isNotBlank() }
            val name = obj.optString("name").trim()
            if (name.isBlank()) continue
            batch.add(
                FoodEntity(
                    externalId = extId,
                    name = name,
                    category = obj.optString("category", "Outros"),
                    servingDescription = "100 g",
                    servingGrams = 100.0,
                    kcalPer100g = obj.optDouble("kcal", 0.0).coerceAtLeast(0.0),
                    proteinPer100g = obj.optDouble("protein", 0.0).coerceAtLeast(0.0),
                    carbsPer100g = obj.optDouble("carbs", 0.0).coerceAtLeast(0.0),
                    fatPer100g = obj.optDouble("fat", 0.0).coerceAtLeast(0.0),
                    isCustom = false,
                    isArchived = false,
                    createdAt = now,
                )
            )
        }
        return batch
    }

    private fun parseExercisesAsset(context: Context, assetName: String): List<ExerciseEntity> {
        val rawJson = context.assets.open(assetName)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        val array = JSONArray(rawJson)
        val now = System.currentTimeMillis()
        val batch = ArrayList<ExerciseEntity>(array.length())

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val rawMuscle = obj.optString("primaryMuscle", "other")
            val primaryMuscleId = if (rawMuscle in validMuscleIds) rawMuscle else "other"

            val secArray = obj.optJSONArray("secondaryMuscles")
            val secList = if (secArray != null) {
                (0 until secArray.length()).mapNotNull { idx ->
                    secArray.optString(idx).takeIf { it.isNotBlank() }
                }
            } else {
                emptyList()
            }

            val tracking = ExerciseTrackingType.fromName(obj.optString("trackingType")).name

            batch.add(
                ExerciseEntity(
                    externalId = obj.optString("id").takeIf { it.isNotBlank() },
                    namePt = obj.optString("namePt").ifBlank { obj.optString("nameEn") },
                    nameEn = obj.optString("nameEn"),
                    primaryMuscleGroupId = primaryMuscleId,
                    secondaryMusclesPt = secList.joinToString(", "),
                    equipmentPt = obj.optString("equipment", "Peso corporal"),
                    categoryPt = obj.optString("category", "Força"),
                    trackingType = tracking,
                    instructions = obj.optString("instructions", ""),
                    tags = obj.optString("tags", ""),
                    isCustom = false,
                    isArchived = false,
                    createdAt = now,
                )
            )
        }
        return batch
    }

    private data class DefaultStepSeed(
        val title: String,
        val targetHint: String,
        val trackingType: ExerciseTrackingType,
        val externalExerciseId: String,
        val notes: String = "",
    )

    private data class DefaultLadderSeed(
        val externalKey: String,
        val name: String,
        val description: String,
        val primaryMuscleGroupId: String,
        val defaultTrackingType: ExerciseTrackingType,
        val steps: List<DefaultStepSeed>,
    )

    private val defaultLadders = listOf(
        DefaultLadderSeed(
            externalKey = "ladder_pushup",
            name = "Flexão",
            description = "Progrida de degrau apenas quando completar as séries com tronco alinhado, cotovelos a ~45° e sem dor nos ombros ou punhos.",
            primaryMuscleGroupId = "chest",
            defaultTrackingType = ExerciseTrackingType.REPS_ONLY,
            steps = listOf(
                DefaultStepSeed(
                    title = "Flexão na parede",
                    targetHint = "3×12–15 reps com controle",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_wall_pushup",
                    notes = "Excelente para iniciar ou recondicionar ombros e punhos.",
                ),
                DefaultStepSeed(
                    title = "Flexão inclinada",
                    targetHint = "3×10–15 reps em banco firme",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_incline_pushup",
                    notes = "Reduza gradualmente a altura do apoio conforme ficar leve.",
                ),
                DefaultStepSeed(
                    title = "Flexão de joelhos",
                    targetHint = "3×10–12 reps mantendo quadril alinhado",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_knee_pushup",
                ),
                DefaultStepSeed(
                    title = "Flexão normal",
                    targetHint = "3×10–15 reps com amplitude completa",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_standard_pushup",
                ),
                DefaultStepSeed(
                    title = "Flexão declinada",
                    targetHint = "3×8–12 reps com pés elevados",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_decline_pushup",
                ),
                DefaultStepSeed(
                    title = "Flexão arqueira",
                    targetHint = "3×5–8 reps por lado",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_archer_pushup",
                    notes = "Pré-requisito seguro para flexão unilateral.",
                ),
            ),
        ),
        DefaultLadderSeed(
            externalKey = "ladder_pullup",
            name = "Barra fixa",
            description = "Construa força de pegada e controle escapular antes de buscar repetições completas. Interrompa se houver dor anterior no ombro ou cotovelo.",
            primaryMuscleGroupId = "lats",
            defaultTrackingType = ExerciseTrackingType.REPS_ONLY,
            steps = listOf(
                DefaultStepSeed(
                    title = "Pendurar ativo (dead hang / scapular)",
                    targetHint = "3×20–40 s com ombros encaixados",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_active_dead_hang",
                    notes = "Afaste os ombros das orelhas ativando as escápulas.",
                ),
                DefaultStepSeed(
                    title = "Remada australiana",
                    targetHint = "3×10–15 reps peito na barra",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_australian_row",
                ),
                DefaultStepSeed(
                    title = "Barra fixa negativa",
                    targetHint = "3×4–6 descidas lentas (3–5 s)",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_negative_pullup",
                    notes = "Controle a descida inteira sem despencar no final.",
                ),
                DefaultStepSeed(
                    title = "Barra fixa assistida",
                    targetHint = "3×6–10 reps com elástico ou graviton",
                    trackingType = ExerciseTrackingType.ASSISTED,
                    externalExerciseId = "cal_assisted_pullup",
                    notes = "Diminua a assistência aos poucos ao dominar a faixa.",
                ),
                DefaultStepSeed(
                    title = "Barra fixa completa",
                    targetHint = "3×5–10 reps estritas",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_strict_pullup",
                ),
            ),
        ),
        DefaultLadderSeed(
            externalKey = "ladder_dips",
            name = "Paralelas (Dips)",
            description = "Priorize a depressão escapular (ombros longe das orelhas) e amplitude confortável (~90° de cotovelo) para proteger a cápsula anterior do ombro.",
            primaryMuscleGroupId = "triceps",
            defaultTrackingType = ExerciseTrackingType.REPS_ONLY,
            steps = listOf(
                DefaultStepSeed(
                    title = "Apoio estático nas paralelas",
                    targetHint = "3×20–40 s com ombros firmes",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_dip_support_hold",
                ),
                DefaultStepSeed(
                    title = "Mergulho no banco",
                    targetHint = "3×10–15 reps com quadril próximo ao banco",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_bench_dip",
                ),
                DefaultStepSeed(
                    title = "Paralelas negativa",
                    targetHint = "3×4–6 descidas lentas (3–5 s)",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_negative_dip",
                ),
                DefaultStepSeed(
                    title = "Paralelas assistidas",
                    targetHint = "3×6–10 reps com elástico ou graviton",
                    trackingType = ExerciseTrackingType.ASSISTED,
                    externalExerciseId = "cal_assisted_dip",
                ),
                DefaultStepSeed(
                    title = "Paralelas completas",
                    targetHint = "3×6–12 reps controladas",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_full_dip",
                ),
            ),
        ),
        DefaultLadderSeed(
            externalKey = "ladder_squat",
            name = "Agachamento",
            description = "Evolua para variações unilaterais apenas com controle de valgo dinâmico (joelho alinhado ao 2º dedo do pé) e boa mobilidade de tornozelo.",
            primaryMuscleGroupId = "quadriceps",
            defaultTrackingType = ExerciseTrackingType.REPS_ONLY,
            steps = listOf(
                DefaultStepSeed(
                    title = "Agachamento assistido",
                    targetHint = "3×12–15 reps com apoio leve",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_assisted_squat",
                ),
                DefaultStepSeed(
                    title = "Agachamento livre",
                    targetHint = "3×15–20 reps amplitude confortável",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_bodyweight_squat",
                ),
                DefaultStepSeed(
                    title = "Agachamento búlgaro",
                    targetHint = "3×8–12 reps por perna",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_bulgarian_split_squat_bw",
                ),
                DefaultStepSeed(
                    title = "Camarão / assistido unilateral",
                    targetHint = "3×6–10 reps por perna",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_shrimp_squat",
                ),
                DefaultStepSeed(
                    title = "Pistol squat",
                    targetHint = "3×5–8 reps por perna",
                    trackingType = ExerciseTrackingType.REPS_ONLY,
                    externalExerciseId = "cal_pistol_squat",
                ),
            ),
        ),
        DefaultLadderSeed(
            externalKey = "ladder_plank",
            name = "Prancha",
            description = "Mantenha pelve neutra e respiração contínua. Interrompa a série se a lombar começar a afundar — qualidade vale mais que tempo excessivo.",
            primaryMuscleGroupId = "abdominals",
            defaultTrackingType = ExerciseTrackingType.TIME_SECONDS,
            steps = listOf(
                DefaultStepSeed(
                    title = "Prancha inclinada",
                    targetHint = "3×20–40 s em banco estável",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_incline_plank",
                ),
                DefaultStepSeed(
                    title = "Prancha de joelhos",
                    targetHint = "3×25–45 s com pelve neutra",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_knee_plank",
                ),
                DefaultStepSeed(
                    title = "Prancha frontal",
                    targetHint = "3×30–60 s nos antebraços",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_front_plank",
                ),
                DefaultStepSeed(
                    title = "Prancha com toque no ombro",
                    targetHint = "3×30–45 s evitando girar o quadril",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_shoulder_tap_plank",
                ),
                DefaultStepSeed(
                    title = "Prancha RKC / estendida",
                    targetHint = "3×20–40 s com tensão máxima",
                    trackingType = ExerciseTrackingType.TIME_SECONDS,
                    externalExerciseId = "cal_rkc_plank",
                ),
            ),
        ),
    )

    private suspend fun seedDefaultProgressionLadders(db: BiofitDatabase) {
        val ladderDao = db.progressionLadderDao()
        val exerciseDao = db.exerciseDao()
        val now = System.currentTimeMillis()

        db.withTransaction {
            defaultLadders.forEach { seed ->
                val existing = ladderDao.getLadderByExternalKey(seed.externalKey)
                if (existing != null) return@forEach

                val ladderId = ladderDao.insertLadder(
                    ProgressionLadderEntity(
                        externalKey = seed.externalKey,
                        name = seed.name,
                        description = seed.description,
                        primaryMuscleGroupId = seed.primaryMuscleGroupId,
                        defaultTrackingType = seed.defaultTrackingType.name,
                        isCustom = false,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                if (ladderId <= 0L) return@forEach

                val steps = seed.steps.mapIndexed { idx, stepSeed ->
                    val linkedEx = exerciseDao.getByExternalId(stepSeed.externalExerciseId)
                    ProgressionStepEntity(
                        ladderId = ladderId,
                        stepOrder = idx,
                        title = stepSeed.title,
                        targetHint = stepSeed.targetHint,
                        trackingType = stepSeed.trackingType.name,
                        exerciseId = linkedEx?.id,
                        isCompleted = false,
                        notes = stepSeed.notes,
                    )
                }
                ladderDao.insertSteps(steps)
            }
        }
    }
}
