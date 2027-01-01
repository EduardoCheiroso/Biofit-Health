package com.biofit.health.running

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.biofit.health.MainActivity
import com.biofit.health.R
import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.interval.AndroidIntervalVoiceCoach
import com.biofit.health.interval.CompletedPhaseSplit
import com.biofit.health.interval.IntervalEngineState
import com.biofit.health.interval.IntervalTransitionEvent
import com.biofit.health.interval.IntervalVoiceMessages
import com.biofit.health.interval.IntervalWorkoutEngine
import com.biofit.health.interval.IntervalWorkoutPlan
import com.biofit.health.interval.VoicePaceAlertCooldownPolicy
import com.biofit.health.timer.TimerAudioFeedback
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

enum class GpsSignalStatus(val labelPt: String) {
    IDLE("Pronto para iniciar"),
    SEARCHING("Buscando sinal de GPS..."),
    LOCKED("GPS ativo"),
    GPS_DISABLED("GPS desativado no aparelho"),
    NO_PERMISSION("Permissão de localização necessária"),
}

data class CompletedRunDraft(
    val startedAt: Long,
    val finishedAt: Long,
    val durationSeconds: Int,
    val distanceMeters: Double,
    val avgPaceSecondsPerKm: Int?,
    val structuredWorkoutId: Long? = null,
    val structuredWorkoutName: String? = null,
    val completedSplits: List<CompletedPhaseSplit> = emptyList(),
)

data class RunTrackingState(
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedSeconds: Int = 0,
    val distanceMeters: Double = 0.0,
    val paceSecondsPerKm: Int? = null,
    val lastAccuracyMeters: Float? = null,
    val gpsStatus: GpsSignalStatus = GpsSignalStatus.IDLE,
    val acceptedPointsCount: Int = 0,
    val discardedPointsCount: Int = 0,
    val activePlanName: String? = null,
    val voiceEnabled: Boolean = true,
    val intervalState: IntervalEngineState? = null,
    val pendingCompletedRun: CompletedRunDraft? = null,
)

/**
 * Serviço em primeiro plano leve (foregroundServiceType="location") para rastreamento
 * de corrida/caminhada por GPS offline com a tela apagada.
 *
 * Usa apenas LocationManager nativo do Android (sem Google Play Services) e filtragem
 * de ruído GPS inspirada no OpenTracks (Apache 2.0).
 */
class RunTrackingService : Service() {

    // Roda na Main thread para manter acesso serializado a gpsFilter, intervalEngine, LocationManager e TTS
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var locationManager: LocationManager? = null
    private val gpsFilter = GpsTrackFilter()

    private var runStartedWallClockMs: Long = 0L
    private var segmentStartElapsedMs: Long = 0L
    private var accumulatedElapsedMs: Long = 0L
    private var isLocationListening: Boolean = false
    private var lastNotifiedSecond: Int = -1

    private var intervalEngine: IntervalWorkoutEngine? = null
    private var voiceCoach: AndroidIntervalVoiceCoach? = null
    private var audioFeedback: TimerAudioFeedback? = null
    private val paceAlertPolicy = VoicePaceAlertCooldownPolicy()
    private var voiceEnabled: Boolean = true
    private var lastEngineTickSecond: Int = 0
    private var lastEngineDistanceMeters: Double = 0.0
    private var lastCountdownBeepSecond: Int = -1

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val st = _state.value
            if (!st.isActive || !st.isRunning) return

            val point = GpsPoint(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = if (location.hasAccuracy()) location.accuracy else 999f,
                timestampMs = if (location.time > 0L) location.time else System.currentTimeMillis(),
            )

            val decision = gpsFilter.processPoint(point)
            val currentElapsedSec = currentElapsedSeconds()
            val newDistance = gpsFilter.distanceMeters
            val newPace = RunMetricsCalculator.calculatePaceSecondsPerKm(
                distanceMeters = newDistance,
                durationSeconds = currentElapsedSec,
            )

