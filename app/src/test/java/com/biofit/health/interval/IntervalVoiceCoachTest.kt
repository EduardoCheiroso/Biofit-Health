package com.biofit.health.interval

import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.IntervalTargetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntervalVoiceCoachTest {

    @Test
    fun paceCooldownPolicy_respectsStabilizationWindowAndCooldownInterval() {
        val policy = VoicePaceAlertCooldownPolicy(
            minIntervalMs = 20_000L,
            minPhaseElapsedSeconds = 12,
        )

        // Janela inicial de estabilização do GPS (< 12s): não deve disparar
        assertNull(
            policy.evaluateAlert(
                phaseType = IntervalPhaseType.TIRO,
                phaseElapsedSeconds = 11,
                paceZoneStatus = PaceZoneStatus.TOO_SLOW,
                nowMs = 11_000L,
            )
        )

        // Aos 12s fora do ritmo (lento): dispara "Acelere"
        assertEquals(
            "Acelere",
            policy.evaluateAlert(
                phaseType = IntervalPhaseType.TIRO,
                phaseElapsedSeconds = 12,
                paceZoneStatus = PaceZoneStatus.TOO_SLOW,
                nowMs = 12_000L,
            )
        )

        // 10s depois (em cooldown < 20s): deve suprimir mesmo se mudar para TOO_FAST
        assertNull(
            policy.evaluateAlert(
                phaseType = IntervalPhaseType.TIRO,
                phaseElapsedSeconds = 22,
                paceZoneStatus = PaceZoneStatus.TOO_FAST,
                nowMs = 22_000L,
            )
        )

        // 19.999s depois: ainda em cooldown
        assertNull(
            policy.evaluateAlert(
                phaseType = IntervalPhaseType.TIRO,
                phaseElapsedSeconds = 31,
                paceZoneStatus = PaceZoneStatus.TOO_FAST,
                nowMs = 31_999L,
            )
        )

        // 20s depois: libera novo alerta ("Segure o ritmo")
        assertEquals(
            "Segure o ritmo",
            policy.evaluateAlert(
                phaseType = IntervalPhaseType.TIRO,
                phaseElapsedSeconds = 32,
                paceZoneStatus = PaceZoneStatus.TOO_FAST,
                nowMs = 32_000L,
            )
        )
    }

    @Test
    fun paceCooldownPolicy_ignoresNonWorkPhasesOnTargetAndResetsOnNewPhase() {
        val policy = VoicePaceAlertCooldownPolicy(
            minIntervalMs = 20_000L,
            minPhaseElapsedSeconds = 10,
        )

        // Fases que não são TIRO nunca disparam alerta de ritmo
        assertNull(policy.evaluateAlert(IntervalPhaseType.AQUECIMENTO, 30, PaceZoneStatus.TOO_SLOW, 30_000L))
        assertNull(policy.evaluateAlert(IntervalPhaseType.DESCANSO, 30, PaceZoneStatus.TOO_SLOW, 30_000L))
        assertNull(policy.evaluateAlert(IntervalPhaseType.DESAQUECIMENTO, 30, PaceZoneStatus.TOO_FAST, 30_000L))

        // No alvo ou sem alvo nunca dispara
        assertNull(policy.evaluateAlert(IntervalPhaseType.TIRO, 30, PaceZoneStatus.ON_TARGET, 30_000L))
        assertNull(policy.evaluateAlert(IntervalPhaseType.TIRO, 30, PaceZoneStatus.NO_TARGET, 30_000L))

        // Dispara no tiro 1
        assertEquals("Acelere", policy.evaluateAlert(IntervalPhaseType.TIRO, 15, PaceZoneStatus.TOO_SLOW, 50_000L))
        // Em cooldown 5s depois
        assertNull(policy.evaluateAlert(IntervalPhaseType.TIRO, 20, PaceZoneStatus.TOO_SLOW, 55_000L))

        // Troca de fase reseta o cooldown imediatamente
        policy.resetForNewPhase()
        assertEquals("Segure o ritmo", policy.evaluateAlert(IntervalPhaseType.TIRO, 12, PaceZoneStatus.TOO_FAST, 56_000L))
    }

    @Test
    fun voiceMessages_formatsAllPhasesSendOffAndCompletionInPortuguese() {
        val warmup = PlannedPhaseSegment(
            segmentIndex = 0,
            phaseType = IntervalPhaseType.AQUECIMENTO,
            repetitionIndex = 1,
            repetitionTotal = 1,
            spec = IntervalStepSpec(phaseType = IntervalPhaseType.AQUECIMENTO, targetDurationSeconds = 300),
        )
        assertEquals("Aquecimento iniciado", IntervalVoiceMessages.forPhaseStart(warmup))

        val work = PlannedPhaseSegment(
            segmentIndex = 1,
            phaseType = IntervalPhaseType.TIRO,
            repetitionIndex = 1,
            repetitionTotal = 8,
            spec = IntervalStepSpec(phaseType = IntervalPhaseType.TIRO, targetType = IntervalTargetType.DISTANCE, targetDistanceMeters = 400),
        )
        assertEquals("Tiro 1 de 8", IntervalVoiceMessages.forPhaseStart(work))

        val rest = PlannedPhaseSegment(
            segmentIndex = 2,
            phaseType = IntervalPhaseType.DESCANSO,
            repetitionIndex = 1,
            repetitionTotal = 8,
            spec = IntervalStepSpec(phaseType = IntervalPhaseType.DESCANSO, restMode = IntervalRestMode.SEND_OFF, sendOffSeconds = 75),
        )
        assertEquals(
            "Descanso, 27 segundos",
            IntervalVoiceMessages.forPhaseStart(rest, computedSendOffRestSeconds = 27),
        )

        val overrunNextWork = IntervalVoiceMessages.forPhaseStart(work, sendOffOverrunSeconds = 6)
        assertTrue(overrunNextWork.contains("6 segundos"))
        assertTrue(overrunNextWork.contains("Tiro 1 de 8"))

        val cooldown = PlannedPhaseSegment(
            segmentIndex = 3,
            phaseType = IntervalPhaseType.DESAQUECIMENTO,
            repetitionIndex = 1,
            repetitionTotal = 1,
            spec = IntervalStepSpec(phaseType = IntervalPhaseType.DESAQUECIMENTO),
        )
        assertEquals("Desaquecimento", IntervalVoiceMessages.forPhaseStart(cooldown))
        assertEquals("Treino concluído", IntervalVoiceMessages.forWorkoutCompleted())
    }
}
