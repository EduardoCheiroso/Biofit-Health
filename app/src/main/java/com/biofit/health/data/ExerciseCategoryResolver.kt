package com.biofit.health.data

import com.biofit.health.data.entity.ExerciseEntity
import java.text.Normalizer
import java.util.Locale

/**
 * Resolve automaticamente o grupo muscular padronizado (muscle_groups.id do Room)
 * para exercícios importados (Hevy CSV, CSV do Biofit, restore de backup) ou
 * registros antigos salvos como "other" / "Outro" / "Outros" / vazio.
 *
 * Ordem de resolução:
 * 1. Base local existente (free-exercise-db, MoveKit, TAF e biblioteca customizada).
 * 2. Dicionário curado de palavras-chave em português e inglês (ignorando acentos,
 *    maiúsculas/minúsculas, pontuação e preposições).
 * 3. Fallback seguro para o grupo padrão existente no banco ("other").
 */
object ExerciseCategoryResolver {

    const val OTHER_MUSCLE_GROUP_ID = "other"

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val PARENS_CONTENT_REGEX = Regex("\\([^)]*\\)")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val STOPWORDS = setOf(
        // Português
        "de", "do", "da", "dos", "das",
        "em", "no", "na", "nos", "nas",
        "com", "sem", "para", "por", "pelo", "pela",
        "e", "a", "o", "as", "os", "ao", "aos", "um", "uma",
        // Inglês
        "of", "on", "in", "the", "with", "without", "for", "to", "at", "and", "by", "from", "into",
    )

    private val EQUIPMENT_QUALIFIERS = setOf(
        // Inglês
        "barbell", "dumbbell", "dumbbells", "cable", "machine", "smith", "band", "bands",
        "kettlebell", "bodyweight", "weighted", "assisted", "ez", "bar", "plate", "rope",
        "leverage", "seated", "standing", "lying", "incline", "decline", "flat", "single",
        "arm", "one", "two", "bilateral", "unilateral", "alternating", "wide", "close",
        "narrow", "grip", "medium", "reverse", "underhand", "overhand", "neutral",
        // Português
        "barra", "halter", "halteres", "polia", "cabo", "maquina", "smith", "elastico",
        "faixa", "kettlebell", "peso", "corporal", "livre", "guiado", "guiada", "sentado",
        "sentada", "em", "pe", "deitado", "deitada", "inclinado", "inclinada", "declinado",
        "declinada", "reto", "reta", "unilateral", "bilateral", "alternado", "alternada",
        "aberto", "aberta", "fechado", "fechada", "pegada", "supinada", "pronada", "neutra",
        "corda", "triangulo", "banco", "solo", "chao",
    )

    /**
     * Nomes padronizados em português correspondentes aos IDs de `muscle_groups` do Biofit-Health.
     */
    val STANDARD_MUSCLE_GROUP_NAMES_PT: Map<String, String> = mapOf(
        "abdominals" to "Abdômen",
        "abductors" to "Abdutores",
        "adductors" to "Adutores",
        "biceps" to "Bíceps",
        "calves" to "Panturrilhas",
        "chest" to "Peitoral",
        "forearms" to "Antebraços",
        "glutes" to "Glúteos",
        "hamstrings" to "Posteriores de coxa",
        "lats" to "Dorsais",
        "lower back" to "Lombar",
        "middle back" to "Costas médias",
        "neck" to "Pescoço",
        "quadriceps" to "Quadríceps",
        "shoulders" to "Ombros",
        "traps" to "Trapézio",
        "triceps" to "Tríceps",
        "full_body" to "Corpo inteiro",
        "cardio_aquatic" to "Cardio / Aquático",
        OTHER_MUSCLE_GROUP_ID to "Outro",
    )

