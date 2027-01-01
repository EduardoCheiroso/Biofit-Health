package com.biofit.health.timer

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Feedback leve de áudio (ToneGenerator nativo, sem arquivos MP3/WAV no APK)
 * e vibração diferenciada para transições do cronômetro.
 */
class TimerAudioFeedback(private val context: Context) {

    @Volatile
    private var toneGenerator: ToneGenerator? = null

    private fun getOrCreateToneGenerator(): ToneGenerator? {
        val current = toneGenerator
        if (current != null) return current
        return synchronized(this) {
            toneGenerator ?: try {
                ToneGenerator(AudioManager.STREAM_MUSIC, 85).also { toneGenerator = it }
            } catch (_: Exception) {
                null
            }
        }
    }

    fun playCountdownTick(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            playTone(ToneGenerator.TONE_PROP_BEEP, 95)
        }
        if (vibrationEnabled) {
            vibrateOneShot(55L)
        }
    }

    fun playWorkStart(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            playTone(ToneGenerator.TONE_PROP_ACK, 190)
        }
        if (vibrationEnabled) {
            vibrateOneShot(220L)
        }
    }

    fun playRestStart(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            playTone(ToneGenerator.TONE_PROP_BEEP2, 220)
        }
        if (vibrationEnabled) {
            vibrateWaveform(longArrayOf(0L, 120L, 80L, 120L))
        }
    }

    fun playCompleted(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            playTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420)
        }
        if (vibrationEnabled) {
            vibrateWaveform(longArrayOf(0L, 260L, 120L, 260L, 120L, 380L))
        }
    }

    fun playLapFeedback(vibrationEnabled: Boolean) {
        if (vibrationEnabled) {
            vibrateOneShot(35L)
        }
    }

    private fun playTone(toneType: Int, durationMs: Int) {
        try {
            getOrCreateToneGenerator()?.startTone(toneType, durationMs)
        } catch (_: Exception) {
            // Dispositivo sem suporte ou canal ocupado
        }
    }

    private fun vibrateOneShot(durationMs: Long) {
        try {
            val effect = VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            getVibrator()?.vibrate(effect)
        } catch (_: Exception) {
            // Dispositivo sem vibrador
        }
    }

    private fun vibrateWaveform(pattern: LongArray) {
        try {
            val effect = VibrationEffect.createWaveform(pattern, -1)
            getVibrator()?.vibrate(effect)
        } catch (_: Exception) {
            // Dispositivo sem vibrador
        }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun release() {
        synchronized(this) {
            try {
                toneGenerator?.release()
            } catch (_: Exception) {
                // Ignora
            } finally {
                toneGenerator = null
            }
        }
    }
}
