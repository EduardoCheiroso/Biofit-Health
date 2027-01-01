package com.biofit.health.data

import com.biofit.health.data.dao.ExerciseWithMuscle
import java.text.Normalizer
import java.util.Locale

enum class ExerciseMuscleFilter(
    val labelPt: String,
    val muscleIds: Set<String>,
) {
    ALL("Todos os músculos", emptySet()),
    CHEST("Peito", setOf("chest")),
    BACK("Dorsais", setOf("lats", "middle back", "traps", "lower back")),
    SHOULDERS("Ombros", setOf("shoulders", "neck")),
    BICEPS("Bíceps", setOf("biceps")),
    TRICEPS("Tríceps", setOf("triceps")),
    FOREARMS("Antebraço", setOf("forearms")),
    QUADRICEPS("Quadríceps", setOf("quadriceps", "adductors", "abductors")),
    HAMSTRINGS("Posteriores", setOf("hamstrings")),
    GLUTES("Glúteos", setOf("glutes")),
    CALVES("Panturrilhas", setOf("calves")),
    ABS_CORE("Abdômen/Core", setOf("abdominals")),
    FULL_BODY("Corpo inteiro", setOf("full_body", "other")),
    CARDIO_AQUATIC("Cardio/Aquático", setOf("cardio_aquatic")),
    ;

    fun matches(ex: ExerciseWithMuscle): Boolean {
        if (this == ALL) return true
        val normCat = ExerciseCatalogSearchEngine.normalizeText(ex.categoryPt)
        val isCardioOrAquatic = ex.primaryMuscleGroupId == "cardio_aquatic" ||
            normCat.contains("cardio") ||
            normCat.contains("aquatic") ||
            normCat.contains("natacao") ||
            ex.tagList.any { ExerciseCatalogSearchEngine.normalizeText(it) == "natacao" }

        return when (this) {
            CARDIO_AQUATIC -> isCardioOrAquatic
            FULL_BODY -> ex.primaryMuscleGroupId in muscleIds && !isCardioOrAquatic
            else -> ex.primaryMuscleGroupId in muscleIds
        }
    }
}

enum class ExerciseEquipmentFilter(
    val labelPt: String,
) {
    ALL("Todos os equipamentos"),
    BODYWEIGHT("Peso corporal"),
    BARBELL("Barra"),
    DUMBBELL("Halteres"),
    MACHINE("Máquina"),
    CABLE("Cabo/Polia"),
    BAND("Elástico"),
    KETTLEBELL("Kettlebell"),
    PARALLELS_RINGS("Paralelas/Argolas"),
    POOL_NONE("Piscina/Nenhum"),
    ;

    fun matches(ex: ExerciseWithMuscle): Boolean {
        if (this == ALL) return true
        val eq = ExerciseCatalogSearchEngine.normalizeText(ex.equipmentPt)
        val name = ExerciseCatalogSearchEngine.normalizeText(ex.namePt)
        return when (this) {
            ALL -> true
            BODYWEIGHT -> eq.contains("peso corporal") || eq.contains("bodyweight")
            BARBELL -> eq.contains("barra") || (eq.contains("peso corporal") && name.contains("barra fixa"))
            DUMBBELL -> eq.contains("halter")
            MACHINE -> eq.contains("maquina") || eq.contains("smith")
            CABLE -> eq.contains("polia") || eq.contains("cabo")
            BAND -> eq.contains("elastico") || eq.contains("faixa") || eq.contains("band")
            KETTLEBELL -> eq.contains("kettlebell")
            PARALLELS_RINGS -> eq.contains("paralela") || eq.contains("argola") ||
                eq.contains("paralette") || name.contains("paralela") || name.contains("argola")
            POOL_NONE -> eq.contains("piscina") || eq.contains("nenhum") ||
                eq.contains("pista") || eq.contains("corda") || eq.contains("agua") ||
                eq.contains("dinamometro") || eq.contains("outro") ||
                ex.tagList.any { ExerciseCatalogSearchEngine.normalizeText(it) == "natacao" }
        }
    }
}

data class ExerciseFilterState(
    val query: String = "",
    val onlyMyLibrary: Boolean = false,
    val onlyFavorites: Boolean = false,
    val onlyCustom: Boolean = false,
    val selectedTag: String? = null,
    val muscleFilter: ExerciseMuscleFilter = ExerciseMuscleFilter.ALL,
    val equipmentFilter: ExerciseEquipmentFilter = ExerciseEquipmentFilter.ALL,
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            onlyFavorites ||
            onlyCustom ||
            selectedTag != null ||
            muscleFilter != ExerciseMuscleFilter.ALL ||
            equipmentFilter != ExerciseEquipmentFilter.ALL

    val hasTagOrObjectiveFilter: Boolean
        get() = onlyFavorites || onlyCustom || selectedTag != null

    fun cleared(): ExerciseFilterState = copy(
        query = "",
        onlyFavorites = false,
        onlyCustom = false,
        selectedTag = null,
        muscleFilter = ExerciseMuscleFilter.ALL,
        equipmentFilter = ExerciseEquipmentFilter.ALL,
    )
}