            _state.value = _state.value.copy(
                distanceMeters = newDistance,
                paceSecondsPerKm = newPace,
                lastAccuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                gpsStatus = GpsSignalStatus.LOCKED,
                acceptedPointsCount = st.acceptedPointsCount + if (decision.accepted) 1 else 0,
                discardedPointsCount = st.discardedPointsCount + if (decision.accepted) 0 else 1,
            )
            updateNotification()
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                _state.value = _state.value.copy(gpsStatus = GpsSignalStatus.GPS_DISABLED)
                updateNotification()
            }
        }

        override fun onProviderEnabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER && _state.value.isRunning) {
                _state.value = _state.value.copy(gpsStatus = GpsSignalStatus.SEARCHING)
                updateNotification()
            }
        }

        @Deprecated("Deprecated in Android API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRun(plan = null, enableVoice = false)
            ACTION_START_STRUCTURED -> {
                val plan = pendingStructuredPlan
                val voice = intent.getBooleanExtra(EXTRA_VOICE_ENABLED, true)
                pendingStructuredPlan = null
                startRun(plan = plan, enableVoice = voice)
            }
            ACTION_PAUSE_RESUME -> togglePauseResume()
            ACTION_SKIP_PHASE -> skipIntervalPhase()
            ACTION_FINISH -> finishRun()
            ACTION_DISCARD -> discardAndStop()
        }
        return START_NOT_STICKY
    }

    private fun startRun(plan: IntervalWorkoutPlan?, enableVoice: Boolean) {
        if (!hasFineLocationPermission()) {
            _state.value = _state.value.copy(
                isActive = false,
                isRunning = false,
                isPaused = false,
                gpsStatus = GpsSignalStatus.NO_PERMISSION,
            )
            stopSelf()
            return
        }

        tickJob?.cancel()
        cleanupVoiceAndAudio()
        gpsFilter.reset()
        runStartedWallClockMs = System.currentTimeMillis()
        segmentStartElapsedMs = SystemClock.elapsedRealtime()
        accumulatedElapsedMs = 0L
        lastNotifiedSecond = -1
        lastEngineTickSecond = 0
        lastEngineDistanceMeters = 0.0
        lastCountdownBeepSecond = -1
        paceAlertPolicy.resetForNewPhase()
        voiceEnabled = enableVoice

        val engine = plan?.let { IntervalWorkoutEngine(it) }
        intervalEngine = engine
        if (engine != null) {
            audioFeedback = TimerAudioFeedback(this)
            if (enableVoice) {
                voiceCoach = AndroidIntervalVoiceCoach(this)
            }
            val startEvents = engine.start()
            handleIntervalEvents(startEvents)
        }

        val gpsEnabled = isGpsProviderEnabled()
        _state.value = RunTrackingState(
            isActive = true,
            isRunning = true,
            isPaused = false,
            elapsedSeconds = 0,
            distanceMeters = 0.0,
            paceSecondsPerKm = null,
            lastAccuracyMeters = null,
            gpsStatus = if (gpsEnabled) GpsSignalStatus.SEARCHING else GpsSignalStatus.GPS_DISABLED,
            acceptedPointsCount = 0,
            discardedPointsCount = 0,
            activePlanName = plan?.name,
            voiceEnabled = enableVoice,
            intervalState = engine?.currentState(),
            pendingCompletedRun = null,
        )

        acquirePartialWakeLock()
        promoteToForeground()
        startLocationUpdates()
        launchTickLoop()
    }

    private fun skipIntervalPhase() {
        val engine = intervalEngine ?: return
        if (!_state.value.isActive) return
        val events = engine.completeCurrentPhase()
        handleIntervalEvents(events)
        if (events.any { it is IntervalTransitionEvent.WorkoutCompleted }) {
            finishRun(fromEngineCompletion = true)
            return
        }
        _state.value = _state.value.copy(intervalState = engine.currentState())
        updateNotification()
    }

    private fun togglePauseResume() {
        val st = _state.value
        if (!st.isActive) return
        val now = SystemClock.elapsedRealtime()

        if (st.isRunning) {
            tickJob?.cancel()
            accumulatedElapsedMs += (now - segmentStartElapsedMs).coerceAtLeast(0L)
            intervalEngine?.pause()
            stopLocationUpdates()
            releaseWakeLock()

            val elapsedSec = (accumulatedElapsedMs / 1000L).toInt()
            _state.value = st.copy(
                isRunning = false,
                isPaused = true,
                elapsedSeconds = elapsedSec,
                paceSecondsPerKm = RunMetricsCalculator.calculatePaceSecondsPerKm(st.distanceMeters, elapsedSec),
                intervalState = intervalEngine?.currentState(),
            )
            updateNotification()
        } else if (st.isPaused) {
            segmentStartElapsedMs = now
            gpsFilter.startNewSegment()
            intervalEngine?.resume()
            acquirePartialWakeLock()
            val gpsEnabled = isGpsProviderEnabled()
            _state.value = st.copy(
                isRunning = true,
                isPaused = false,
                gpsStatus = if (gpsEnabled) GpsSignalStatus.SEARCHING else GpsSignalStatus.GPS_DISABLED,
                intervalState = intervalEngine?.currentState(),
            )
            startLocationUpdates()
            updateNotification()
            launchTickLoop()
        }
    }

    private fun finishRun(fromEngineCompletion: Boolean = false) {
        val st = _state.value
        if (!st.isActive) {
            stopSelf()
            return
        }

        val engine = intervalEngine
        if (engine != null && !fromEngineCompletion) {
            val engState = engine.currentState()
            if (engState.phaseElapsedSeconds > 0 || engState.phaseElapsedDistanceMeters > 0.0) {
                engine.completeCurrentPhase()
            }
        }
        val splits = engine?.currentState()?.completedSplits.orEmpty()
        val workoutId = engine?.plan?.workoutId
        val workoutName = engine?.plan?.name

        val totalSeconds = currentElapsedSeconds().coerceAtLeast(1)
        val totalDistance = gpsFilter.distanceMeters
        val avgPace = RunMetricsCalculator.calculatePaceSecondsPerKm(totalDistance, totalSeconds)
        val finishedAt = System.currentTimeMillis()
        val startedAt = if (runStartedWallClockMs > 0L) {
            runStartedWallClockMs
        } else {
            finishedAt - totalSeconds * 1000L
        }

        tickJob?.cancel()
        tickJob = null
        stopLocationUpdates()
        releaseWakeLock()
        intervalEngine = null

        _state.value = RunTrackingState(
            isActive = false,
            isRunning = false,
            isPaused = false,
            elapsedSeconds = 0,
            distanceMeters = 0.0,
            paceSecondsPerKm = null,
            lastAccuracyMeters = null,
            gpsStatus = GpsSignalStatus.IDLE,
            activePlanName = null,
            intervalState = null,
            pendingCompletedRun = CompletedRunDraft(
                startedAt = startedAt,
                finishedAt = finishedAt,
                durationSeconds = totalSeconds,
                distanceMeters = totalDistance,
                avgPaceSecondsPerKm = avgPace,
                structuredWorkoutId = workoutId,
                structuredWorkoutName = workoutName,
                completedSplits = splits,
            ),
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
        if (fromEngineCompletion && voiceCoach != null) {
            // Aguarda brevemente o TTS finalizar "Treino concluído" antes de encerrar o serviço
            serviceScope.launch {
                delay(2400L)
                if (!_state.value.isActive) {
                    cleanupVoiceAndAudio()
                    stopSelf()
                }
            }
        } else {
            cleanupVoiceAndAudio()
            stopSelf()
        }
    }

    private fun discardAndStop() {
        cleanupTrackingResources()
        intervalEngine = null
        _state.value = RunTrackingState()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun launchTickLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val sec = currentElapsedSeconds()
                val st = _state.value
                val currentDist = gpsFilter.distanceMeters
                val pace = RunMetricsCalculator.calculatePaceSecondsPerKm(currentDist, sec)

                val engine = intervalEngine
                var updatedIntervalState = st.intervalState
                if (engine != null) {
                    val deltaSec = (sec - lastEngineTickSecond).coerceAtLeast(0)
                    val deltaDist = (currentDist - lastEngineDistanceMeters).coerceAtLeast(0.0)
                    if (deltaSec > 0 || deltaDist > 0.0) {
                        lastEngineTickSecond = sec
                        lastEngineDistanceMeters = currentDist
                        val events = engine.advanceBy(
                            deltaSeconds = deltaSec,
                            deltaDistanceMeters = deltaDist,
                        )
                        handleIntervalEvents(events)
                        if (events.any { it is IntervalTransitionEvent.WorkoutCompleted }) {
                            finishRun(fromEngineCompletion = true)
                            return@launch
                        }
                        val engState = engine.currentState()
                        updatedIntervalState = engState

                        // Contagem regressiva sonora (3, 2, 1) nos últimos segundos da fase
                        val remSec = engState.phaseRemainingSeconds
                        if (remSec != null && remSec in 1..3 && remSec != lastCountdownBeepSecond) {
                            lastCountdownBeepSecond = remSec
                            audioFeedback?.playCountdownTick(soundEnabled = true, vibrationEnabled = true)
                        } else if (remSec == null || remSec > 3) {
                            lastCountdownBeepSecond = -1
                        }

                        // Feedback objetivo de pace alvo com cooldown
                        if (voiceEnabled) {
                            val paceCue = paceAlertPolicy.evaluateAlert(
                                phaseType = engState.currentPhase,
                                phaseElapsedSeconds = engState.phaseElapsedSeconds,
                                paceZoneStatus = engState.paceZoneStatus,
                                nowMs = SystemClock.elapsedRealtime(),
                            )
                            if (paceCue != null) {
                                voiceCoach?.speak(paceCue, flush = true)
                            }
                        }
                    }
                }

                _state.value = _state.value.copy(
                    elapsedSeconds = sec,
                    distanceMeters = currentDist,
                    paceSecondsPerKm = pace,
                    intervalState = updatedIntervalState,
                )
                if (sec != lastNotifiedSecond) {
                    lastNotifiedSecond = sec
                    updateNotification()
                }
                delay(500L)
            }
        }
    }

    private fun handleIntervalEvents(events: List<IntervalTransitionEvent>) {
        for (event in events) {
            when (event) {
                is IntervalTransitionEvent.WorkoutStarted -> {
                    paceAlertPolicy.resetForNewPhase()
                    lastCountdownBeepSecond = -1
                    audioFeedback?.playWorkStart(soundEnabled = true, vibrationEnabled = true)
                    if (voiceEnabled) {
                        voiceCoach?.speak(IntervalVoiceMessages.forPhaseStart(event.firstSegment))
                    }
                }
                is IntervalTransitionEvent.PhaseChanged -> {
                    paceAlertPolicy.resetForNewPhase()
                    lastCountdownBeepSecond = -1
                    if (event.nextSegment.phaseType == IntervalPhaseType.DESCANSO) {
                        audioFeedback?.playRestStart(soundEnabled = true, vibrationEnabled = true)
                    } else {
                        audioFeedback?.playWorkStart(soundEnabled = true, vibrationEnabled = true)
                    }
                    if (voiceEnabled) {
                        voiceCoach?.speak(
                            IntervalVoiceMessages.forPhaseStart(
                                segment = event.nextSegment,
                                computedSendOffRestSeconds = event.computedSendOffRestSeconds,
                                sendOffOverrunSeconds = event.sendOffOverrunSeconds,
                            )
                        )
                    }
                }
                is IntervalTransitionEvent.WorkoutCompleted -> {
                    audioFeedback?.playCompleted(soundEnabled = true, vibrationEnabled = true)
                    if (voiceEnabled) {
                        voiceCoach?.speak(IntervalVoiceMessages.forWorkoutCompleted())
                    }
                }
            }
        }
    }

    private fun currentElapsedSeconds(): Int {
        val st = _state.value
        val totalMs = if (st.isRunning) {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - segmentStartElapsedMs).coerceAtLeast(0L)
        } else {
            accumulatedElapsedMs
        }
        return (totalMs / 1000L).toInt().coerceAtLeast(0)
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (isLocationListening || !hasFineLocationPermission()) return
        val lm = locationManager ?: return
        try {
            if (lm.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    GPS_MIN_TIME_MS,
                    GPS_MIN_DISTANCE_METERS,
                    locationListener,
                    Looper.getMainLooper(),
                )
                isLocationListening = true
            } else {
                _state.value = _state.value.copy(gpsStatus = GpsSignalStatus.GPS_DISABLED)
            }
        } catch (_: SecurityException) {
            _state.value = _state.value.copy(gpsStatus = GpsSignalStatus.NO_PERMISSION)
        } catch (_: IllegalArgumentException) {
            _state.value = _state.value.copy(gpsStatus = GpsSignalStatus.GPS_DISABLED)
        }
    }

    private fun stopLocationUpdates() {
        if (!isLocationListening) return
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Exception) {
            // Ignora
        } finally {
            isLocationListening = false
        }
    }

    private fun isGpsProviderEnabled(): Boolean {
        return try {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun promoteToForeground() {
        val notification = buildOngoingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        if (!_state.value.isActive) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildOngoingNotification())
    }

    private fun buildOngoingNotification(): Notification {
        val st = _state.value
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            30,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseResumePending = PendingIntent.getService(
            this,
            31,
            Intent(this, RunTrackingService::class.java).apply { action = ACTION_PAUSE_RESUME },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val finishPending = PendingIntent.getService(
            this,
            32,
            Intent(this, RunTrackingService::class.java).apply { action = ACTION_FINISH },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val intervalSeg = st.intervalState?.currentSegment
        val title = when {
            st.isPaused -> "Corrida pausada"
            intervalSeg != null -> {
                val repLabel = if (intervalSeg.repetitionTotal > 1) {
                    " ${intervalSeg.repetitionIndex}/${intervalSeg.repetitionTotal}"
                } else {
                    ""
                }
                "${intervalSeg.phaseType.labelPt}$repLabel"
            }
            else -> "Corrida em andamento"
        }
        val timeText = RunMetricsCalculator.formatDuration(st.elapsedSeconds)
        val distText = "${RunMetricsCalculator.formatDistanceKm(st.distanceMeters)} km"
        val paceText = RunMetricsCalculator.formatPace(st.paceSecondsPerKm)
        val body = "$timeText • $distText • $paceText"

        val pauseLabel = if (st.isPaused) "Retomar" else "Pausar"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_run)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPending)
            .addAction(0, pauseLabel, pauseResumePending)
            .addAction(0, "Terminar", finishPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rastreamento de corrida (GPS)",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Mantém o GPS e o cronômetro da corrida ativos mesmo com a tela apagada"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun acquirePartialWakeLock() {
        releaseWakeLock()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "biofit:run_tracking")
            wl.setReferenceCounted(false)
            wl.acquire(MAX_WAKELOCK_MS)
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

    private fun cleanupTrackingResources() {
        tickJob?.cancel()
        tickJob = null
        stopLocationUpdates()
        releaseWakeLock()
        cleanupVoiceAndAudio()
    }

    private fun cleanupVoiceAndAudio() {
        voiceCoach?.shutdown()
        voiceCoach = null
        audioFeedback?.release()
        audioFeedback = null
    }

    override fun onDestroy() {
        cleanupTrackingResources()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "biofit_run_tracking"
        private const val NOTIFICATION_ID = 3042
        private const val GPS_MIN_TIME_MS = 1500L
        private const val GPS_MIN_DISTANCE_METERS = 1f
        private const val MAX_WAKELOCK_MS = 6 * 60 * 60 * 1000L // 6 horas máx.

        const val ACTION_START = "com.biofit.health.running.START"
        const val ACTION_START_STRUCTURED = "com.biofit.health.running.START_STRUCTURED"
        const val ACTION_PAUSE_RESUME = "com.biofit.health.running.PAUSE_RESUME"
        const val ACTION_SKIP_PHASE = "com.biofit.health.running.SKIP_PHASE"
        const val ACTION_FINISH = "com.biofit.health.running.FINISH"
        const val ACTION_DISCARD = "com.biofit.health.running.DISCARD"
        const val EXTRA_VOICE_ENABLED = "extra_voice_enabled"

        @Volatile
        private var pendingStructuredPlan: IntervalWorkoutPlan? = null

        private val _state = MutableStateFlow(RunTrackingState())
        val state: StateFlow<RunTrackingState> = _state.asStateFlow()

        fun startRun(context: Context) {
            pendingStructuredPlan = null
            val intent = Intent(context, RunTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startStructuredRun(
            context: Context,
            plan: IntervalWorkoutPlan,
            voiceEnabled: Boolean = true,
        ) {
            pendingStructuredPlan = plan
            val intent = Intent(context, RunTrackingService::class.java).apply {
                action = ACTION_START_STRUCTURED
                putExtra(EXTRA_VOICE_ENABLED, voiceEnabled)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun skipCurrentPhase(context: Context) {
            val intent = Intent(context, RunTrackingService::class.java).apply {
                action = ACTION_SKIP_PHASE
            }
            context.startService(intent)
        }

        fun togglePauseResume(context: Context) {
            val intent = Intent(context, RunTrackingService::class.java).apply {
                action = ACTION_PAUSE_RESUME
            }
            context.startService(intent)
        }

        fun finishRun(context: Context) {
            val intent = Intent(context, RunTrackingService::class.java).apply {
                action = ACTION_FINISH
            }
            context.startService(intent)
        }

        fun discardRun(context: Context) {
            val intent = Intent(context, RunTrackingService::class.java).apply {
                action = ACTION_DISCARD
            }
            context.startService(intent)
        }

        fun consumeCompletedRunDraft() {
            _state.value = _state.value.copy(pendingCompletedRun = null)
        }
    }
}