    private val MUSCLE_ID_ALIASES: Map<String, String> = mapOf(
        "abdominals" to "abdominals",
        "abdomen" to "abdominals",
        "abdominal" to "abdominals",
        "abdominais" to "abdominals",
        "abs" to "abdominals",
        "core" to "abdominals",
        "abductors" to "abductors",
        "abdutores" to "abductors",
        "adductors" to "adductors",
        "adutores" to "adductors",
        "biceps" to "biceps",
        "calves" to "calves",
        "panturrilha" to "calves",
        "panturrilhas" to "calves",
        "chest" to "chest",
        "peito" to "chest",
        "peitoral" to "chest",
        "forearms" to "forearms",
        "antebraco" to "forearms",
        "antebracos" to "forearms",
        "glutes" to "glutes",
        "gluteo" to "glutes",
        "gluteos" to "glutes",
        "hamstrings" to "hamstrings",
        "posterior" to "hamstrings",
        "posteriores" to "hamstrings",
        "posteriores coxa" to "hamstrings",
        "isquiotibiais" to "hamstrings",
        "lats" to "lats",
        "dorsal" to "lats",
        "dorsais" to "lats",
        "costas" to "lats",
        "back" to "lats",
        "lower back" to "lower back",
        "lombar" to "lower back",
        "middle back" to "middle back",
        "costas medias" to "middle back",
        "neck" to "neck",
        "pescoco" to "neck",
        "quadriceps" to "quadriceps",
        "perna" to "quadriceps",
        "pernas" to "quadriceps",
        "legs" to "quadriceps",
        "shoulders" to "shoulders",
        "ombro" to "shoulders",
        "ombros" to "shoulders",
        "traps" to "traps",
        "trapezio" to "traps",
        "triceps" to "triceps",
        "full body" to "full_body",
        "full_body" to "full_body",
        "corpo inteiro" to "full_body",
        "cardio aquatic" to "cardio_aquatic",
        "cardio_aquatic" to "cardio_aquatic",
        "cardio aquatico" to "cardio_aquatic",
        "cardio" to "cardio_aquatic",
        "natacao" to "cardio_aquatic",
    )

    private val UNRESOLVED_CATEGORY_TOKENS = setOf(
        "",
        "other",
        "outro",
        "outros",
        "sem categoria",
        "uncategorized",
        "unknown",
        "desconhecido",
        "none",
        "null",
    )

    private data class KeywordRule(
        val muscleGroupId: String,
        val keywords: List<String>,
    )

