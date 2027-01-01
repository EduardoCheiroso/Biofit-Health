package com.biofit.health.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.biofit.health.MainActivity
import com.biofit.health.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RestTimerState(
    val isRunning: Boolean = false,
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val exerciseName: String = "",
    val finishedCounter: Long = 0L,
)

/**
 * Serviço em primeiro plano leve para o cronômetro de descanso entre séries.
 * Continua contando e vibra ao terminar mesmo com a tela apagada.
 */
class RestTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var audioFeedback: TimerAudioFeedback

    private var endElapsedRealtimeMs: Long = 0L
    private var totalSeconds: Int = 0
    private var exerciseName: String = ""
    private var lastCountdownBeepSecond: Int = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioFeedback = TimerAudioFeedback(applicationContext)
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val seconds = intent.getIntExtra(EXTRA_DURATION_SECONDS, 90).coerceIn(5, 600)
                val label = intent.getStringExtra(EXTRA_EXERCISE_NAME).orEmpty()
                startCountdown(seconds, label)
            }
            ACTION_ADJUST -> {
                val delta = intent.getIntExtra(EXTRA_DELTA_SECONDS, 15)
                adjustCountdown(delta)
            }
            ACTION_STOP -> {
                stopCountdownAndSelf(vibrate = false)
            }
        }
        return START_NOT_STICKY
    }

    private fun startCountdown(seconds: Int, label: String) {
        totalSeconds = seconds
        exerciseName = label
        lastCountdownBeepSecond = -1
        endElapsedRealtimeMs = SystemClock.elapsedRealtime() + (seconds * 1000L)

        acquirePartialWakeLock((seconds + 4) * 1000L)

        _state.value = _state.value.copy(
            isRunning = true,
            totalSeconds = seconds,
            remainingSeconds = seconds,
            exerciseName = label,
        )

        val notification = buildOngoingNotification(seconds, label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        launchTickLoop()
    }

    private fun adjustCountdown(deltaSeconds: Int) {
        if (!_state.value.isRunning) return
        val now = SystemClock.elapsedRealtime()
        val currentRemainingMs = (endElapsedRealtimeMs - now).coerceAtLeast(0L)
        val newRemainingMs = (currentRemainingMs + deltaSeconds * 1000L).coerceIn(1000L, 600_000L)
        endElapsedRealtimeMs = now + newRemainingMs
        val newRemainingSec = ((newRemainingMs + 999L) / 1000L).toInt()
        if (newRemainingSec > totalSeconds) {
            totalSeconds = newRemainingSec
        }
        acquirePartialWakeLock(newRemainingMs + 4000L)
        _state.value = _state.value.copy(
            totalSeconds = totalSeconds,
            remainingSeconds = newRemainingSec,
        )
        updateNotification(newRemainingSec)
    }

    private fun launchTickLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val remainingMs = endElapsedRealtimeMs - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    stopCountdownAndSelf(vibrate = true)
                    break
                }
                val sec = ((remainingMs + 999L) / 1000L).toInt()
                if (sec in 1..3 && sec != lastCountdownBeepSecond) {
                    lastCountdownBeepSecond = sec
                    val prefs = WorkoutTimerService.state.value
                    audioFeedback.playCountdownTick(prefs.soundEnabled, prefs.vibrationEnabled)
                }
                if (_state.value.remainingSeconds != sec) {
                    _state.value = _state.value.copy(remainingSeconds = sec)
                    updateNotification(sec)
                }
                delay(250L)
            }
        }
    }

    private fun stopCountdownAndSelf(vibrate: Boolean) {
        tickJob?.cancel()
        tickJob = null
        releaseWakeLock()

        val prev = _state.value
        _state.value = prev.copy(
            isRunning = false,
            remainingSeconds = 0,
            finishedCounter = if (vibrate) prev.finishedCounter + 1 else prev.finishedCounter,
        )

        if (vibrate) {
            val prefs = WorkoutTimerService.state.value
            audioFeedback.playCompleted(prefs.soundEnabled, prefs.vibrationEnabled)
            postFinishedNotification()
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquirePartialWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "biofit:rest_timer")
            wl.setReferenceCounted(false)
            wl.acquire(timeoutMs.coerceAtMost(610_000L))
            wakeLock = wl
        } catch (_: SecurityException) {
            // Prossegue normalmente sem WakeLock se indisponível
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
            // Ignora
        } finally {
            wakeLock = null
        }
    }

    private fun ensureNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING_ID,
            "Cronômetro de descanso",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Mostra a contagem regressiva de descanso entre séries"
            setShowBadge(false)
        }
        val done = NotificationChannel(
            CHANNEL_DONE_ID,
            "Fim do descanso",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Avisa quando o tempo de descanso terminou"
            enableVibration(true)
        }
        nm.createNotificationChannel(ongoing)
        nm.createNotificationChannel(done)
    }

    private fun buildOngoingNotification(remainingSec: Int, label: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val add15Intent = Intent(this, RestTimerService::class.java).apply {
            action = ACTION_ADJUST
            putExtra(EXTRA_DELTA_SECONDS, 15)
        }
        val add15Pending = PendingIntent.getService(
            this,
            1,
            add15Intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, RestTimerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val timeFormatted = formatTimerSeconds(remainingSec)
        val text = if (label.isNotBlank()) {
            "$timeFormatted restantes • $label"
        } else {
            "$timeFormatted restantes"
        }

        return NotificationCompat.Builder(this, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle("Descanso em andamento")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPending)
            .addAction(0, "+15s", add15Pending)
            .addAction(0, "Parar", stopPending)
            .build()
    }

    private fun updateNotification(remainingSec: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildOngoingNotification(remainingSec, exerciseName))
    }

    private fun postFinishedNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            3,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (exerciseName.isNotBlank()) {
            "Hora da próxima série de $exerciseName."
        } else {
            "Hora da próxima série."
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_DONE_ID)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle("Descanso concluído!")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .setTimeoutAfter(8000L)
            .build()
        nm.notify(FINISHED_NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        tickJob?.cancel()
        releaseWakeLock()
        audioFeedback.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ONGOING_ID = "biofit_rest_timer_ongoing"
        private const val CHANNEL_DONE_ID = "biofit_rest_timer_done"
        private const val NOTIFICATION_ID = 3001
        private const val FINISHED_NOTIFICATION_ID = 3002

        private const val ACTION_START = "com.biofit.health.timer.START"
        private const val ACTION_ADJUST = "com.biofit.health.timer.ADJUST"
        private const val ACTION_STOP = "com.biofit.health.timer.STOP"

        private const val EXTRA_DURATION_SECONDS = "duration_seconds"
        private const val EXTRA_DELTA_SECONDS = "delta_seconds"
        private const val EXTRA_EXERCISE_NAME = "exercise_name"

        private val _state = MutableStateFlow(RestTimerState())
        val state: StateFlow<RestTimerState> = _state.asStateFlow()

        fun start(context: Context, durationSeconds: Int, exerciseName: String = "") {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
                putExtra(EXTRA_EXERCISE_NAME, exerciseName)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun adjust(context: Context, deltaSeconds: Int) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA_SECONDS, deltaSeconds)
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun formatTimerSeconds(totalSec: Int): String {
            val clamped = totalSec.coerceAtLeast(0)
            val m = clamped / 60
            val s = clamped % 60
            return "%02d:%02d".format(m, s)
        }
    }
}
