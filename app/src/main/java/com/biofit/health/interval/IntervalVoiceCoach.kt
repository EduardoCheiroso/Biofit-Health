package com.biofit.health.interval

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import com.biofit.health.data.entity.IntervalPhaseType
import java.util.Locale

/**
 * Política pura e testável de cooldown para alertas de voz de desvio de pace.
 *
 * Inspirada no conceito de TargetTrigger / AudioFeedback do RunnerUp (GPL-3.0):
 * - Ignora os primeiros [minPhaseElapsedSeconds] segundos de cada fase para o GPS estabilizar.
 * - Exige um intervalo mínimo [minIntervalMs] entre alertas de ritmo para não falar sem parar.
 * - Reseta automaticamente ao trocar de fase.
 */
class VoicePaceAlertCooldownPolicy(
    private val minIntervalMs: Long = 20_000L,
    private val minPhaseElapsedSeconds: Int = 12,
) {
    private var lastAlertTimestampMs: Long? = null

    fun resetForNewPhase() {
        lastAlertTimestampMs = null
    }

    /**
     * Avalia se deve disparar um comando objetivo de ritmo ("Acelere" ou "Segure o ritmo").
     * Retorna null se estiver no alvo, sem alvo, ainda na janela inicial ou em cooldown.
     */
    fun evaluateAlert(
        phaseType: IntervalPhaseType?,
        phaseElapsedSeconds: Int,
        paceZoneStatus: PaceZoneStatus,
        nowMs: Long,
    ): String? {
        if (phaseType != IntervalPhaseType.TIRO) return null
        if (phaseElapsedSeconds < minPhaseElapsedSeconds) return null

        val message = when (paceZoneStatus) {
            PaceZoneStatus.TOO_SLOW -> "Acelere"
            PaceZoneStatus.TOO_FAST -> "Segure o ritmo"
            PaceZoneStatus.ON_TARGET,
            PaceZoneStatus.NO_TARGET -> return null
        }

        val last = lastAlertTimestampMs
        if (last != null && (nowMs - last) < minIntervalMs) {
            return null
        }

        lastAlertTimestampMs = nowMs
        return message
    }
}

/**
 * Gerador puro de frases curtas e diretas em Português do Brasil para TTS offline.
 */
object IntervalVoiceMessages {
    fun forPhaseStart(
        segment: PlannedPhaseSegment,
        computedSendOffRestSeconds: Int? = null,
        sendOffOverrunSeconds: Int = 0,
    ): String {
        val overrunPrefix = if (sendOffOverrunSeconds > 0) {
            "Send-off estourado em $sendOffOverrunSeconds segundos. "
        } else {
            ""
        }
        return when (segment.phaseType) {
            IntervalPhaseType.AQUECIMENTO -> "${overrunPrefix}Aquecimento iniciado"
            IntervalPhaseType.TIRO -> {
                if (segment.repetitionTotal > 1) {
                    "${overrunPrefix}Tiro ${segment.repetitionIndex} de ${segment.repetitionTotal}"
                } else {
                    "${overrunPrefix}Tiro iniciado"
                }
            }
            IntervalPhaseType.DESCANSO -> {
                if (computedSendOffRestSeconds != null && computedSendOffRestSeconds > 0) {
                    "Descanso, $computedSendOffRestSeconds segundos"
                } else {
                    val dur = segment.spec.targetDurationSeconds
                    if (dur != null && dur > 0) "Descanso, $dur segundos" else "Descanso"
                }
            }
            IntervalPhaseType.DESAQUECIMENTO -> "${overrunPrefix}Desaquecimento"
        }
    }

    fun forWorkoutCompleted(): String = "Treino concluído"

    fun forTestCue(): String = "Alerta de voz do Biofit pronto. Tiro 1 de 8. Mantenha o ritmo."
}

/**
 * Wrapper leve sobre o TextToSpeech nativo do Android (PT-BR, 100% offline, sem libs externas).
 */
class AndroidIntervalVoiceCoach(context: Context) {
    private val appContext = context.applicationContext

    @Volatile
    private var isReady: Boolean = false

    @Volatile
    private var isShutdown: Boolean = false

    @Volatile
    private var pendingUtterance: String? = null

    @Volatile
    private var tts: TextToSpeech? = null

    init {
        try {
            var createdEngine: TextToSpeech? = null
            createdEngine = TextToSpeech(appContext) { status ->
                val engine = tts ?: createdEngine
                if (isShutdown) {
                    try {
                        engine?.stop()
                        engine?.shutdown()
                    } catch (_: Exception) {
                        // Ignora
                    }
                    return@TextToSpeech
                }
                if (status == TextToSpeech.SUCCESS && engine != null) {
                    val ptBr = Locale("pt", "BR")
                    val langResult = engine.setLanguage(ptBr)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                        langResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        engine.setLanguage(Locale.getDefault())
                    }
                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    isReady = true
                    val queued = pendingUtterance
                    pendingUtterance = null
                    if (!queued.isNullOrBlank()) {
                        speak(queued, flush = true)
                    }
                }
            }
            if (isShutdown) {
                createdEngine.stop()
                createdEngine.shutdown()
            } else {
                tts = createdEngine
            }
        } catch (_: Exception) {
            isReady = false
        }
    }

    fun speak(message: String, flush: Boolean = true) {
        if (isShutdown || message.isBlank()) return
        val engine = tts ?: return
        if (!isReady) {
            pendingUtterance = message
            return
        }
        try {
            val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(message, queueMode, null, "biofit_cue_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            // Dispositivo sem motor TTS disponível
        }
    }

    fun testCue() {
        speak(IntervalVoiceMessages.forTestCue(), flush = true)
    }

    fun shutdown() {
        isShutdown = true
        isReady = false
        pendingUtterance = null
        val engine = tts
        tts = null
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (_: Exception) {
            // Ignora
        }
    }
}