object ExerciseCatalogSearchEngine {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val THOUSANDS_DOT_REGEX = Regex("(?<=\\d)\\.(?=\\d{3}(?!\\d))")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    val DEFAULT_OBJECTIVE_TAGS: List<String> = listOf("Calistenia", "TAF", "Natação")
    private val DEFAULT_TAG_NORMS: Set<String> = DEFAULT_OBJECTIVE_TAGS.map { normalizeText(it) }.toSet()

    private val STOPWORDS = setOf(
        "de", "do", "da", "dos", "das",
        "em", "no", "na", "nos", "nas",
        "com", "para", "por", "e", "a", "o", "as", "os",
    )

    private val MUSCLE_ALIASES: Map<String, String> = mapOf(
        "chest" to "peito peitoral chest",
        "lats" to "dorsal dorsais costas lat lats",
        "middle back" to "costas dorsal dorsais meio costas back",
        "lower back" to "lombar costas lower back",
        "traps" to "trapezio costas dorsal traps",
        "shoulders" to "ombro ombros deltoide deltoides shoulder shoulders",
        "neck" to "pescoco ombro neck",
        "biceps" to "biceps braco bracos",
        "triceps" to "triceps braco bracos",
        "forearms" to "antebraco antebracos pegada grip forearm",
        "quadriceps" to "quadriceps perna pernas coxa coxas leg legs",
        "adductors" to "adutor adutores coxa perna",
        "abductors" to "abdutor abdutores coxa perna quadril",
        "hamstrings" to "posterior posteriores isquiotibiais coxa perna leg",
        "glutes" to "gluteo gluteos quadril hip",
        "calves" to "panturrilha panturrilhas gemeos calf calves",
        "abdominals" to "abdomen abdominal abdominais core abs prancha",
        "full_body" to "corpo inteiro funcional full body",
        "cardio_aquatic" to "cardio aquatico piscina natacao corrida aerobico",
        "other" to "corpo inteiro funcional outro",
    )

    fun isPersonalTag(tag: String): Boolean {
        val norm = normalizeText(tag)
        return norm.isNotBlank() && norm !in DEFAULT_TAG_NORMS
    }

    fun isSwimmingExercise(ex: ExerciseWithMuscle): Boolean {
        val tagNorms = ex.tagList.map { normalizeText(it) }.filter { it.isNotBlank() }
        return "natacao" in tagNorms
    }

    fun isExclusiveSwimmingExercise(ex: ExerciseWithMuscle): Boolean {
        val tagNorms = ex.tagList.map { normalizeText(it) }.filter { it.isNotBlank() }
        return tagNorms.isNotEmpty() && tagNorms.all { it == "natacao" }
    }

    fun isInMyLibrary(ex: ExerciseWithMuscle): Boolean {
        return ex.isCustom || ex.isFavorite || ex.tagList.any { isPersonalTag(it) }
    }

    fun primaryTagOrLabel(ex: ExerciseWithMuscle): String {
        val tags = ex.tagList
        val personal = tags.firstOrNull { isPersonalTag(it) }
        if (personal != null) return "#$personal"
        if (tags.isNotEmpty()) return tags.first()
        return ex.trackingTypeEnum.shortLabelPt
    }

    fun customTagsFrom(exercises: List<ExerciseWithMuscle>): List<String> {
        return exercises
            .asSequence()
            .flatMap { it.tagList.asSequence() }
            .filter { isPersonalTag(it) }
            .distinctBy { normalizeText(it) }
            .sortedBy { normalizeText(it) }
            .toList()
    }

