package com.biofit.health.running

import com.biofit.health.data.DailyStepStorageSnapshot
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ponto GPS enxuto usado no filtro de rastreamento offline.
 * Inspirado nas regras de filtragem de distância e precisão do OpenTracks (Apache 2.0).
 */
data class GpsPoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMs: Long,
)

/**
 * Parâmetros de filtragem de ruído GPS inspirados no OpenTracks (Apache 2.0):
 * - maxAccuracyMeters: descarta pontos com incerteza de GPS muito alta (padrão 35 m).
 * - minDistanceMeters: descarta micro-oscilações quando o usuário está parado (padrão 3 m).
 * - maxSpeedMps: descarta saltos irreais/teleportes de GPS (padrão 14 m/s ~ 50,4 km/h).
 * - minMovingSpeedMps: abaixo disso, exige deslocamento maior que metade da precisão para evitar drift parado.
 */
data class GpsFilterConfig(
    val maxAccuracyMeters: Float = 35f,
    val minDistanceMeters: Double = 3.0,
    val maxSpeedMps: Double = 14.0,
    val minMovingSpeedMps: Double = 0.4,
)

enum class GpsRejectReason {
    INVALID_COORDINATES,
    POOR_ACCURACY,
    NON_INCREASING_TIME,
    STATIONARY_NOISE,
    UNREALISTIC_JUMP,
}

data class GpsFilterDecision(
    val accepted: Boolean,
    val addedDistanceMeters: Double = 0.0,
    val rejectReason: GpsRejectReason? = null,
)

/**
 * Filtro incremental de pontos GPS para corrida/caminhada offline.
 * Mantém o último ponto aceito e suporta quebra de segmento ao pausar/retomar
 * para não somar distância em linha reta durante pausas.
 */
class GpsTrackFilter(
    private val config: GpsFilterConfig = GpsFilterConfig(),
) {
    private var lastAcceptedPoint: GpsPoint? = null
    private var totalDistanceMeters: Double = 0.0

    val distanceMeters: Double
        get() = totalDistanceMeters

    fun reset() {
        lastAcceptedPoint = null
        totalDistanceMeters = 0.0
    }

    /**
     * Inicia novo segmento após pausa, preservando a distância acumulada sem ligar
     * o ponto anterior ao ponto após a retomada.
     */
    fun startNewSegment() {
        lastAcceptedPoint = null
    }

    fun processPoint(point: GpsPoint): GpsFilterDecision {
        if (!point.latitude.isFinite() || !point.longitude.isFinite() ||
            point.latitude !in -90.0..90.0 || point.longitude !in -180.0..180.0
        ) {
            return GpsFilterDecision(accepted = false, rejectReason = GpsRejectReason.INVALID_COORDINATES)
        }

        if (!point.accuracyMeters.isFinite() ||
            point.accuracyMeters <= 0f ||
            point.accuracyMeters > config.maxAccuracyMeters
        ) {
            return GpsFilterDecision(accepted = false, rejectReason = GpsRejectReason.POOR_ACCURACY)
        }

        val previous = lastAcceptedPoint
        if (previous == null) {
            lastAcceptedPoint = point
            return GpsFilterDecision(accepted = true, addedDistanceMeters = 0.0)
        }

        val deltaMs = point.timestampMs - previous.timestampMs
        if (deltaMs <= 0L) {
            return GpsFilterDecision(accepted = false, rejectReason = GpsRejectReason.NON_INCREASING_TIME)
        }

        val segmentMeters = RunMetricsCalculator.haversineDistanceMeters(
            lat1 = previous.latitude,
            lon1 = previous.longitude,
            lat2 = point.latitude,
            lon2 = point.longitude,
        )
        val deltaSeconds = deltaMs / 1000.0
        val speedMps = segmentMeters / deltaSeconds

        if (speedMps > config.maxSpeedMps) {
            return GpsFilterDecision(accepted = false, rejectReason = GpsRejectReason.UNREALISTIC_JUMP)
        }

        val adaptiveMinDistance = if (speedMps < config.minMovingSpeedMps) {
            maxOf(config.minDistanceMeters, point.accuracyMeters.toDouble() * 0.5)
        } else {
            config.minDistanceMeters
        }

        if (segmentMeters < adaptiveMinDistance) {
            return GpsFilterDecision(accepted = false, rejectReason = GpsRejectReason.STATIONARY_NOISE)
        }

        totalDistanceMeters += segmentMeters
        lastAcceptedPoint = point
        return GpsFilterDecision(accepted = true, addedDistanceMeters = segmentMeters)
    }
}

data class StepGoalProgress(
    val steps: Int,
    val goal: Int,
    val fraction: Float,
    val percentage: Int,
    val remainingSteps: Int,
    val isGoalReached: Boolean,
)