    /**
     * Regras ordenadas da mais específica para a mais genérica para evitar conflitos
     * (ex.: "leg curl" -> hamstrings antes de "curl" -> biceps; "crucifixo inverso" -> shoulders
     * antes de "crucifixo" -> chest; "nado peito" -> cardio_aquatic antes de "peito" -> chest).
     */
    private val KEYWORD_RULES: List<KeywordRule> = listOf(
        // 1. Natação e aquáticos específicos (antes de "peito"/"costas")
        KeywordRule(
            muscleGroupId = "cardio_aquatic",
            keywords = listOf(
                "natacao", "nado peito", "peito nado", "nado costas", "costas nado",
                "nado crawl", "nado livre", "nado borboleta", "borboleta", "medley",
                "crawl", "freestyle", "breaststroke", "backstroke", "butterfly",
                "swim", "swimming", "piscina", "pool", "flutuacao", "apneia", "aquatico",
            ),
        ),
        // 2. Posteriores de coxa específicos (antes de "curl" / "extensao")
        KeywordRule(
            muscleGroupId = "hamstrings",
            keywords = listOf(
                "leg curl", "hamstring curl", "seated leg curl", "lying leg curl",
                "mesa flexora", "cadeira flexora", "flexora", "stiff",
                "romanian deadlift", "rdl", "deadlift", "levantamento terra", "terra",
                "nordic curl", "nordic hamstring", "flexao nordica", "hamstring", "hamstrings",
                "posterior coxa", "posteriores coxa", "isquiotibiais",
            ),
        ),
        // 3. Antebraços específicos (antes de "curl" / "rosca")
        KeywordRule(
            muscleGroupId = "forearms",
            keywords = listOf(
                "wrist curl", "reverse wrist curl", "rosca punho", "rosca inversa",
                "reverse curl", "forearm", "forearms", "antebraco", "antebracos",
                "farmer walk", "farmers walk", "caminhada fazendeiro", "grip", "pegada",
                "dinamometro", "handgrip",
            ),
        ),
        // 4. Quadríceps específicos (antes de "extension" / "press")
        KeywordRule(
            muscleGroupId = "quadriceps",
            keywords = listOf(
                "leg extension", "cadeira extensora", "extensora", "leg press",
                "hack squat", "hack", "pendulum squat", "sissy squat", "pistol squat", "pistol",
                "bulgarian split squat", "agachamento bulgaro", "bulgaro", "split squat",
                "front squat", "back squat", "goblet squat", "sumo squat", "box squat",
                "squat", "agachamento", "afundo", "passada", "lunge", "lunges",
                "step up", "subida banco", "wall sit", "cadeirinha", "quadriceps",
            ),
        ),
        // 5. Adutores e Abdutores (antes de termos genéricos de perna/glúteo)
        KeywordRule(
            muscleGroupId = "adductors",
            keywords = listOf(
                "cadeira adutora", "adutora", "adutor", "adutores", "hip adduction", "adduction", "adductor", "adductors",
            ),
        ),
        KeywordRule(
            muscleGroupId = "abductors",
            keywords = listOf(
                "cadeira abdutora", "abdutora", "abdutor", "abdutores", "hip abduction", "abduction", "abductor", "abductors",
            ),
        ),
        // 6. Glúteos específicos (antes de "elevacao" e "kickback")
        KeywordRule(
            muscleGroupId = "glutes",
            keywords = listOf(
                "hip thrust", "elevacao pelvica", "glute bridge", "ponte gluteo", "ponte gluteos",
                "glute kickback", "coice gluteo", "coice polia", "glute", "glutes", "gluteo", "gluteos",
                "clamshell", "frog pump",
            ),
        ),
        // 7. Panturrilhas (antes de "elevacao")
        KeywordRule(
            muscleGroupId = "calves",
            keywords = listOf(
                "calf raise", "standing calf", "seated calf", "donkey calf",
                "panturrilha", "panturrilhas", "calf", "calves", "gemeos", "soleo", "gastrocnemio",
            ),
        ),
        // 8. Core / Abdômen específicos (antes de "elevacao" e "remada")
        KeywordRule(
            muscleGroupId = "abdominals",
            keywords = listOf(
                "elevacao perna", "elevacao pernas", "leg raise", "hanging leg raise", "knee raise",
                "abdominal remador", "remador", "abdominal", "abdominais", "abdomen",
                "plank", "prancha", "crunch", "sit up", "situp", "l sit", "lsit", "v up", "vup",
                "canivete", "obliquo", "obliquos", "oblique", "russian twist", "torcao russa",
                "ab wheel", "roda abdominal", "hollow body", "hollow hold", "dead bug",
                "dragon flag", "toes to bar", "infra", "supra", "core", "abs",
            ),
        ),
        // 9. Ombros específicos (antes de "crucifixo"/"fly" e "remada"/"row")
        KeywordRule(
            muscleGroupId = "shoulders",
            keywords = listOf(
                "crucifixo inverso", "crucifixo invertido", "reverse fly", "rear delt",
                "face pull", "remada alta", "upright row",
                "desenvolvimento", "shoulder press", "overhead press", "ohp", "military press",
                "press militar", "arnold press", "elevacao lateral", "elevacao frontal",
                "lateral raise", "front raise", "pike push up", "pike pushup", "handstand",
                "deltoide", "deltoides", "shoulder", "shoulders", "ombro", "ombros",
            ),
        ),
        // 10. Dorsais específicos (antes de "pulley" -> triceps)
        KeywordRule(
            muscleGroupId = "lats",
            keywords = listOf(
                "lat pulldown", "pulldown", "pull down", "puxada", "puxador",
                "pulley frente", "pulley costas", "pulley alto", "pulley aberto", "pulley fechado",
                "barra fixa", "pull up", "pullup", "chin up", "chinup", "dead hang", "pendurar",
                "straight arm pulldown", "pulldown braco estendido", "dorsal", "dorsais", "lat", "lats",
            ),
        ),
        // 11. Trapézio e Lombar
        KeywordRule(
            muscleGroupId = "traps",
            keywords = listOf("encolhimento", "shrug", "shrugs", "trapezio", "traps"),
        ),
        KeywordRule(
            muscleGroupId = "lower back",
            keywords = listOf(
                "hiperextensao", "hyperextension", "back extension", "extensao lombar",
                "good morning", "bom dia", "superman", "lombar", "lower back",
            ),
        ),
        KeywordRule(
            muscleGroupId = "neck",
            keywords = listOf("pescoco", "neck"),
        ),
        // 12. Costas médias (remadas)
        KeywordRule(
            muscleGroupId = "middle back",
            keywords = listOf(
                "remada", "row", "rows", "serrote", "cavalinho", "t bar", "tbar", "costas",
            ),
        ),
        // 13. Peitoral
        KeywordRule(
            muscleGroupId = "chest",
            keywords = listOf(
                "bench press", "supino", "crucifixo", "chest fly", "pec deck", "peck deck",
                "voador", "crossover", "cross over", "flexao", "flexoes", "push up", "pushup",
                "chest press", "peitoral", "peito", "chest", "pullover",
            ),
        ),
        // 14. Tríceps
        KeywordRule(
            muscleGroupId = "triceps",
            keywords = listOf(
                "triceps", "pulley", "testa", "frances", "francesa",
                "skullcrusher", "skull crusher", "pushdown", "push down",
                "kickback", "coice", "dips", "dip", "mergulho", "paralela", "paralelas",
                "extensao cotovelo", "overhead extension",
            ),
        ),
        // 15. Bíceps
        KeywordRule(
            muscleGroupId = "biceps",
            keywords = listOf(
                "curl", "rosca", "biceps", "scott", "preacher", "martelo", "hammer", "concentrada",
            ),
        ),
        // 16. Cardio / Corrida / TAF aeróbico
        KeywordRule(
            muscleGroupId = "cardio_aquatic",
            keywords = listOf(
                "corrida", "correr", "run", "running", "cooper", "tiro", "tiros",
                "shuttle", "vai vem", "esteira", "treadmill", "bicicleta", "bike",
                "ciclismo", "cycling", "ergometrica", "eliptico", "elliptical",
                "pular corda", "jump rope", "corda", "remo ergometro", "rowing",
                "sprint", "caminhada", "walking", "walk", "cardio", "aerobico", "hiit",
                "polichinelo", "jumping jack",
            ),
        ),
        // 17. Corpo inteiro / Funcional
        KeywordRule(
            muscleGroupId = "full_body",
            keywords = listOf(
                "burpee", "burpees", "thruster", "clean", "snatch", "arranco", "arremesso",
                "kettlebell swing", "swing", "turkish get up", "muscle up", "wall ball",
                "corpo inteiro", "full body",
            ),
        ),
    )

