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

enum class WorkoutTimerMode {
    IDLE,
    STOPWATCH,
    COUNTDOWN,
    INTERVAL,
    ISOMETRIC,
}

enum class IntervalPhase(val labelPt: String) {
    WORK("Trabalho"),
    REST("Descanso"),
}

data class LapRecord(
    val lapNumber: Int,
    val lapMillis: Long,
    val totalMillis: Long,
)

data class IsometricTarget(
    val setId: Long,
    val workoutExerciseId: Long,
    val exerciseName: String,
    val setNumber: Int,
)

data class CompletedIsometricResult(
    val target: IsometricTarget,
    val durationSeconds: Int,
    val completedAtMs: Long,
)

data class WorkoutTimerState(
    val mode: WorkoutTimerMode = WorkoutTimerMode.IDLE,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMillis: Long = 0L,
    val remainingMillis: Long = 0L,
    val phaseTotalMillis: Long = 0L,
    val currentLapMillis: Long = 0L,
    val laps: List<LapRecord> = emptyList(),
    // Configuração / progresso de intervalos (HIIT, Tabata, EMOM)
    val intervalTitle: String = "",
    val intervalPhase: IntervalPhase = IntervalPhase.WORK,
    val currentRound: Int = 1,
    val totalRounds: Int = 1,
    val workSeconds: Int = 20,
    val restSeconds: Int = 10,
    // Isometria vinculada a uma série TIME_SECONDS
    val isometricTarget: IsometricTarget? = null,
    val completedIsometric: CompletedIsometricResult? = null,
    // Preferências de alerta
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    // Contador de conclusão para feedback na UI
    val finishedCounter: Long = 0L,
    val lastFinishedLabel: String = "",
)

/**
 * Serviço em primeiro plano leve e preciso para todos os modos do Cronômetro (Estação 3B):
 * - Cronômetro com voltas (Stopwatch)
 * - Contagem regressiva (Countdown)
 * - Intervalos (HIIT / Calistenia / Tabata / EMOM)
 * - Cronômetro de isometria integrado ao treino
 *
 * Usa SystemClock.elapsedRealtime() para zero drift mesmo com a tela apagada.
 */
class WorkoutTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var audioFeedback: TimerAudioFeedback

    // Marcadores internos baseados em elapsedRealtime
    private var startElapsedMs: Long = 0L
    private var accumulatedElapsedMs: Long = 0L
    private var lastLapTotalMs: Long = 0L

    private var countdownEndElapsedMs: Long = 0L
    private var countdownRemainingOnPauseMs: Long = 0L
    private var countdownTotalMs: Long = 0L
    private var countdownLabel: String = ""

    private var intervalPhaseEndElapsedMs: Long = 0L
    private var intervalRemainingOnPauseMs: Long = 0L
    private var intervalWorkSec: Int = 20
    private var intervalRestSec: Int = 10
    private var intervalTotalRounds: Int = 8
    private var intervalCurrentRound: Int = 1
    private var intervalPhase: IntervalPhase = IntervalPhase.WORK
    private var intervalTitle: String = "Intervalos"

    private var lastNotifiedSecond: Int = -1
    private var lastCountdownBeepSecond: Int = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioFeedback = TimerAudioFeedback(applicationContext)
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_STOPWATCH -> {
                startStopwatch()
            }
            ACTION_LAP -> {
                recordLap()
            }
            ACTION_START_COUNTDOWN -> {
                val seconds = intent.getIntExtra(EXTRA_DURATION_SECONDS, 60).coerceIn(1, 36000)
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
                startCountdown(seconds, label)
            }
            ACTION_START_INTERVAL -> {
                val work = intent.getIntExtra(EXTRA_WORK_SECONDS, 20).coerceIn(5, 3600)
                val rest = intent.getIntExtra(EXTRA_REST_SECONDS, 10).coerceIn(0, 3600)
                val rounds = intent.getIntExtra(EXTRA_ROUNDS, 8).coerceIn(1, 100)
                val title = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "Intervalos" }
                startInterval(work, rest, rounds, title)
            }
            ACTION_START_ISOMETRIC -> {
                val setId = intent.getLongExtra(EXTRA_SET_ID, -1L)
                val workoutExerciseId = intent.getLongExtra(EXTRA_WORKOUT_EXERCISE_ID, -1L)
                val exerciseName = intent.getStringExtra(EXTRA_LABEL).orEmpty()
                val setNumber = intent.getIntExtra(EXTRA_SET_NUMBER, 1)
                if (setId > 0L) {
                    startIsometric(
                        IsometricTarget(
                            setId = setId,
                            workoutExerciseId = workoutExerciseId,
                            exerciseName = exerciseName,
                            setNumber = setNumber,
                        ),
                    )
                }
            }
            ACTION_PAUSE_RESUME -> {
                togglePauseResume()
            }
            ACTION_FINISH_ISOMETRIC -> {
                finishIsometricAndEmitResult()
            }
            ACTION_STOP -> {
                stopAndReset()
            }
        }
        return START_NOT_STICKY
    }

    private fun startStopwatch() {
        tickJob?.cancel()
        val now = SystemClock.elapsedRealtime()
        startElapsedMs = now
        accumulatedElapsedMs = 0L
        lastLapTotalMs = 0L
        lastNotifiedSecond = -1
        lastCountdownBeepSecond = -1

        acquirePartialWakeLock(MAX_WAKELOCK_MS)

        _state.value = _state.value.copy(
            mode = WorkoutTimerMode.STOPWATCH,
            isRunning = true,
            isPaused = false,
            elapsedMillis = 0L,
            remainingMillis = 0L,
            phaseTotalMillis = 0L,
            currentLapMillis = 0L,
            laps = emptyList(),
            isometricTarget = null,
        )

        promoteToForeground()
        launchStopwatchLoop()
    }

    private fun recordLap() {
        val st = _state.value
        if (st.mode != WorkoutTimerMode.STOPWATCH || (!st.isRunning && !st.isPaused)) return
        val totalMs = if (st.isRunning) {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - startElapsedMs)
        } else {
            accumulatedElapsedMs
        }
        val lapMs = (totalMs - lastLapTotalMs).coerceAtLeast(0L)
        lastLapTotalMs = totalMs
        val newLap = LapRecord(
            lapNumber = st.laps.size + 1,
            lapMillis = lapMs,
            totalMillis = totalMs,
        )
        audioFeedback.playLapFeedback(st.vibrationEnabled)
        _state.value = st.copy(
            elapsedMillis = totalMs,
            currentLapMillis = 0L,
            laps = listOf(newLap) + st.laps,
        )
    }

    private fun startCountdown(seconds: Int, label: String) {
        tickJob?.cancel()
        val now = SystemClock.elapsedRealtime()
        countdownTotalMs = seconds * 1000L
        countdownEndElapsedMs = now + countdownTotalMs
        countdownRemainingOnPauseMs = countdownTotalMs
        countdownLabel = label.ifBlank { "Contagem regressiva" }
        lastNotifiedSecond = seconds
        lastCountdownBeepSecond = -1

        acquirePartialWakeLock((countdownTotalMs + 6000L).coerceAtMost(MAX_WAKELOCK_MS))

        _state.value = _state.value.copy(
            mode = WorkoutTimerMode.COUNTDOWN,
            isRunning = true,
            isPaused = false,
            elapsedMillis = 0L,
            remainingMillis = countdownTotalMs,
            phaseTotalMillis = countdownTotalMs,
            intervalTitle = countdownLabel,
            isometricTarget = null,
        )

        promoteToForeground()
        launchCountdownLoop()
    }

    private fun startInterval(workSec: Int, restSec: Int, rounds: Int, title: String) {
        tickJob?.cancel()
        intervalWorkSec = workSec
        intervalRestSec = restSec
        intervalTotalRounds = rounds
        intervalCurrentRound = 1
        intervalPhase = IntervalPhase.WORK
        intervalTitle = title

        val totalEstimatedMs = (workSec + restSec).toLong() * rounds * 1000L + 10_000L
        acquirePartialWakeLock(totalEstimatedMs.coerceAtMost(MAX_WAKELOCK_MS))

        val phaseMs = workSec * 1000L
        intervalPhaseEndElapsedMs = SystemClock.elapsedRealtime() + phaseMs
        intervalRemainingOnPauseMs = phaseMs
        lastNotifiedSecond = workSec
        lastCountdownBeepSecond = -1

        val currentAudio = _state.value
        audioFeedback.playWorkStart(currentAudio.soundEnabled, currentAudio.vibrationEnabled)

        _state.value = currentAudio.copy(
            mode = WorkoutTimerMode.INTERVAL,
            isRunning = true,
            isPaused = false,
            elapsedMillis = 0L,
            remainingMillis = phaseMs,
            phaseTotalMillis = phaseMs,
            intervalTitle = title,
            intervalPhase = IntervalPhase.WORK,
            currentRound = 1,
            totalRounds = rounds,
            workSeconds = workSec,
            restSeconds = restSec,
            isometricTarget = null,
        )

        promoteToForeground()
        launchIntervalLoop()
    }

    private fun startIsometric(target: IsometricTarget) {
        tickJob?.cancel()
        val now = SystemClock.elapsedRealtime()
        startElapsedMs = now
        accumulatedElapsedMs = 0L
        lastNotifiedSecond = 0
        lastCountdownBeepSecond = -1

        acquirePartialWakeLock(MAX_WAKELOCK_MS)

        val currentAudio = _state.value
        audioFeedback.playWorkStart(currentAudio.soundEnabled, currentAudio.vibrationEnabled)

        _state.value = currentAudio.copy(
            mode = WorkoutTimerMode.ISOMETRIC,
            isRunning = true,
            isPaused = false,
            elapsedMillis = 0L,
            remainingMillis = 0L,
            phaseTotalMillis = 0L,
            isometricTarget = target,
            completedIsometric = null,
        )

        promoteToForeground()
        launchIsometricLoop()
    }

    private fun togglePauseResume() {
        val st = _state.value
        val now = SystemClock.elapsedRealtime()
        when (st.mode) {
            WorkoutTimerMode.STOPWATCH -> {
                if (st.isRunning) {
                    tickJob?.cancel()
                    accumulatedElapsedMs += (now - startElapsedMs).coerceAtLeast(0L)
                    releaseWakeLock()
                    _state.value = st.copy(
                        isRunning = false,
                        isPaused = true,
                        elapsedMillis = accumulatedElapsedMs,
                        currentLapMillis = (accumulatedElapsedMs - lastLapTotalMs).coerceAtLeast(0L),
                    )
                    updateNotification()
                } else if (st.isPaused) {
                    startElapsedMs = now
                    acquirePartialWakeLock(MAX_WAKELOCK_MS)
                    _state.value = st.copy(isRunning = true, isPaused = false)
                    updateNotification()
                    launchStopwatchLoop()
                }
            }
            WorkoutTimerMode.COUNTDOWN -> {
                if (st.isRunning) {
                    tickJob?.cancel()
                    countdownRemainingOnPauseMs = (countdownEndElapsedMs - now).coerceAtLeast(0L)
                    releaseWakeLock()
                    _state.value = st.copy(
                        isRunning = false,
                        isPaused = true,
                        remainingMillis = countdownRemainingOnPauseMs,
                    )
                    updateNotification()
                } else if (st.isPaused) {
                    countdownEndElapsedMs = now + countdownRemainingOnPauseMs
                    acquirePartialWakeLock((countdownRemainingOnPauseMs + 6000L).coerceAtMost(MAX_WAKELOCK_MS))
                    _state.value = st.copy(isRunning = true, isPaused = false)
                    updateNotification()
                    launchCountdownLoop()
                }
            }
            WorkoutTimerMode.INTERVAL -> {
                if (st.isRunning) {
                    tickJob?.cancel()
                    intervalRemainingOnPauseMs = (intervalPhaseEndElapsedMs - now).coerceAtLeast(0L)
                    releaseWakeLock()
                    _state.value = st.copy(
                        isRunning = false,
                        isPaused = true,
                        remainingMillis = intervalRemainingOnPauseMs,
                    )
                    updateNotification()
                } else if (st.isPaused) {
                    intervalPhaseEndElapsedMs = now + intervalRemainingOnPauseMs
                    val remainingRounds = (intervalTotalRounds - intervalCurrentRound).coerceAtLeast(0)
                    val remainingEstMs = intervalRemainingOnPauseMs +
                        remainingRounds.toLong() * (intervalWorkSec + intervalRestSec) * 1000L + 10_000L
                    acquirePartialWakeLock(remainingEstMs.coerceAtMost(MAX_WAKELOCK_MS))
                    _state.value = st.copy(isRunning = true, isPaused = false)
                    updateNotification()
                    launchIntervalLoop()
                }
            }
            WorkoutTimerMode.ISOMETRIC -> {
                if (st.isRunning) {
                    tickJob?.cancel()
                    accumulatedElapsedMs += (now - startElapsedMs).coerceAtLeast(0L)
                    releaseWakeLock()
                    _state.value = st.copy(
                        isRunning = false,
                        isPaused = true,
                        elapsedMillis = accumulatedElapsedMs,
                    )
                    updateNotification()
                } else if (st.isPaused) {
                    startElapsedMs = now
                    acquirePartialWakeLock(MAX_WAKELOCK_MS)
                    _state.value = st.copy(isRunning = true, isPaused = false)
                    updateNotification()
                    launchIsometricLoop()
                }
            }
            WorkoutTimerMode.IDLE -> Unit
        }
    }

    private fun finishIsometricAndEmitResult() {
        val st = _state.value
        val target = st.isometricTarget
        if (st.mode != WorkoutTimerMode.ISOMETRIC || target == null) {
            stopAndReset()
            return
        }
        val totalMs = if (st.isRunning) {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
        } else {
            accumulatedElapsedMs
        }
        val seconds = ((totalMs + 499L) / 1000L).toInt().coerceAtLeast(1)

        tickJob?.cancel()
        tickJob = null
        releaseWakeLock()
        audioFeedback.playCompleted(st.soundEnabled, st.vibrationEnabled)

        _state.value = st.copy(
            mode = WorkoutTimerMode.IDLE,
            isRunning = false,
            isPaused = false,
            elapsedMillis = 0L,
            remainingMillis = 0L,
            phaseTotalMillis = 0L,
            isometricTarget = null,
            completedIsometric = CompletedIsometricResult(
                target = target,
                durationSeconds = seconds,
                completedAtMs = System.currentTimeMillis(),
            ),
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun launchStopwatchLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val totalMs = accumulatedElapsedMs + (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
                val lapMs = (totalMs - lastLapTotalMs).coerceAtLeast(0L)
                _state.value = _state.value.copy(
                    elapsedMillis = totalMs,
                    currentLapMillis = lapMs,
                )
                val sec = (totalMs / 1000L).toInt()
                if (sec != lastNotifiedSecond) {
                    lastNotifiedSecond = sec
                    updateNotification()
                }
                delay(50L)
            }
        }
    }

    private fun launchIsometricLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val totalMs = accumulatedElapsedMs + (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
                _state.value = _state.value.copy(elapsedMillis = totalMs)
                val sec = (totalMs / 1000L).toInt()
                if (sec != lastNotifiedSecond) {
                    lastNotifiedSecond = sec
                    updateNotification()
                }
                delay(100L)
            }
        }
    }

    private fun launchCountdownLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val remainingMs = countdownEndElapsedMs - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    completeTimerAndSelf(
                        title = "Contagem concluída!",
                        body = "$countdownLabel terminou.",
                    )
                    break
                }
                val sec = ((remainingMs + 999L) / 1000L).toInt()
                if (sec in 1..3 && sec != lastCountdownBeepSecond) {
                    lastCountdownBeepSecond = sec
                    val cur = _state.value
                    audioFeedback.playCountdownTick(cur.soundEnabled, cur.vibrationEnabled)
                }
                _state.value = _state.value.copy(remainingMillis = remainingMs)
                if (sec != lastNotifiedSecond) {
                    lastNotifiedSecond = sec
                    updateNotification()
                }
                delay(100L)
            }
        }
    }

    private fun launchIntervalLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val remainingMs = intervalPhaseEndElapsedMs - now
                if (remainingMs <= 0L) {
                    val advanced = advanceIntervalPhase(now)
                    if (!advanced) {
                        completeTimerAndSelf(
                            title = "$intervalTitle concluído!",
                            body = "$intervalTotalRounds rodadas finalizadas.",
                        )
                        break
                    }
                    continue
                }

                val sec = ((remainingMs + 999L) / 1000L).toInt()
                if (sec in 1..3 && sec != lastCountdownBeepSecond) {
                    lastCountdownBeepSecond = sec
                    val cur = _state.value
                    audioFeedback.playCountdownTick(cur.soundEnabled, cur.vibrationEnabled)
                }
                _state.value = _state.value.copy(remainingMillis = remainingMs)
                if (sec != lastNotifiedSecond) {
                    lastNotifiedSecond = sec
                    updateNotification()
                }
                delay(100L)
            }
        }
    }

    /**
     * Avança para a próxima fase do intervalo preservando o instante exato de transição
     * para evitar acúmulo de atraso em múltiplas rodadas com a tela apagada.
     */
    private fun advanceIntervalPhase(now: Long): Boolean {
        val cur = _state.value
        val overrunMs = (now - intervalPhaseEndElapsedMs).coerceIn(0L, 1500L)

        if (intervalPhase == IntervalPhase.WORK) {
            if (intervalRestSec > 0) {
                // Se for a última rodada e tiver descanso configurado, ainda faz ou encerra?
                // Em HIIT/Tabata padrão, após o último bloco de trabalho encerra o treino.
                if (intervalCurrentRound >= intervalTotalRounds) {
                    return false
                }
                intervalPhase = IntervalPhase.REST
                val nextMs = intervalRestSec * 1000L
                intervalPhaseEndElapsedMs = now + nextMs - overrunMs
                lastCountdownBeepSecond = -1
                lastNotifiedSecond = intervalRestSec
                audioFeedback.playRestStart(cur.soundEnabled, cur.vibrationEnabled)
                _state.value = cur.copy(
                    intervalPhase = IntervalPhase.REST,
                    remainingMillis = (intervalPhaseEndElapsedMs - now).coerceAtLeast(0L),
                    phaseTotalMillis = nextMs,
                )
                updateNotification()
                return true
            } else {
                // EMOM ou intervalo sem descanso: avança direto para próxima rodada
                if (intervalCurrentRound >= intervalTotalRounds) {
                    return false
                }
                intervalCurrentRound += 1
                val nextMs = intervalWorkSec * 1000L
                intervalPhaseEndElapsedMs = now + nextMs - overrunMs
                lastCountdownBeepSecond = -1
                lastNotifiedSecond = intervalWorkSec
                audioFeedback.playWorkStart(cur.soundEnabled, cur.vibrationEnabled)
                _state.value = cur.copy(
                    intervalPhase = IntervalPhase.WORK,
                    currentRound = intervalCurrentRound,
                    remainingMillis = (intervalPhaseEndElapsedMs - now).coerceAtLeast(0L),
                    phaseTotalMillis = nextMs,
                )
                updateNotification()
                return true
            }
        } else {
            // Fim do descanso -> próxima rodada de trabalho
            if (intervalCurrentRound >= intervalTotalRounds) {
                return false
            }
            intervalCurrentRound += 1
            intervalPhase = IntervalPhase.WORK
            val nextMs = intervalWorkSec * 1000L
            intervalPhaseEndElapsedMs = now + nextMs - overrunMs
            lastCountdownBeepSecond = -1
            lastNotifiedSecond = intervalWorkSec
            audioFeedback.playWorkStart(cur.soundEnabled, cur.vibrationEnabled)
            _state.value = cur.copy(
                intervalPhase = IntervalPhase.WORK,
                currentRound = intervalCurrentRound,
                remainingMillis = (intervalPhaseEndElapsedMs - now).coerceAtLeast(0L),
                phaseTotalMillis = nextMs,
            )
            updateNotification()
            return true
        }
    }

    private fun completeTimerAndSelf(title: String, body: String) {
        tickJob?.cancel()
        tickJob = null
        releaseWakeLock()

        val prev = _state.value
        audioFeedback.playCompleted(prev.soundEnabled, prev.vibrationEnabled)

        _state.value = prev.copy(
            mode = WorkoutTimerMode.IDLE,
            isRunning = false,
            isPaused = false,
            remainingMillis = 0L,
            finishedCounter = prev.finishedCounter + 1,
            lastFinishedLabel = title,
        )

        postFinishedNotification(title, body)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopAndReset() {
        tickJob?.cancel()
        tickJob = null
        releaseWakeLock()

        val prev = _state.value
        _state.value = prev.copy(
            mode = WorkoutTimerMode.IDLE,
            isRunning = false,
            isPaused = false,
            elapsedMillis = 0L,
            remainingMillis = 0L,
            phaseTotalMillis = 0L,
            currentLapMillis = 0L,
            laps = emptyList(),
            isometricTarget = null,
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun promoteToForeground() {
        val notification = buildOngoingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquirePartialWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "biofit:workout_timer")
            wl.setReferenceCounted(false)
            wl.acquire(timeoutMs.coerceIn(5_000L, MAX_WAKELOCK_MS))
            wakeLock = wl
        } catch (_: SecurityException) {
            // Prossegue sem WakeLock se indisponível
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
            "Cronômetro de treino",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Mantém voltas, contagem regressiva, intervalos e isometria ativos com a tela apagada"
            setShowBadge(false)
        }
        val done = NotificationChannel(
            CHANNEL_DONE_ID,
            "Alertas do cronômetro",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Avisa quando a contagem regressiva ou treino intervalado termina"
            enableVibration(true)
        }
        nm.createNotificationChannel(ongoing)
        nm.createNotificationChannel(done)
    }

    private fun buildOngoingNotification(): Notification {
        val st = _state.value
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseResumeIntent = Intent(this, WorkoutTimerService::class.java).apply {
            action = ACTION_PAUSE_RESUME
        }
        val pauseResumePending = PendingIntent.getService(
            this,
            11,
            pauseResumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, WorkoutTimerService::class.java).apply {
            action = if (st.mode == WorkoutTimerMode.ISOMETRIC) ACTION_FINISH_ISOMETRIC else ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            12,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pausedSuffix = if (st.isPaused) " (Pausado)" else ""
        val (title, text) = when (st.mode) {
            WorkoutTimerMode.STOPWATCH -> {
                "Cronômetro$pausedSuffix" to
                    "${formatSeconds((st.elapsedMillis / 1000L).toInt())} • ${st.laps.size} voltas"
            }
            WorkoutTimerMode.COUNTDOWN -> {
                val sec = ((st.remainingMillis + 999L) / 1000L).toInt()
                "${st.intervalTitle.ifBlank { "Contagem regressiva" }}$pausedSuffix" to
                    "${formatSeconds(sec)} restantes"
            }
            WorkoutTimerMode.INTERVAL -> {
                val sec = ((st.remainingMillis + 999L) / 1000L).toInt()
                "${st.intervalTitle} • ${st.intervalPhase.labelPt}$pausedSuffix" to
                    "${formatSeconds(sec)} • Rodada ${st.currentRound}/${st.totalRounds}"
            }
            WorkoutTimerMode.ISOMETRIC -> {
                val name = st.isometricTarget?.exerciseName.orEmpty().ifBlank { "Isometria" }
                "Isometria: $name$pausedSuffix" to
                    "${formatSeconds((st.elapsedMillis / 1000L).toInt())} • Série ${st.isometricTarget?.setNumber ?: 1}"
            }
            WorkoutTimerMode.IDLE -> "Cronômetro" to "Pronto"
        }

        val pauseLabel = if (st.isPaused) "Retomar" else "Pausar"
        val stopLabel = if (st.mode == WorkoutTimerMode.ISOMETRIC) "Concluir" else "Parar"

        return NotificationCompat.Builder(this, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPending)
            .addAction(0, pauseLabel, pauseResumePending)
            .addAction(0, stopLabel, stopPending)
            .build()
    }

    private fun updateNotification() {
        if (_state.value.mode == WorkoutTimerMode.IDLE) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildOngoingNotification())
    }

    private fun postFinishedNotification(title: String, body: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            13,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_DONE_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .setTimeoutAfter(10_000L)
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
        private const val CHANNEL_ONGOING_ID = "biofit_workout_timer_ongoing"
        private const val CHANNEL_DONE_ID = "biofit_workout_timer_done"
        private const val NOTIFICATION_ID = 3101
        private const val FINISHED_NOTIFICATION_ID = 3102
        private const val MAX_WAKELOCK_MS = 3_600_000L // 1 hora máximo por aquisição

        private const val ACTION_START_STOPWATCH = "com.biofit.health.timer.WORKOUT_START_STOPWATCH"
        private const val ACTION_LAP = "com.biofit.health.timer.WORKOUT_LAP"
        private const val ACTION_START_COUNTDOWN = "com.biofit.health.timer.WORKOUT_START_COUNTDOWN"
        private const val ACTION_START_INTERVAL = "com.biofit.health.timer.WORKOUT_START_INTERVAL"
        private const val ACTION_START_ISOMETRIC = "com.biofit.health.timer.WORKOUT_START_ISOMETRIC"
        private const val ACTION_PAUSE_RESUME = "com.biofit.health.timer.WORKOUT_PAUSE_RESUME"
        private const val ACTION_FINISH_ISOMETRIC = "com.biofit.health.timer.WORKOUT_FINISH_ISOMETRIC"
        private const val ACTION_STOP = "com.biofit.health.timer.WORKOUT_STOP"

        private const val EXTRA_DURATION_SECONDS = "duration_seconds"
        private const val EXTRA_WORK_SECONDS = "work_seconds"
        private const val EXTRA_REST_SECONDS = "rest_seconds"
        private const val EXTRA_ROUNDS = "rounds"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_SET_ID = "set_id"
        private const val EXTRA_WORKOUT_EXERCISE_ID = "workout_exercise_id"
        private const val EXTRA_SET_NUMBER = "set_number"

        private val _state = MutableStateFlow(WorkoutTimerState())
        val state: StateFlow<WorkoutTimerState> = _state.asStateFlow()

        fun updateFeedbackPreferences(soundEnabled: Boolean, vibrationEnabled: Boolean) {
            _state.value = _state.value.copy(
                soundEnabled = soundEnabled,
                vibrationEnabled = vibrationEnabled,
            )
        }

        fun consumeCompletedIsometric() {
            if (_state.value.completedIsometric != null) {
                _state.value = _state.value.copy(completedIsometric = null)
            }
        }

        fun startStopwatch(context: Context) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_START_STOPWATCH
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun recordLap(context: Context) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_LAP
            }
            context.startService(intent)
        }

        fun startCountdown(context: Context, durationSeconds: Int, label: String = "") {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_START_COUNTDOWN
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
                putExtra(EXTRA_LABEL, label)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startInterval(
            context: Context,
            workSeconds: Int,
            restSeconds: Int,
            rounds: Int,
            title: String = "Intervalos",
        ) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_START_INTERVAL
                putExtra(EXTRA_WORK_SECONDS, workSeconds)
                putExtra(EXTRA_REST_SECONDS, restSeconds)
                putExtra(EXTRA_ROUNDS, rounds)
                putExtra(EXTRA_LABEL, title)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startIsometric(
            context: Context,
            setId: Long,
            workoutExerciseId: Long,
            exerciseName: String,
            setNumber: Int,
        ) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_START_ISOMETRIC
                putExtra(EXTRA_SET_ID, setId)
                putExtra(EXTRA_WORKOUT_EXERCISE_ID, workoutExerciseId)
                putExtra(EXTRA_LABEL, exerciseName)
                putExtra(EXTRA_SET_NUMBER, setNumber)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun togglePauseResume(context: Context) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_PAUSE_RESUME
            }
            context.startService(intent)
        }

        fun finishIsometric(context: Context) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_FINISH_ISOMETRIC
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun formatSeconds(totalSec: Int): String {
            val clamped = totalSec.coerceAtLeast(0)
            val h = clamped / 3600
            val m = (clamped % 3600) / 60
            val s = clamped % 60
            return if (h > 0) {
                "%d:%02d:%02d".format(h, m, s)
            } else {
                "%02d:%02d".format(m, s)
            }
        }

        fun formatMillisWithTenths(totalMs: Long): String {
            val clamped = totalMs.coerceAtLeast(0L)
            val tenths = (clamped % 1000L) / 100L
            val totalSec = (clamped / 1000L).toInt()
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            return if (h > 0) {
                "%d:%02d:%02d.%d".format(h, m, s, tenths)
            } else {
                "%02d:%02d.%d".format(m, s, tenths)
            }
        }
    }
}
