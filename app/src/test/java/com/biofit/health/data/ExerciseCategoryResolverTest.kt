package com.biofit.health.data

import com.biofit.health.data.entity.ExerciseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseCategoryResolverTest {

    @Test
    fun resolveMuscleGroupId_handlesRequiredEnglishAndPortugueseExamples() {
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Bench Press (Barbell)"))
        assertEquals("lats", ExerciseCategoryResolver.resolveMuscleGroupId("Lat Pulldown"))
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Squat"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Desenvolvimento de Ombro"))
        assertEquals("biceps", ExerciseCategoryResolver.resolveMuscleGroupId("Rosca Martelo"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("Prancha"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("Abdominal Remador"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Natação 50m"))
    }

    @Test
    fun resolveMuscleGroupId_mapsComprehensivePtAndEnKeywords() {
        // Peito
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Supino Inclinado (Halteres)"))
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Crucifixo na Máquina"))
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Chest Fly (Cable)"))
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Peck Deck"))
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Flexão de Braços"))
        assertEquals("chest", ExerciseCategoryResolver.resolveMuscleGroupId("Push Up"))

        // Costas (Dorsais / Costas médias / Lombar / Trapézio)
        assertEquals("lats", ExerciseCategoryResolver.resolveMuscleGroupId("Puxada Alta Aberta"))
        assertEquals("lats", ExerciseCategoryResolver.resolveMuscleGroupId("Barra Fixa Pronada"))
        assertEquals("lats", ExerciseCategoryResolver.resolveMuscleGroupId("Pull Up (Assisted)"))
        assertEquals("lats", ExerciseCategoryResolver.resolveMuscleGroupId("Chin Up"))
        assertEquals("lats", ExerciseCategoryResolver.resolveMuscleGroupId("Pulley Frente"))
        assertEquals("middle back", ExerciseCategoryResolver.resolveMuscleGroupId("Remada Curvada"))
        assertEquals("middle back", ExerciseCategoryResolver.resolveMuscleGroupId("Seated Cable Row"))
        assertEquals("lower back", ExerciseCategoryResolver.resolveMuscleGroupId("Hiperextensão Lombar"))
        assertEquals("traps", ExerciseCategoryResolver.resolveMuscleGroupId("Encolhimento com Halteres"))

        // Pernas, Glúteos e Panturrilhas
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Agachamento Livre"))
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Leg Press 45"))
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Cadeira Extensora"))
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Agachamento Búlgaro"))
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Afundo com Halteres"))
        assertEquals("quadriceps", ExerciseCategoryResolver.resolveMuscleGroupId("Passada"))
        assertEquals("hamstrings", ExerciseCategoryResolver.resolveMuscleGroupId("Deadlift (Barbell)"))
        assertEquals("hamstrings", ExerciseCategoryResolver.resolveMuscleGroupId("Levantamento Terra"))
        assertEquals("hamstrings", ExerciseCategoryResolver.resolveMuscleGroupId("Stiff com Barra"))
        assertEquals("hamstrings", ExerciseCategoryResolver.resolveMuscleGroupId("Mesa Flexora"))
        assertEquals("hamstrings", ExerciseCategoryResolver.resolveMuscleGroupId("Seated Leg Curl"))
        assertEquals("glutes", ExerciseCategoryResolver.resolveMuscleGroupId("Hip Thrust (Barbell)"))
        assertEquals("glutes", ExerciseCategoryResolver.resolveMuscleGroupId("Elevação Pélvica"))
        assertEquals("calves", ExerciseCategoryResolver.resolveMuscleGroupId("Panturrilha em Pé"))
        assertEquals("calves", ExerciseCategoryResolver.resolveMuscleGroupId("Standing Calf Raise"))
        assertEquals("adductors", ExerciseCategoryResolver.resolveMuscleGroupId("Cadeira Adutora"))
        assertEquals("abductors", ExerciseCategoryResolver.resolveMuscleGroupId("Cadeira Abdutora"))

        // Ombros
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Shoulder Press (Dumbbell)"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Elevação Lateral"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Elevação Frontal"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Face Pull (Cable)"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("OHP"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Military Press"))
        assertEquals("shoulders", ExerciseCategoryResolver.resolveMuscleGroupId("Crucifixo Inverso"))

        // Bíceps, Tríceps e Antebraços
        assertEquals("biceps", ExerciseCategoryResolver.resolveMuscleGroupId("Bicep Curl (Barbell)"))
        assertEquals("biceps", ExerciseCategoryResolver.resolveMuscleGroupId("Rosca Direta"))
        assertEquals("triceps", ExerciseCategoryResolver.resolveMuscleGroupId("Tríceps Pulley Corda"))
        assertEquals("triceps", ExerciseCategoryResolver.resolveMuscleGroupId("Tríceps Testa"))
        assertEquals("triceps", ExerciseCategoryResolver.resolveMuscleGroupId("Tríceps Francês"))
        assertEquals("triceps", ExerciseCategoryResolver.resolveMuscleGroupId("Dips (Weighted)"))
        assertEquals("triceps", ExerciseCategoryResolver.resolveMuscleGroupId("Mergulho nas Paralelas"))
        assertEquals("forearms", ExerciseCategoryResolver.resolveMuscleGroupId("Rosca Punho"))
        assertEquals("forearms", ExerciseCategoryResolver.resolveMuscleGroupId("Wrist Curl"))

        // Core / Abdômen
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("Plank"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("Crunch (Machine)"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("Sit Up"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("L-Sit"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("V-Up"))
        assertEquals("abdominals", ExerciseCategoryResolver.resolveMuscleGroupId("Elevação de Pernas"))

        // Cardio / Natação
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Corrida 12 min (Cooper)"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Tiro 400m"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Shuttle Run"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Swim 1000m"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Nado Crawl"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Nado Peito"))
        assertEquals("cardio_aquatic", ExerciseCategoryResolver.resolveMuscleGroupId("Esteira"))
    }

    @Test
    fun resolveMuscleGroupId_consultsLocalCatalogBeforeKeywordFallback() {
        val catalog = listOf(
            ExerciseEntity(
                id = 10L,
                externalId = "biofit_custom_z",
                namePt = "Movimento Especial X99",
                nameEn = "Special Move X99",
                primaryMuscleGroupId = "glutes",
                isCustom = false,
            ),
            ExerciseEntity(
                id = 11L,
                externalId = null,
                namePt = "Treino Desconhecido Antigo",
                nameEn = "Old Unknown",
                primaryMuscleGroupId = "other",
                isCustom = true,
            ),
        )

        // Deve encontrar na base local (ignorando equipamento entre parênteses e acentos)
        assertEquals(
            "glutes",
            ExerciseCategoryResolver.resolveMuscleGroupId(
                exerciseName = "Special Move X99 (Barbell)",
                existingExercises = catalog,
            ),
        )
        // Não deve herdar "other" de um exercício não categorizado
        assertEquals(
            "other",
            ExerciseCategoryResolver.resolveMuscleGroupId(
                exerciseName = "Treino Desconhecido Antigo",
                existingExercises = catalog,
            ),
        )
    }

    @Test
    fun needsResolution_detectsEmptyNullOtherAndPreservesValidCategories() {
        assertTrue(ExerciseCategoryResolver.needsResolution(null))
        assertTrue(ExerciseCategoryResolver.needsResolution(""))
        assertTrue(ExerciseCategoryResolver.needsResolution("   "))
        assertTrue(ExerciseCategoryResolver.needsResolution("other"))
        assertTrue(ExerciseCategoryResolver.needsResolution("Outro"))
        assertTrue(ExerciseCategoryResolver.needsResolution("Outros"))

        assertFalse(ExerciseCategoryResolver.needsResolution("chest"))
        assertFalse(ExerciseCategoryResolver.needsResolution("quadriceps"))
        assertFalse(ExerciseCategoryResolver.needsResolution("cardio_aquatic"))

        // Categoria já válida deve ser preservada mesmo que o nome pareça outro grupo
        assertEquals(
            "glutes",
            ExerciseCategoryResolver.resolveMuscleGroupId(
                exerciseName = "Agachamento Sumô",
                currentMuscleGroupId = "glutes",
            ),
        )
    }

    @Test
    fun resolveMuscleGroupId_fallsBackToOtherWhenCompletelyUnrecognized() {
        assertEquals("other", ExerciseCategoryResolver.resolveMuscleGroupId("Exercício Misterioso XYZ 123"))
        assertEquals("other", ExerciseCategoryResolver.resolveMuscleGroupId("   "))
    }
}