data class StepCounterUpdateResult(
    val todaySteps: Int,
    val updatedSnapshot: DailyStepStorageSnapshot,
)

object RunMetricsCalculator {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val MIN_DISTANCE_FOR_PACE_METERS = 20.0

    /**
     * Calcula a distância geodésica em metros entre duas coordenadas usando a fórmula de Haversine.
     */
    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Calcula o ritmo médio (pace) em segundos por quilômetro.
     * Retorna null se a distância ainda for muito pequena (< 20 m) ou se o tempo for <= 0.
     */
    fun calculatePaceSecondsPerKm(
        distanceMeters: Double,
        durationSeconds: Int,
    ): Int? {
        if (distanceMeters < MIN_DISTANCE_FOR_PACE_METERS || durationSeconds <= 0) {
            return null
        }
        val km = distanceMeters / 1000.0
        val paceSec = (durationSeconds / km).roundToInt()
        return paceSec.coerceIn(60, 5999)
    }

    fun formatPace(paceSecondsPerKm: Int?): String {
        if (paceSecondsPerKm == null || paceSecondsPerKm <= 0) return "--:-- /km"
        val minutes = paceSecondsPerKm / 60
        val seconds = paceSecondsPerKm % 60
        return String.format(Locale.US, "%d:%02d /km", minutes, seconds)
    }

    fun formatDistanceKm(distanceMeters: Double): String {
        val km = (distanceMeters.coerceAtLeast(0.0)) / 1000.0
        return String.format(Locale("pt", "BR"), "%.2f", km)
    }

    fun formatDuration(durationSeconds: Int): String {
        val safe = durationSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Calcula o progresso da meta diária de passos de forma segura contra valores inválidos.
     */
    fun calculateStepProgress(steps: Int, goal: Int): StepGoalProgress {
        val safeSteps = steps.coerceAtLeast(0)
        val safeGoal = goal.coerceAtLeast(1)
        val rawFraction = safeSteps.toFloat() / safeGoal.toFloat()
        val clampedFraction = rawFraction.coerceIn(0f, 1f)
        val percentage = (rawFraction * 100f).roundToInt().coerceAtLeast(0)
        val remaining = (safeGoal - safeSteps).coerceAtLeast(0)
        return StepGoalProgress(
            steps = safeSteps,
            goal = safeGoal,
            fraction = clampedFraction,
            percentage = percentage,
            remainingSteps = remaining,
            isGoalReached = safeSteps >= safeGoal,
        )
    }

    /**
     * Converte a leitura cumulativa do sensor nativo TYPE_STEP_COUNTER em passos do dia atual,
     * tratando virada de dia e reinicialização do aparelho no meio do dia.
     */
    fun computeDailyStepsFromSensor(
        todayIso: String,
        currentSensorTotal: Long,
        previous: DailyStepStorageSnapshot,
    ): StepCounterUpdateResult {
        val safeSensor = currentSensorTotal.coerceAtLeast(0L)

        // Novo dia ou primeiro uso: ancora a linha de base no valor atual do sensor
        if (previous.dateIso != todayIso || previous.baselineSensorSteps == null) {
            return StepCounterUpdateResult(
                todaySteps = 0,
                updatedSnapshot = DailyStepStorageSnapshot(
                    dateIso = todayIso,
                    baselineSensorSteps = safeSensor,
                    accumulatedBeforeReboot = 0,
                    savedTodaySteps = 0,
                ),
            )
        }

        // Reinicialização do celular no mesmo dia: sensor voltou abaixo do baseline
        if (safeSensor < previous.baselineSensorSteps) {
            val carriedOver = previous.savedTodaySteps.coerceAtLeast(previous.accumulatedBeforeReboot)
            val todayTotal = (carriedOver + safeSensor.toInt()).coerceAtLeast(0)
            return StepCounterUpdateResult(
                todaySteps = todayTotal,
                updatedSnapshot = DailyStepStorageSnapshot(
                    dateIso = todayIso,
                    baselineSensorSteps = 0L,
                    accumulatedBeforeReboot = carriedOver,
                    savedTodaySteps = todayTotal,
                ),
            )
        }

        val deltaSinceBaseline = (safeSensor - previous.baselineSensorSteps).toInt().coerceAtLeast(0)
        val todayTotal = (previous.accumulatedBeforeReboot + deltaSinceBaseline).coerceAtLeast(0)
        return StepCounterUpdateResult(
            todaySteps = todayTotal,
            updatedSnapshot = previous.copy(
                dateIso = todayIso,
                savedTodaySteps = todayTotal,
            ),
        )
    }
}