    fun normalizeText(raw: String): String {
        if (raw.isBlank()) return ""
        val withoutDots = THOUSANDS_DOT_REGEX.replace(raw, "")
        val decomposed = Normalizer.normalize(withoutDots, Normalizer.Form.NFD)
        val noAccents = DIACRITICS_REGEX.replace(decomposed, "")
        val lower = noAccents.lowercase(Locale.ROOT)
        val cleaned = NON_ALNUM_REGEX.replace(lower, " ")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun tokenizeQuery(query: String): List<String> {
        val norm = normalizeText(query)
        if (norm.isBlank()) return emptyList()
        val rawTokens = norm.split(' ').filter { it.isNotBlank() }
        val filtered = rawTokens.filter { it !in STOPWORDS }
        return if (filtered.isNotEmpty()) filtered else rawTokens
    }

    fun stemToken(token: String): String {
        if (token.length <= 3) return token
        return when {
            token.endsWith("oes") && token.length >= 5 -> token.dropLast(3) + "ao"
            token.endsWith("aes") && token.length >= 5 -> token.dropLast(3) + "ao"
            token.endsWith("ais") && token.length >= 5 -> token.dropLast(3) + "al"
            token.endsWith("eis") && token.length >= 5 -> token.dropLast(3) + "el"
            token.endsWith("ois") && token.length >= 5 -> token.dropLast(3) + "ol"
            token.endsWith("ns") && token.length >= 4 -> token.dropLast(2) + "m"
            (token.endsWith("res") || token.endsWith("zes") || token.endsWith("ses")) && token.length >= 5 ->
                token.dropLast(2)
            token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
            else -> token
        }
    }

    data class IndexedField(
        val text: String,
        val words: List<String>,
        val stems: Set<String>,
    )

    data class IndexedExercise(
        val exercise: ExerciseWithMuscle,
        val namePt: IndexedField,
        val nameEn: IndexedField,
        val tags: IndexedField,
        val primaryMuscle: IndexedField,
        val equipment: IndexedField,
        val extra: IndexedField,
        val normalizedTagSet: Set<String>,
        val isCalisthenics: Boolean,
        val inMyLibrary: Boolean,
    )

    private fun buildField(raw: String): IndexedField {
        val norm = normalizeText(raw)
        if (norm.isEmpty()) return IndexedField("", emptyList(), emptySet())
        val words = norm.split(' ').filter { it.isNotBlank() }
        val stems = words.mapTo(HashSet(words.size)) { stemToken(it) }
        return IndexedField(norm, words, stems)
    }

    fun buildIndex(exercises: List<ExerciseWithMuscle>): List<IndexedExercise> {
        return exercises.map { ex ->
            val muscleAliases = MUSCLE_ALIASES[ex.primaryMuscleGroupId].orEmpty()
            val primaryMuscleText = "${ex.primaryMuscleNamePt} $muscleAliases"
            val tagNorms = ex.tagList.mapTo(HashSet()) { normalizeText(it) }
            val normCat = normalizeText(ex.categoryPt)
            val isCal = "calistenia" in tagNorms ||
                normCat == "calistenia" ||
                ex.trackingTypeEnum.isCalisthenicsFriendly

            IndexedExercise(
                exercise = ex,
                namePt = buildField(ex.namePt),
                nameEn = buildField(ex.nameEn),
                tags = buildField(ex.tags),
                primaryMuscle = buildField(primaryMuscleText),
                equipment = buildField(ex.equipmentPt),
                extra = buildField("${ex.secondaryMusclesPt} ${ex.categoryPt} ${ex.technicalNotes} ${ex.trackingTypeEnum.shortLabelPt}"),
                normalizedTagSet = tagNorms,
                isCalisthenics = isCal,
                inMyLibrary = isInMyLibrary(ex),
            )
        }
    }

    private enum class FieldMatchKind {
        NONE,
        SUBSTRING,
        PREFIX,
        EXACT_OR_STEM,
    }

    private fun matchField(field: IndexedField, token: String, stem: String): FieldMatchKind {
        if (field.text.isEmpty()) return FieldMatchKind.NONE
        if (token in field.stems || stem in field.stems) {
            return FieldMatchKind.EXACT_OR_STEM
        }
        if (field.words.any { it == token || it.startsWith(token) || it.startsWith(stem) }) {
            return FieldMatchKind.PREFIX
        }
        if (stem.length >= 3 && (field.text.contains(token) || field.text.contains(stem))) {
            return FieldMatchKind.SUBSTRING
        }
        return FieldMatchKind.NONE
    }

    fun filterAndRank(
        index: List<IndexedExercise>,
        state: ExerciseFilterState,
    ): List<ExerciseWithMuscle> {
        val selectedTagNorm = state.selectedTag?.let { normalizeText(it) }?.takeIf { it.isNotBlank() }
        val queryTokens = tokenizeQuery(state.query)
        val queryStems = queryTokens.map { stemToken(it) }
        val queryPhraseNorm = queryTokens.joinToString(" ")
        val rawQueryNorm = normalizeText(state.query)

        if (queryTokens.isEmpty()) {
            return index.asSequence()
                .filter { item -> matchesStructuredFilters(item, state, selectedTagNorm) }
                .map { it.exercise }
                .toList()
        }

        val scored = ArrayList<Pair<ExerciseWithMuscle, Int>>(64)

        for (item in index) {
            if (!matchesStructuredFilters(item, state, selectedTagNorm)) continue

            var totalScore = 0
            var allMatched = true
            var allInNamePt = true

            for (i in queryTokens.indices) {
                val tok = queryTokens[i]
                val stem = queryStems[i]

                val ptMatch = matchField(item.namePt, tok, stem)
                if (ptMatch == FieldMatchKind.NONE) {
                    allInNamePt = false
                }

                val tokenScore = when (ptMatch) {
                    FieldMatchKind.EXACT_OR_STEM -> 120
                    FieldMatchKind.PREFIX -> 95
                    FieldMatchKind.SUBSTRING -> 65
                    FieldMatchKind.NONE -> {
                        val enMatch = matchField(item.nameEn, tok, stem)
                        when (enMatch) {
                            FieldMatchKind.EXACT_OR_STEM -> 85
                            FieldMatchKind.PREFIX -> 70
                            FieldMatchKind.SUBSTRING -> 50
                            FieldMatchKind.NONE -> {
                                val tagMatch = matchField(item.tags, tok, stem)
                                if (tagMatch != FieldMatchKind.NONE) {
                                    60
                                } else {
                                    val muscleMatch = matchField(item.primaryMuscle, tok, stem)
                                    if (muscleMatch != FieldMatchKind.NONE) {
                                        42
                                    } else {
                                        val eqMatch = matchField(item.equipment, tok, stem)
                                        if (eqMatch != FieldMatchKind.NONE) {
                                            30
                                        } else {
                                            val extraMatch = matchField(item.extra, tok, stem)
                                            if (extraMatch != FieldMatchKind.NONE) 18 else 0
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (tokenScore == 0) {
                    allMatched = false
                    break
                }
                totalScore += tokenScore
            }

            if (!allMatched) continue

            if (allInNamePt) totalScore += 150

            // Exact phrase boosts on PT and EN names
            if (rawQueryNorm.isNotEmpty()) {
                when {
                    item.namePt.text == rawQueryNorm || item.namePt.text == queryPhraseNorm -> totalScore += 1000
                    item.namePt.text.startsWith(rawQueryNorm) || item.namePt.text.startsWith(queryPhraseNorm) -> totalScore += 700
                    item.namePt.text.contains(rawQueryNorm) || item.namePt.text.contains(queryPhraseNorm) -> totalScore += 500
                }
                when {
                    item.nameEn.text == rawQueryNorm || item.nameEn.text == queryPhraseNorm -> totalScore += 650
                    item.nameEn.text.startsWith(rawQueryNorm) || item.nameEn.text.startsWith(queryPhraseNorm) -> totalScore += 420
                    item.nameEn.text.contains(rawQueryNorm) || item.nameEn.text.contains(queryPhraseNorm) -> totalScore += 300
                }
            }

            if (item.exercise.isFavorite) totalScore += 12
            if (item.exercise.isCustom) totalScore += 6

            scored.add(item.exercise to totalScore)
        }

        scored.sortWith(
            compareByDescending<Pair<ExerciseWithMuscle, Int>> { it.second }
                .thenByDescending { it.first.isFavorite }
                .thenByDescending { it.first.isCustom }
                .thenBy { it.first.namePt.lowercase(Locale.ROOT) }
        )

        return scored.map { it.first }
    }

    private fun matchesStructuredFilters(
        item: IndexedExercise,
        state: ExerciseFilterState,
        selectedTagNorm: String?,
    ): Boolean {
        val ex = item.exercise
        if (state.onlyMyLibrary && !item.inMyLibrary) return false
        if (state.onlyFavorites && !ex.isFavorite) return false
        if (state.onlyCustom && !ex.isCustom) return false

        if (selectedTagNorm != null) {
            val matchesTag = when (selectedTagNorm) {
                "calistenia" -> item.isCalisthenics
                else -> selectedTagNorm in item.normalizedTagSet
            }
            if (!matchesTag) return false
        }

        if (!state.muscleFilter.matches(ex)) return false
        if (!state.equipmentFilter.matches(ex)) return false
        return true
    }

    @JvmName("filterAndRankExercises")
    fun filterAndRank(
        exercises: List<ExerciseWithMuscle>,
        state: ExerciseFilterState,
    ): List<ExerciseWithMuscle> {
        return filterAndRank(buildIndex(exercises), state)
    }
}
