package com.biofit.health.data

/**
 * Níveis discretos de intensidade de volume de séries para o Mapa Muscular 2D.
 */
enum class MuscleIntensityLevel {
    NONE,
    LOW,
    MODERATE,
    HIGH,
}

data class MuscleRegionStat(
    val region: BodyRegion,
    val displayNamePt: String,
    val workingSets: Int,
    val intensity: MuscleIntensityLevel,
    val breakdownLabel: String? = null,
) {
    fun summaryText(): String {
        val setsLabel = if (workingSets == 1) "1 série" else "$workingSets séries"
        return if (!breakdownLabel.isNullOrBlank()) {
            "$displayNamePt: $setsLabel ($breakdownLabel)"
        } else {
            "$displayNamePt: $setsLabel"
        }
    }
}

data class MuscleHeatmapState(
    val regionStats: Map<BodyRegion, MuscleRegionStat>,
    val maxSets: Int,
    val totalWorkingSets: Int,
    val activeMuscleCount: Int,
) {
    fun statFor(region: BodyRegion): MuscleRegionStat {
        return regionStats[region] ?: MuscleRegionStat(
            region = region,
            displayNamePt = MuscleHeatmapMapper.displayNamePtForRegion(region),
            workingSets = 0,
            intensity = MuscleIntensityLevel.NONE,
        )
    }

    companion object {
        val EMPTY = MuscleHeatmapState(
            regionStats = emptyMap(),
            maxSets = 0,
            totalWorkingSets = 0,
            activeMuscleCount = 0,
        )
    }
}

/**
 * Mapeia IDs padronizados da tabela `muscle_groups` do Room para as regiões anatômicas
 * do `BodyHighlighterPaths` e calcula o nível de intensidade por volume de séries.
 */
object MuscleHeatmapMapper {

    /**
     * IDs padronizados de `muscle_groups` suportados no mapa muscular 2D.
     */
    fun mapMuscleGroupIdToRegions(muscleGroupId: String): List<BodyRegion> {
        val normalized = normalizeMuscleGroupId(muscleGroupId) ?: return emptyList()
        return when (normalized) {
            "chest" -> listOf(BodyRegion.CHEST)
            "lats" -> listOf(BodyRegion.UPPER_BACK)
            "middle back" -> listOf(BodyRegion.UPPER_BACK)
            "lower back" -> listOf(BodyRegion.LOWER_BACK)
            "traps" -> listOf(BodyRegion.TRAPEZIUS)
            "quadriceps" -> listOf(BodyRegion.QUADRICEPS)
            "hamstrings" -> listOf(BodyRegion.HAMSTRING)
            "glutes" -> listOf(BodyRegion.GLUTEAL)
            "calves" -> listOf(BodyRegion.CALVES, BodyRegion.LEFT_SOLEUS, BodyRegion.RIGHT_SOLEUS)
            "adductors" -> listOf(BodyRegion.ADDUCTOR)
            "abductors" -> listOf(BodyRegion.ABDUCTORS)
            "shoulders" -> listOf(BodyRegion.FRONT_DELTOIDS, BodyRegion.BACK_DELTOIDS)
            "biceps" -> listOf(BodyRegion.BICEPS)
            "triceps" -> listOf(BodyRegion.TRICEPS)
            "forearms" -> listOf(BodyRegion.FOREARM)
            "abdominals" -> listOf(BodyRegion.ABS, BodyRegion.OBLIQUES)
            "neck" -> listOf(BodyRegion.NECK)
            else -> emptyList()
        }
    }

    fun normalizeMuscleGroupId(rawIdOrName: String?): String? {
        if (rawIdOrName.isNullOrBlank()) return null
        val trimmed = rawIdOrName.trim().lowercase()
        if (trimmed in ExerciseCategoryResolver.STANDARD_MUSCLE_GROUP_NAMES_PT) {
            return trimmed
        }
        return ExerciseCategoryResolver.normalizeKnownMuscleGroupId(rawIdOrName)
    }

