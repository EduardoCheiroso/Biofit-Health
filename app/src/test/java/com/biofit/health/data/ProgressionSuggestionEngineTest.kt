package com.biofit.health.data

import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionSuggestionEngineTest {

    @Test
    fun `musculacao - 2 treinos seguidos acima do topo sem falha nem dor sugere subir entre 2 e 10 porcento`() {
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.WEIGHT_REPS,
            targetRepsMin = 8,
            targetRepsMax = 12,
            minIncrementKg = 2.0,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(
                    sessionId = 1,
                    startedAt = 1_000L,
                    hadPain = false,
                    sets = listOf(
                        // Aquecimento abaixo da faixa deve ser ignorado
                        HistoricalSetInput(weightKg = 20.0, reps = 6, isWarmup = true),
                        HistoricalSetInput(weightKg = 40.0, reps = 13),
                        HistoricalSetInput(weightKg = 40.0, reps = 14),
                        HistoricalSetInput(weightKg = 40.0, reps = 13),
                    ),
                ),
                HistoricalSessionInput(
                    sessionId = 2,
                    startedAt = 2_000L,
                    hadPain = false,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 40.0, reps = 14),
                        HistoricalSetInput(weightKg = 40.0, reps = 13),
                        HistoricalSetInput(weightKg = 40.0, reps = 13),
                    ),
                ),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input, WeightUnit.KG)

        assertEquals(ProgressionSuggestionType.INCREASE_LOAD, result.type)
        assertNotNull(result.suggestedWeightKg)
        assertEquals(42.0, result.suggestedWeightKg!!, 0.01) // +2 kg = +5% (entre 2% e 10%)
        assertEquals(8, result.suggestedReps)
        assertTrue(result.canApply)
        assertTrue(result.reason.contains("5%"))
    }

    @Test
    fun `musculacao - carga alta escolhe multiplo do incremento dentro de 2 a 10 porcento`() {
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.WEIGHT_REPS,
            targetRepsMin = 6,
            targetRepsMax = 10,
            minIncrementKg = 2.5,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(
                    sessionId = 1,
                    startedAt = 1_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 100.0, reps = 11),
                        HistoricalSetInput(weightKg = 100.0, reps = 12),
                    ),
                ),
                HistoricalSessionInput(
                    sessionId = 2,
                    startedAt = 2_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 100.0, reps = 12),
                        HistoricalSetInput(weightKg = 100.0, reps = 11),
                    ),
                ),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input, WeightUnit.KG)

        assertEquals(ProgressionSuggestionType.INCREASE_LOAD, result.type)
        assertEquals(105.0, result.suggestedWeightKg!!, 0.01) // +5 kg (+5%), múltiplo de 2,5 kg
    }

    @Test
    fun `musculacao - menor incremento maior que 10 porcento nao sobe carga e sugere mais repeticoes`() {
        // 15 kg com menor incremento de 2 kg = +13,3% (> 10%)
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.WEIGHT_REPS,
            targetRepsMin = 8,
            targetRepsMax = 12,
            minIncrementKg = 2.0,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(
                    sessionId = 1,
                    startedAt = 1_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 15.0, reps = 13),
                        HistoricalSetInput(weightKg = 15.0, reps = 13),
                    ),
                ),
                HistoricalSessionInput(
                    sessionId = 2,
                    startedAt = 2_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 15.0, reps = 14),
                        HistoricalSetInput(weightKg = 15.0, reps = 13),
                    ),
                ),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input, WeightUnit.KG)

        assertEquals(ProgressionSuggestionType.INCREASE_REPS, result.type)
        assertEquals(14, result.suggestedReps)
        assertTrue(result.reason.contains("10%"))
    }

    @Test
    fun `apenas 1 treino concluido nao gera sugestao de aumento`() {
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.WEIGHT_REPS,
            targetRepsMin = 8,
            targetRepsMax = 12,
            minIncrementKg = 2.0,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(
                    sessionId = 1,
                    startedAt = 1_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 40.0, reps = 14),
                        HistoricalSetInput(weightKg = 40.0, reps = 14),
                    ),
                ),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input)

        assertEquals(ProgressionSuggestionType.NO_SUGGESTION, result.type)
        assertFalse(result.shouldShowCard)
    }

    @Test
    fun `falha marcada em qualquer serie dos ultimos 2 treinos bloqueia sugestao de subida`() {
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.WEIGHT_REPS,
            targetRepsMin = 8,
            targetRepsMax = 12,
            minIncrementKg = 2.0,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(
                    sessionId = 1,
                    startedAt = 1_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 40.0, reps = 14, reachedFailure = false),
                        HistoricalSetInput(weightKg = 40.0, reps = 13, reachedFailure = true),
                    ),
                ),
                HistoricalSessionInput(
                    sessionId = 2,
                    startedAt = 2_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 40.0, reps = 14, reachedFailure = false),
                        HistoricalSetInput(weightKg = 40.0, reps = 14, reachedFailure = false),
                    ),
                ),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input)

        assertEquals(ProgressionSuggestionType.HOLD_FAILURE, result.type)
        assertFalse(result.canApply)
    }

    @Test
    fun `dor marcada no treino atual ou em treino recente bloqueia sugestao`() {
        val sessions = listOf(
            HistoricalSessionInput(
                sessionId = 1,
                startedAt = 1_000L,
                hadPain = false,
                sets = listOf(HistoricalSetInput(weightKg = 50.0, reps = 14)),
            ),
            HistoricalSessionInput(
                sessionId = 2,
                startedAt = 2_000L,
                hadPain = true,
                sets = listOf(HistoricalSetInput(weightKg = 50.0, reps = 14)),
            ),
        )

        val painInHistory = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.WEIGHT_REPS,
                targetRepsMin = 8,
                targetRepsMax = 12,
                recentCompletedSessions = sessions,
            )
        )
        assertEquals(ProgressionSuggestionType.HOLD_PAIN, painInHistory.type)
        assertFalse(painInHistory.canApply)

        val painToday = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.WEIGHT_REPS,
                targetRepsMin = 8,
                targetRepsMax = 12,
                currentExerciseHadPain = true,
                recentCompletedSessions = emptyList(),
            )
        )
        assertEquals(ProgressionSuggestionType.HOLD_PAIN, painToday.type)
        assertFalse(painToday.canApply)
    }

    @Test
    fun `serie abaixo da faixa alvo bloqueia sugestao de subida`() {
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.WEIGHT_REPS,
            targetRepsMin = 8,
            targetRepsMax = 12,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(
                    sessionId = 1,
                    startedAt = 1_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 50.0, reps = 13),
                        HistoricalSetInput(weightKg = 50.0, reps = 7), // abaixo do mínimo 8
                    ),
                ),
                HistoricalSessionInput(
                    sessionId = 2,
                    startedAt = 2_000L,
                    sets = listOf(
                        HistoricalSetInput(weightKg = 50.0, reps = 13),
                        HistoricalSetInput(weightKg = 50.0, reps = 13),
                    ),
                ),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input)

        assertEquals(ProgressionSuggestionType.HOLD_BELOW_TARGET, result.type)
        assertFalse(result.canApply)
    }

    @Test
    fun `calistenia reps - sugere mais repeticoes no topo e proximo degrau quando consolidar acima`() {
        val nextStep = NextLadderStepInfo(
            stepId = 10L,
            title = "Flexão declinada",
            exerciseId = 99L,
            targetHint = "3x8-12",
        )

        // 1) Atingiu o topo (12 reps) nos 2 treinos -> sugere mais reps primeiro
        val atTop = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.REPS_ONLY,
                targetRepsMin = 8,
                targetRepsMax = 12,
                recentCompletedSessions = listOf(
                    HistoricalSessionInput(1, 1_000L, sets = listOf(HistoricalSetInput(reps = 12), HistoricalSetInput(reps = 12))),
                    HistoricalSessionInput(2, 2_000L, sets = listOf(HistoricalSetInput(reps = 12), HistoricalSetInput(reps = 12))),
                ),
                nextLadderStep = nextStep,
            )
        )
        assertEquals(ProgressionSuggestionType.INCREASE_REPS, atTop.type)
        assertEquals(13, atTop.suggestedReps)

        // 2) Consolidou acima do topo (14 reps) nos 2 treinos -> sugere próximo degrau da escada
        val aboveTop = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.REPS_ONLY,
                targetRepsMin = 8,
                targetRepsMax = 12,
                recentCompletedSessions = listOf(
                    HistoricalSessionInput(1, 1_000L, sets = listOf(HistoricalSetInput(reps = 14), HistoricalSetInput(reps = 13))),
                    HistoricalSessionInput(2, 2_000L, sets = listOf(HistoricalSetInput(reps = 14), HistoricalSetInput(reps = 14))),
                ),
                nextLadderStep = nextStep,
            )
        )
        assertEquals(ProgressionSuggestionType.NEXT_LADDER_STEP, aboveTop.type)
        assertEquals("Flexão declinada", aboveTop.nextLadderStep?.title)
    }

    @Test
    fun `calistenia tempo - sugere mais tempo na meta e proximo degrau quando superar margem`() {
        val nextStep = NextLadderStepInfo(
            stepId = 20L,
            title = "Prancha com elevação de perna",
            exerciseId = 120L,
            targetHint = "3x30s",
        )

        // Completou 30s -> sugere aumentar tempo para 35s
        val atTarget = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.TIME_SECONDS,
                targetDurationSeconds = 30,
                recentCompletedSessions = listOf(
                    HistoricalSessionInput(1, 1_000L, sets = listOf(HistoricalSetInput(durationSeconds = 30))),
                    HistoricalSessionInput(2, 2_000L, sets = listOf(HistoricalSetInput(durationSeconds = 32))),
                ),
                nextLadderStep = nextStep,
            )
        )
        assertEquals(ProgressionSuggestionType.INCREASE_TIME, atTarget.type)
        assertEquals(35, atTarget.suggestedDurationSeconds)

        // Superou margem (40s >= 35s) por 2 treinos -> sugere próximo degrau
        val exceeded = ProgressionSuggestionEngine.evaluate(
            ProgressionEvaluationInput(
                trackingType = ExerciseTrackingType.TIME_SECONDS,
                targetDurationSeconds = 30,
                recentCompletedSessions = listOf(
                    HistoricalSessionInput(1, 1_000L, sets = listOf(HistoricalSetInput(durationSeconds = 40))),
                    HistoricalSessionInput(2, 2_000L, sets = listOf(HistoricalSetInput(durationSeconds = 42))),
                ),
                nextLadderStep = nextStep,
            )
        )
        assertEquals(ProgressionSuggestionType.NEXT_LADDER_STEP, exceeded.type)
        assertEquals(nextStep, exceeded.nextLadderStep)
    }

    @Test
    fun `calistenia assistida - sugere reduzir assistencia respeitando incremento`() {
        val input = ProgressionEvaluationInput(
            trackingType = ExerciseTrackingType.ASSISTED,
            targetRepsMin = 6,
            targetRepsMax = 10,
            minIncrementKg = 2.5,
            recentCompletedSessions = listOf(
                HistoricalSessionInput(1, 1_000L, sets = listOf(HistoricalSetInput(assistanceKg = 15.0, reps = 11))),
                HistoricalSessionInput(2, 2_000L, sets = listOf(HistoricalSetInput(assistanceKg = 15.0, reps = 12))),
            ),
        )

        val result = ProgressionSuggestionEngine.evaluate(input, WeightUnit.KG)

        assertEquals(ProgressionSuggestionType.DECREASE_ASSISTANCE, result.type)
        assertEquals(12.5, result.suggestedAssistanceKg!!, 0.01)
        assertEquals(6, result.suggestedReps)
    }
}
