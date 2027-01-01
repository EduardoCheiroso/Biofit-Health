package com.biofit.health.data

import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.entity.ExerciseTrackingType
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ExerciseCatalogSearchEngineTest {

    private lateinit var catalog: List<ExerciseWithMuscle>
    private lateinit var index: List<ExerciseCatalogSearchEngine.IndexedExercise>

    private val muscleNames = mapOf(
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
        "other" to "Outro",
    )

    private fun resolveAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Asset $name não encontrado em ${candidates.map { it.absolutePath }}")
    }

    private fun loadExercisesFromAsset(assetName: String, startId: Long, defaultTag: String = ""): List<ExerciseWithMuscle> {
        val raw = resolveAssetFile(assetName).readText(Charsets.UTF_8)
        val array = JSONArray(raw)
        val list = ArrayList<ExerciseWithMuscle>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val muscleId = obj.optString("primaryMuscle", "other")
            val secArr = obj.optJSONArray("secondaryMuscles")
            val sec = if (secArr != null) {
                (0 until secArr.length()).map { secArr.optString(it) }.filter { it.isNotBlank() }.joinToString(", ")
            } else {
                ""
            }
            val rawTags = obj.optString("tags", "").ifBlank { defaultTag }
            list.add(
                ExerciseWithMuscle(
                    id = startId + i,
                    externalId = obj.optString("id"),
                    namePt = obj.optString("namePt"),
                    nameEn = obj.optString("nameEn"),
                    primaryMuscleGroupId = muscleId,
                    primaryMuscleNamePt = muscleNames[muscleId] ?: "Outro",
                    secondaryMusclesPt = sec,
                    equipmentPt = obj.optString("equipment", "Peso corporal"),
                    categoryPt = obj.optString("category", "Força"),
                    trackingType = ExerciseTrackingType.fromName(obj.optString("trackingType")).name,
                    minIncrementKg = null,
                    instructions = obj.optString("instructions", ""),
                    technicalNotes = "",
                    isFavorite = false,
                    tags = rawTags,
                    isCustom = false,
                    isArchived = false,
                )
            )
        }
        return list
    }

    @Before
    fun setUp() {
        val calBase = loadExercisesFromAsset("calisthenics_movekit_pt.json", startId = 1L, defaultTag = "Calistenia")
        val expanded = loadExercisesFromAsset("catalog_expansion_br_pt.json", startId = 1000L)
        val customEx = ExerciseWithMuscle(
            id = 9999L,
            externalId = null,
            namePt = "Mobilidade de Ombro com Bastão",
            nameEn = "Shoulder Dislocates",
            primaryMuscleGroupId = "shoulders",
            primaryMuscleNamePt = "Ombros",
            secondaryMusclesPt = "",
            equipmentPt = "Elástico",
            categoryPt = "Alongamento",
            trackingType = ExerciseTrackingType.REPS_ONLY.name,
            minIncrementKg = null,
            instructions = "",
            technicalNotes = "Aquecimento antes de supino",
            isFavorite = true,
            tags = "Reabilitação",
            isCustom = true,
            isArchived = false,
        )
        catalog = calBase + expanded + customEx
        index = ExerciseCatalogSearchEngine.buildIndex(catalog)
    }

    @Test
    fun `normalization removes accents punctuation and stopwords`() {
        assertEquals("bulgaro", ExerciseCatalogSearchEngine.normalizeText("Búlgaro"))
        assertEquals("natacao", ExerciseCatalogSearchEngine.normalizeText("Natação"))
        assertEquals("corrida 2400m", ExerciseCatalogSearchEngine.normalizeText("Corrida 2.400m"))
        assertEquals(
            listOf("desenvolvimento", "ombro"),
            ExerciseCatalogSearchEngine.tokenizeQuery("Desenvolvimento de ombro"),
        )
    }

    @Test
    fun `search ombros finds desenvolvimento de ombros and elevacao lateral`() {
        val results = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(query = "ombros"),
        )
        val names = results.map { it.namePt }
        assertTrue(names.any { it.contains("Desenvolvimento de Ombros", ignoreCase = true) })
        assertTrue(names.any { it.contains("Elevação Lateral", ignoreCase = true) })
        assertTrue(results.all {
            it.primaryMuscleGroupId == "shoulders" ||
                ExerciseCatalogSearchEngine.normalizeText(it.namePt).contains("ombro") ||
                ExerciseCatalogSearchEngine.normalizeText(it.secondaryMusclesPt).contains("ombro")
        })
    }

    @Test
    fun `search desenvolvimento brings all shoulder presses ranked first`() {
        val results = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(query = "desenvolvimento"),
        )
        assertTrue(results.size >= 3)
        assertTrue(results.first().namePt.startsWith("Desenvolvimento", ignoreCase = true))
        assertTrue(results.any { it.namePt.contains("Halteres") })
        assertTrue(results.any { it.namePt.contains("Barra") })
        assertTrue(results.any { it.namePt.contains("Máquina") })
    }

    @Test
    fun `dynamic search finds all key PT-BR terms without accents and in any token order`() {
        val expectedMatches = mapOf(
            "bulgaro" to "Búlgaro",
            "remador" to "Remador",
            "sapinho" to "Sapinho",
            "arqueiro" to "Arqueiro",
            "bananeira" to "Bananeira",
            "corda" to "Corda",
            "marcha" to "Marcha",
            "taf" to "TAF",
            "natacao" to "Natação",
        )

        expectedMatches.forEach { (query, expectedSubstring) ->
            val results = ExerciseCatalogSearchEngine.filterAndRank(
                index,
                ExerciseFilterState(query = query),
            )
            assertTrue(
                "Busca por '$query' deveria retornar resultados",
                results.isNotEmpty(),
            )
            assertTrue(
                "Busca por '$query' deveria conter '$expectedSubstring' nos top resultados, mas retornou ${results.take(5).map { it.namePt }}",
                results.any {
                    it.namePt.contains(expectedSubstring, ignoreCase = true) ||
                        it.tags.contains(expectedSubstring, ignoreCase = true)
                },
            )
        }

        // Ordem invertida + sem acento + preposição
        val outOfOrder = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(query = "halteres do bulgaro"),
        )
        assertTrue(outOfOrder.any { it.externalId == "biofit_musc_bulgarian_squat_db" })
    }

    @Test
    fun `relevance ranking puts exact name matches ahead of tag or muscle matches`() {
        val results = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(query = "natacao"),
        )
        assertTrue(results.isNotEmpty())
        assertTrue(
            "Primeiro resultado de 'natacao' deve começar com 'Natação', mas foi: ${results.first().namePt}",
            ExerciseCatalogSearchEngine.normalizeText(results.first().namePt).startsWith("natacao"),
        )
    }

    @Test
    fun `combines text query with tag muscle and equipment filters`() {
        // TAF + Cardio/Aquático + Piscina/Nenhum + texto "50m"
        val tafSwim = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(
                query = "50m",
                selectedTag = "TAF",
                muscleFilter = ExerciseMuscleFilter.CARDIO_AQUATIC,
                equipmentFilter = ExerciseEquipmentFilter.POOL_NONE,
            ),
        )
        assertTrue(tafSwim.any { it.externalId == "biofit_taf_swim_50m" })
        assertTrue(tafSwim.any { it.externalId == "biofit_taf_sprint_50m" })
        assertFalse(tafSwim.any { it.externalId == "biofit_swim_sprint_50m" }) // só Natação, sem TAF

        // Calistenia + Ombros + Peso corporal + texto "bananeira"
        val handstands = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(
                query = "bananeira",
                selectedTag = "Calistenia",
                muscleFilter = ExerciseMuscleFilter.SHOULDERS,
                equipmentFilter = ExerciseEquipmentFilter.BODYWEIGHT,
            ),
        )
        assertEquals(3, handstands.size)

        // Calistenia + Dorsais + Paralelas/Argolas
        val ringPulls = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(
                selectedTag = "Calistenia",
                muscleFilter = ExerciseMuscleFilter.BACK,
                equipmentFilter = ExerciseEquipmentFilter.PARALLELS_RINGS,
            ),
        )
        assertTrue(ringPulls.any { it.externalId == "biofit_cal_ring_muscle_up" })
        assertTrue(ringPulls.any { it.externalId == "biofit_cal_back_lever" })

        // Minha Biblioteca não deve ser poluída por tags padrão (Calistenia/TAF/Natação)
        val myLib = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(onlyMyLibrary = true),
        )
        assertEquals(1, myLib.size)
        assertEquals(9999L, myLib.first().id)

        // Tag personalizada do usuário
        val rehab = ExerciseCatalogSearchEngine.filterAndRank(
            index,
            ExerciseFilterState(selectedTag = "Reabilitação"),
        )
        assertEquals(1, rehab.size)
        assertEquals("Mobilidade de Ombro com Bastão", rehab.first().namePt)
    }

    @Test
    fun `catalog expansion JSON has unique IDs valid muscles and valid tracking types`() {
        val raw = resolveAssetFile("catalog_expansion_br_pt.json").readText(Charsets.UTF_8)
        val array = JSONArray(raw)
        val seenIds = HashSet<String>()
        val validTracking = ExerciseTrackingType.entries.map { it.name }.toSet()

        assertTrue("Catálogo expandido deve ter ao menos 70 exercícios", array.length() >= 70)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val id = obj.getString("id")
            assertTrue("ID duplicado no catálogo: $id", seenIds.add(id))
            val muscle = obj.getString("primaryMuscle")
            assertTrue("Grupo muscular inválido '$muscle' em $id", muscle in muscleNames)
            val tracking = obj.getString("trackingType")
            assertTrue("TrackingType inválido '$tracking' em $id", tracking in validTracking)
            assertTrue("namePt vazio em $id", obj.getString("namePt").isNotBlank())
        }
    }
}