    /**
     * Calcula o nível de intensidade relativo ao maior volume do período/sessão:
     * - 0 séries -> NONE
     * - até 34% do máximo -> LOW
     * - até 67% do máximo -> MODERATE
     * - acima de 67% do máximo -> HIGH
     */
    fun calculateIntensity(workingSets: Int, maxWorkingSets: Int): MuscleIntensityLevel {
        if (workingSets <= 0 || maxWorkingSets <= 0) return MuscleIntensityLevel.NONE
        val ratio = workingSets.toFloat() / maxWorkingSets.toFloat()
        return when {
            ratio <= 0.34f -> MuscleIntensityLevel.LOW
            ratio <= 0.67f -> MuscleIntensityLevel.MODERATE
            else -> MuscleIntensityLevel.HIGH
        }
    }

    fun displayNamePtForRegion(region: BodyRegion): String = when (region) {
        BodyRegion.CHEST -> "Peitoral"
        BodyRegion.OBLIQUES, BodyRegion.ABS -> "Abdômen"
        BodyRegion.BICEPS -> "Bíceps"
        BodyRegion.TRICEPS -> "Tríceps"
        BodyRegion.NECK -> "Pescoço"
        BodyRegion.FRONT_DELTOIDS, BodyRegion.BACK_DELTOIDS -> "Ombros"
        BodyRegion.ABDUCTORS -> "Abdutores"
        BodyRegion.ADDUCTOR -> "Adutores"
        BodyRegion.QUADRICEPS -> "Quadríceps"
        BodyRegion.HAMSTRING -> "Posteriores de coxa"
        BodyRegion.GLUTEAL -> "Glúteos"
        BodyRegion.CALVES, BodyRegion.LEFT_SOLEUS, BodyRegion.RIGHT_SOLEUS -> "Panturrilhas"
        BodyRegion.FOREARM -> "Antebraços"
        BodyRegion.TRAPEZIUS -> "Trapézio"
        BodyRegion.UPPER_BACK -> "Costas (Dorsais / Médias)"
        BodyRegion.LOWER_BACK -> "Lombar"
        BodyRegion.HEAD -> "Cabeça"
        BodyRegion.KNEES -> "Joelhos"
    }

    /**
     * Agrupa as entradas de volume muscular (`MuscleVolumeEntry`) nas regiões do mapa 2D.
     */
    fun buildHeatmapState(entries: List<MuscleVolumeEntry>): MuscleHeatmapState {
        if (entries.isEmpty()) return MuscleHeatmapState.EMPTY

        val setsByRegion = LinkedHashMap<BodyRegion, Int>()
        val sourceDetailsByRegion = LinkedHashMap<BodyRegion, MutableMap<String, Int>>()
        var totalWorkingSets = 0
        val activeGroupIds = LinkedHashSet<String>()

        for (entry in entries) {
            if (entry.workingSets <= 0) continue
            val resolvedId = normalizeMuscleGroupId(entry.muscleGroupId)
                ?: normalizeMuscleGroupId(entry.muscleGroupName)
                ?: continue
            val regions = mapMuscleGroupIdToRegions(resolvedId)
            if (regions.isEmpty()) continue

            totalWorkingSets += entry.workingSets
            activeGroupIds.add(resolvedId)

            val labelPt = ExerciseCategoryResolver.STANDARD_MUSCLE_GROUP_NAMES_PT[resolvedId]
                ?: entry.muscleGroupName

            for (region in regions) {
                setsByRegion[region] = (setsByRegion[region] ?: 0) + entry.workingSets
                val detailMap = sourceDetailsByRegion.getOrPut(region) { LinkedHashMap() }
                detailMap[labelPt] = (detailMap[labelPt] ?: 0) + entry.workingSets
            }
        }

        if (setsByRegion.isEmpty()) return MuscleHeatmapState.EMPTY

        val maxSets = setsByRegion.values.maxOrNull() ?: 0
        val stats = LinkedHashMap<BodyRegion, MuscleRegionStat>(setsByRegion.size)

        for ((region, sets) in setsByRegion) {
            val details = sourceDetailsByRegion[region].orEmpty()
            val displayName = if (details.size == 1) {
                details.keys.first()
            } else {
                displayNamePtForRegion(region)
            }
            val breakdown = if (details.size > 1) {
                details.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            } else {
                null
            }
            stats[region] = MuscleRegionStat(
                region = region,
                displayNamePt = displayName,
                workingSets = sets,
                intensity = calculateIntensity(sets, maxSets),
                breakdownLabel = breakdown,
            )
        }

        return MuscleHeatmapState(
            regionStats = stats,
            maxSets = maxSets,
            totalWorkingSets = totalWorkingSets,
            activeMuscleCount = activeGroupIds.size,
        )
    }
}