    /**
     * Normaliza um texto removendo acentos, pontuação e convertendo para minúsculas.
     */
    fun normalizeText(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val noAccents = DIACRITICS_REGEX.replace(decomposed, "")
        val lower = noAccents.lowercase(Locale.ROOT)
        val cleaned = NON_ALNUM_REGEX.replace(lower, " ")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    /**
     * Remove preposições/artigos (PT e EN) após normalização.
     */
    fun normalizeWithoutStopwords(raw: String): String {
        val norm = normalizeText(raw)
        if (norm.isEmpty()) return ""
        val tokens = norm.split(' ').filter { it.isNotBlank() && it !in STOPWORDS }
        return if (tokens.isNotEmpty()) tokens.joinToString(" ") else norm
    }

    private fun stripParentheses(raw: String): String {
        return PARENS_CONTENT_REGEX.replace(raw, " ").trim()
    }

    private fun extractCoreTokens(raw: String): List<String> {
        val withoutParens = stripParentheses(raw)
        val norm = normalizeText(withoutParens.ifBlank { raw })
        if (norm.isEmpty()) return emptyList()
        val tokens = norm.split(' ').filter {
            it.isNotBlank() && it !in STOPWORDS && it !in EQUIPMENT_QUALIFIERS
        }
        return tokens
    }

    /**
     * Tenta converter uma categoria bruta (ID ou nome em PT/EN) para um ID padronizado do banco.
     * Retorna null se for vazia, nula, "other"/"outro"/"outros" ou desconhecida.
     */
    fun normalizeKnownMuscleGroupId(
        rawCategory: String?,
        validMuscleGroupIds: Set<String> = STANDARD_MUSCLE_GROUP_NAMES_PT.keys,
    ): String? {
        val trimmed = rawCategory?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val norm = normalizeWithoutStopwords(trimmed)
        if (norm in UNRESOLVED_CATEGORY_TOKENS) return null

        if (trimmed in validMuscleGroupIds && trimmed != OTHER_MUSCLE_GROUP_ID) {
            return trimmed
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in validMuscleGroupIds && lower != OTHER_MUSCLE_GROUP_ID) {
            return lower
        }
        val aliased = MUSCLE_ID_ALIASES[norm] ?: MUSCLE_ID_ALIASES[normalizeText(trimmed)]
        if (aliased != null && aliased != OTHER_MUSCLE_GROUP_ID && aliased in validMuscleGroupIds) {
            return aliased
        }
        return null
    }

    /**
     * Indica se a categoria atual está vazia, nula, inválida ou marcada como "Outro(s)"/"other".
     */
    fun needsResolution(
        currentMuscleGroupId: String?,
        validMuscleGroupIds: Set<String> = STANDARD_MUSCLE_GROUP_NAMES_PT.keys,
    ): Boolean {
        return normalizeKnownMuscleGroupId(currentMuscleGroupId, validMuscleGroupIds) == null
    }

    /**
     * Resolve o `primaryMuscleGroupId` padronizado para um exercício.
     *
     * @param exerciseName Nome principal do exercício (PT ou EN).
     * @param alternateName Nome secundário opcional (ex.: `nameEn` quando `exerciseName` é `namePt`).
     * @param currentMuscleGroupId Categoria atual (se já for válida e diferente de "other", é preservada).
     * @param existingExercises Base local existente (free-exercise-db, MoveKit, TAF e customizados).
     * @param validMuscleGroupIds IDs válidos existentes na tabela `muscle_groups`.
     * @param fallbackMuscleGroupId Fallback caso nenhuma regra ou catálogo corresponda.
     */
    fun resolveMuscleGroupId(
        exerciseName: String,
        alternateName: String = "",
        currentMuscleGroupId: String? = null,
        existingExercises: List<ExerciseEntity> = emptyList(),
        validMuscleGroupIds: Set<String> = STANDARD_MUSCLE_GROUP_NAMES_PT.keys,
        fallbackMuscleGroupId: String = OTHER_MUSCLE_GROUP_ID,
    ): String {
        val alreadyValid = normalizeKnownMuscleGroupId(currentMuscleGroupId, validMuscleGroupIds)
        if (alreadyValid != null) return alreadyValid

        val namesToInspect = listOf(exerciseName.trim(), alternateName.trim())
            .filter { it.isNotBlank() }
            .distinct()

        if (namesToInspect.isEmpty()) return fallbackMuscleGroupId

        // 1. Consulta a base local existente (free-exercise-db, MoveKit, TAF e biblioteca customizada)
        if (existingExercises.isNotEmpty()) {
            val fromCatalog = resolveFromCatalog(
                names = namesToInspect,
                existingExercises = existingExercises,
                validMuscleGroupIds = validMuscleGroupIds,
            )
            if (fromCatalog != null) return fromCatalog
        }

        // 2. Dicionário de palavras-chave PT/EN
        for (name in namesToInspect) {
            val fromDict = resolveFromKeywordDictionary(name, validMuscleGroupIds)
            if (fromDict != null) return fromDict
        }

        return fallbackMuscleGroupId
    }

    /**
     * Retorna o nome em português do grupo muscular resolvido (útil para fallback em gráficos/analytics).
     */
    fun resolveMuscleGroupNamePt(
        exerciseName: String,
        currentMuscleGroupNamePt: String? = null,
        existingExercises: List<ExerciseEntity> = emptyList(),
    ): String {
        val currentTrimmed = currentMuscleGroupNamePt?.trim().orEmpty()
        if (currentTrimmed.isNotEmpty() && normalizeWithoutStopwords(currentTrimmed) !in UNRESOLVED_CATEGORY_TOKENS) {
            return currentTrimmed
        }
        val resolvedId = resolveMuscleGroupId(
            exerciseName = exerciseName,
            existingExercises = existingExercises,
        )
        return STANDARD_MUSCLE_GROUP_NAMES_PT[resolvedId] ?: "Outro"
    }

    private fun resolveFromCatalog(
        names: List<String>,
        existingExercises: List<ExerciseEntity>,
        validMuscleGroupIds: Set<String>,
    ): String? {
        val categorizedCatalog = existingExercises.filter { ex ->
            !needsResolution(ex.primaryMuscleGroupId, validMuscleGroupIds)
        }
        if (categorizedCatalog.isEmpty()) return null

        for (rawName in names) {
            val fullNorm = normalizeText(rawName)
            val fullNoStop = normalizeWithoutStopwords(rawName)
            val baseNorm = normalizeText(stripParentheses(rawName))
            val baseNoStop = normalizeWithoutStopwords(stripParentheses(rawName))
            val queryCoreTokens = extractCoreTokens(rawName).toSet()

            // 1A. Match exato por nome completo ou nome base (sem equipamento entre parênteses)
            for (ex in categorizedCatalog) {
                val ptNorm = normalizeText(ex.namePt)
                val enNorm = normalizeText(ex.nameEn)
                if (fullNorm.isNotEmpty() && (ptNorm == fullNorm || enNorm == fullNorm)) {
                    return ex.primaryMuscleGroupId
                }
                val ptBase = normalizeText(stripParentheses(ex.namePt))
                val enBase = normalizeText(stripParentheses(ex.nameEn))
                if (baseNorm.isNotEmpty() && (ptBase == baseNorm || enBase == baseNorm)) {
                    return ex.primaryMuscleGroupId
                }
                val ptNoStop = normalizeWithoutStopwords(stripParentheses(ex.namePt))
                val enNoStop = normalizeWithoutStopwords(stripParentheses(ex.nameEn))
                if (baseNoStop.isNotEmpty() && (ptNoStop == baseNoStop || enNoStop == baseNoStop || ptNoStop == fullNoStop || enNoStop == fullNoStop)) {
                    return ex.primaryMuscleGroupId
                }
            }

            // 1B. Match por conjunto exato de tokens principais (ignorando preposições e equipamento)
            if (queryCoreTokens.isNotEmpty()) {
                var bestMatch: Pair<String, Double>? = null
                for (ex in categorizedCatalog) {
                    val candidateSets = listOf(
                        extractCoreTokens(ex.namePt).toSet(),
                        extractCoreTokens(ex.nameEn).toSet(),
                    ).filter { it.isNotEmpty() }

                    for (candTokens in candidateSets) {
                        if (candTokens == queryCoreTokens) {
                            return ex.primaryMuscleGroupId
                        }
                        if (queryCoreTokens.size >= 2 && candTokens.containsAll(queryCoreTokens)) {
                            val precision = queryCoreTokens.size.toDouble() / candTokens.size.toDouble()
                            if (precision >= 0.5 && (bestMatch == null || precision > bestMatch.second)) {
                                bestMatch = ex.primaryMuscleGroupId to precision
                            }
                        }
                    }
                }
                if (bestMatch != null) return bestMatch.first
            }
        }

        return null
    }

    private fun resolveFromKeywordDictionary(
        rawName: String,
        validMuscleGroupIds: Set<String>,
    ): String? {
        val fullNorm = normalizeText(rawName)
        val noStopNorm = normalizeWithoutStopwords(rawName)
        if (fullNorm.isEmpty()) return null

        val paddedFull = " $fullNorm "
        val paddedNoStop = " $noStopNorm "

        for (rule in KEYWORD_RULES) {
            if (rule.muscleGroupId !in validMuscleGroupIds) continue
            for (keyword in rule.keywords) {
                val paddedKw = " $keyword "
                if (paddedFull.contains(paddedKw) || paddedNoStop.contains(paddedKw)) {
                    return rule.muscleGroupId
                }
            }
        }
        return null
    }
}
