package com.biofit.health.data

import com.biofit.health.backup.CsvWorkoutCodec
import com.biofit.health.data.entity.RoutineSetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class RoutineFromHistoryPlannerTest {

    @Test
    fun planRoutinesFromHevyCsv_picksMostRecentSessionPerTitlePopulatesSetsAndAvoidsDuplicates() {
        val csv = """
            "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
            "Inferiores","10 dez 2026, 18:00","10 dez 2026, 18:45","","Agachamento Livre",,"",0,"normal",70,10,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:50","Foco técnica","Agachamento Livre",,"Descer controlado",0,"warmup",40,12,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:50","Foco técnica","Agachamento Livre",,"Descer controlado",1,"normal",80,8,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:50","Foco técnica","Agachamento Livre",,"Descer controlado",2,"dropset",60,10,,,
            "Inferiores","22 dez 2026, 18:05","22 dez 2026, 18:50","Foco técnica","Prancha Isométrica",,"",0,"normal",,, ,45,
            "Superiores","20 dez 2026, 09:00","20 dez 2026, 09:40","","Supino Reto",,"",0,"normal",50,10,,,
            "Superiores","20 dez 2026, 09:00","20 dez 2026, 09:40","","Supino Reto",,"",1,"normal",52.5,8,,,
            "Casa","15 dez 2026, 17:00","15 dez 2026, 17:25","","Flexão",,"",0,"normal",,15,,,
            "","18 dez 2026, 10:00","18 dez 2026, 10:20","","Flexão",,"",0,"normal",,10,,,
        """.trimIndent()

        val parsed = CsvWorkoutCodec.parseHevyCsvDetailed(csv, ZoneOffset.UTC)
        assertEquals(5, parsed.sessions.size)

        // Simula o mapeamento de exercícios do banco (nome -> id)
        val exerciseIds = mapOf(
            "Agachamento Livre" to 101L,
            "Prancha Isométrica" to 102L,
            "Supino Reto" to 103L,
            "Flexão" to 104L,
        )

        val candidates = parsed.sessions.mapIndexed { idx, s ->
            HistorySessionCandidate(
                sessionId = (idx + 1).toLong(),
                title = s.title,
                startedAt = s.startedAtMs,
                finishedAt = s.finishedAtMs,
                notes = s.description,
                exercises = s.exercises.mapIndexed { pos, ex ->
                    HistoryExerciseCandidate(
                        exerciseId = exerciseIds.getValue(ex.exerciseTitle),
                        position = pos,
                        notes = ex.notes,
                        sets = ex.sets.map { st ->
                            HistorySetCandidate(
                                setNumber = st.setIndex,
                                weightKg = st.weightKg,
                                reps = st.reps,
                                durationSeconds = st.durationSeconds,
                                isWarmup = st.isWarmup,
                                isDropSet = st.isDropSet,
                                isCompleted = true,
                            )
                        },
                    )
                },
            )
        }

        // "Casa" já existe como rotina salva (com diferença de caixa/espaços) -> não deve duplicar.
        // Sessão sem título virou "Treino Hevy" -> genérico, deve ser ignorada.
        val planned = RoutineFromHistoryPlanner.planRoutinesFromSessions(
            sessions = candidates,
            existingRoutineNames = setOf("  casa "),
        )

        assertEquals(2, planned.size)
        val byName = planned.associateBy { it.name }
        assertTrue(byName.containsKey("Inferiores"))
        assertTrue(byName.containsKey("Superiores"))
        assertNull(byName["Casa"])
        assertNull(byName["Treino Hevy"])

        // Valida que "Inferiores" pegou a sessão MAIS RECENTE (22 dez, 80 kg, não a de 10 dez com 70 kg)
        val inferiores = byName.getValue("Inferiores")
        assertEquals("Foco técnica", inferiores.notes)
        assertEquals(2, inferiores.exercises.size)

        val squat = inferiores.exercises[0]
        assertEquals(101L, squat.exerciseId)
        assertEquals(3, squat.targetSets)
        assertEquals(8, squat.targetRepsMin)
        assertEquals(10, squat.targetRepsMax)
        assertEquals("Descer controlado", squat.notes)
        assertEquals(3, squat.sets.size)
        assertEquals(RoutineSetType.WARMUP, squat.sets[0].setType)
        assertEquals(40.0, squat.sets[0].targetWeightKg ?: 0.0, 0.01)
        assertEquals(12, squat.sets[0].targetReps)
        assertEquals(RoutineSetType.NORMAL, squat.sets[1].setType)
        assertEquals(80.0, squat.sets[1].targetWeightKg ?: 0.0, 0.01)
        assertEquals(8, squat.sets[1].targetReps)
        assertEquals(RoutineSetType.DROP, squat.sets[2].setType)
        assertEquals(60.0, squat.sets[2].targetWeightKg ?: 0.0, 0.01)
        assertEquals(10, squat.sets[2].targetReps)

        val plank = inferiores.exercises[1]
        assertEquals(102L, plank.exerciseId)
        assertEquals(1, plank.sets.size)
        assertEquals(45, plank.targetDurationSeconds)
        assertEquals(45, plank.sets[0].targetDurationSeconds)

        // Valida "Superiores"
        val superiores = byName.getValue("Superiores")
        assertEquals(1, superiores.exercises.size)
        assertEquals(2, superiores.exercises[0].sets.size)
        assertEquals(52.5, superiores.exercises[0].sets[1].targetWeightKg ?: 0.0, 0.01)

        // Simula reimportação: agora todas as rotinas já existem -> 0 novas rotinas
        val afterReimport = RoutineFromHistoryPlanner.planRoutinesFromSessions(
            sessions = candidates,
            existingRoutineNames = setOf("Casa", "Inferiores", "Superiores"),
        )
        assertTrue(afterReimport.isEmpty())
    }

    @Test
    fun saveSingleSessionAsRoutine_resolvesUniqueNameAndKeepsSets() {
        val session = HistorySessionCandidate(
            sessionId = 42L,
            title = "Treino livre",
            startedAt = 1_700_000_000_000L,
            finishedAt = 1_700_000_900_000L,
            notes = "Importado do Hevy",
            exercises = listOf(
                HistoryExerciseCandidate(
                    exerciseId = 10L,
                    position = 0,
                    sets = listOf(
                        HistorySetCandidate(setNumber = 1, weightKg = 30.0, reps = 12, isCompleted = true),
                    ),
                )
            ),
        )

        val uniqueName = RoutineFromHistoryPlanner.resolveUniqueRoutineName(
            baseName = "Treino livre",
            existingRoutineNames = setOf("treino livre"),
        )
        assertEquals("Treino livre (2)", uniqueName)

        val planned = RoutineFromHistoryPlanner.planSingleRoutine(session, overrideName = uniqueName)
        assertNotNull(planned)
        assertEquals("Treino livre (2)", planned!!.name)
        assertEquals("", planned.notes)
        assertEquals(1, planned.exercises.size)
        assertEquals(30.0, planned.exercises[0].sets[0].targetWeightKg ?: 0.0, 0.01)
        assertEquals(12, planned.exercises[0].sets[0].targetReps)
    }
}
