package com.biofit.health.running

import com.biofit.health.data.DailyStepStorageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunMetricsCalculatorTest {

    @Test
    fun haversine_samePoint_returnsZero() {
        val dist = RunMetricsCalculator.haversineDistanceMeters(
            lat1 = -23.55052,
            lon1 = -46.63331,
            lat2 = -23.55052,
            lon2 = -46.63331,
        )
        assertEquals(0.0, dist, 0.001)
    }

    @Test
    fun haversine_knownLatitudeStep_matchesExpectedMeters() {
        // 0.001 grau de latitude equivale a ~111,19 metros
        val dist = RunMetricsCalculator.haversineDistanceMeters(
            lat1 = -23.5500,
            lon1 = -46.6333,
            lat2 = -23.5510,
            lon2 = -46.6333,
        )
        assertEquals(111.19, dist, 0.5)
    }

    @Test
    fun calculatePace_validRun_returnsExpectedSecondsPerKm() {
        // 5 km em 25 minutos (1500 s) = 300 s/km = 5:00 /km
        val pace = RunMetricsCalculator.calculatePaceSecondsPerKm(
            distanceMeters = 5000.0,
            durationSeconds = 1500,
        )
        assertEquals(300, pace)
        assertEquals("5:00 /km", RunMetricsCalculator.formatPace(pace))
    }

    @Test
    fun calculatePace_tooShortOrZeroDuration_returnsNull() {
        assertNull(RunMetricsCalculator.calculatePaceSecondsPerKm(10.0, 30))
        assertNull(RunMetricsCalculator.calculatePaceSecondsPerKm(1000.0, 0))
        assertEquals("--:-- /km", RunMetricsCalculator.formatPace(null))
    }

    @Test
    fun gpsFilter_rejectsPoorAccuracyAndStationaryNoise() {
        val filter = GpsTrackFilter()
        val t0 = 1_700_000_000_000L

        // Precisão ruim (50 m > 35 m) deve ser descartada
        val badAcc = filter.processPoint(
            GpsPoint(latitude = -23.5500, longitude = -46.6333, accuracyMeters = 50f, timestampMs = t0)
        )
        assertFalse(badAcc.accepted)
        assertEquals(GpsRejectReason.POOR_ACCURACY, badAcc.rejectReason)

        // Primeiro ponto válido ancora o trajeto
        val p1 = filter.processPoint(
            GpsPoint(latitude = -23.5500, longitude = -46.6333, accuracyMeters = 8f, timestampMs = t0 + 1000L)
        )
        assertTrue(p1.accepted)
        assertEquals(0.0, p1.addedDistanceMeters, 0.001)

        // Ruído parado (~1,1 m < 3 m) deve ser descartado
        val jitter = filter.processPoint(
            GpsPoint(latitude = -23.55001, longitude = -46.6333, accuracyMeters = 8f, timestampMs = t0 + 4000L)
        )
        assertFalse(jitter.accepted)
        assertEquals(GpsRejectReason.STATIONARY_NOISE, jitter.rejectReason)
        assertEquals(0.0, filter.distanceMeters, 0.001)
    }

    @Test
    fun gpsFilter_rejectsUnrealisticJump_andAcceptsValidRunPoints() {
        val filter = GpsTrackFilter()
        val t0 = 1_700_000_000_000L

        filter.processPoint(GpsPoint(-23.5500, -46.6333, 6f, t0))

        // Salto irreal de ~1,1 km em 2 segundos (~555 m/s) deve ser rejeitado
        val teleport = filter.processPoint(GpsPoint(-23.5600, -46.6333, 6f, t0 + 2000L))
        assertFalse(teleport.accepted)
        assertEquals(GpsRejectReason.UNREALISTIC_JUMP, teleport.rejectReason)
        assertEquals(0.0, filter.distanceMeters, 0.001)

        // Deslocamento realista de ~11,1 m em 4 segundos (~2,8 m/s = ritmo ~6:00/km) deve ser aceito
        val valid = filter.processPoint(GpsPoint(-23.5501, -46.6333, 6f, t0 + 4000L))
        assertTrue(valid.accepted)
        assertTrue(filter.distanceMeters in 10.5..11.8)
    }

    @Test
    fun gpsFilter_startNewSegment_preventsJumpDistanceAcrossPause() {
        val filter = GpsTrackFilter()
        val t0 = 1_700_000_000_000L

        filter.processPoint(GpsPoint(-23.5500, -46.6333, 6f, t0))
        filter.processPoint(GpsPoint(-23.5501, -46.6333, 6f, t0 + 4000L))
        val distanceBeforePause = filter.distanceMeters

        // Usuário pausa, caminha 200 m e retoma
        filter.startNewSegment()
        val resumed = filter.processPoint(GpsPoint(-23.5520, -46.6333, 6f, t0 + 120_000L))
        assertTrue(resumed.accepted)
        assertEquals(0.0, resumed.addedDistanceMeters, 0.001)
        assertEquals(distanceBeforePause, filter.distanceMeters, 0.001)
    }

    @Test
    fun calculateStepProgress_handlesPartialCompleteAndOverflow() {
        val partial = RunMetricsCalculator.calculateStepProgress(steps = 4000, goal = 8000)
        assertEquals(0.5f, partial.fraction, 0.001f)
        assertEquals(50, partial.percentage)
        assertEquals(4000, partial.remainingSteps)
        assertFalse(partial.isGoalReached)

        val reached = RunMetricsCalculator.calculateStepProgress(steps = 10000, goal = 8000)
        assertEquals(1.0f, reached.fraction, 0.001f)
        assertEquals(125, reached.percentage)
        assertEquals(0, reached.remainingSteps)
        assertTrue(reached.isGoalReached)

        val zeroGoal = RunMetricsCalculator.calculateStepProgress(steps = 0, goal = 0)
        assertEquals(1, zeroGoal.goal)
        assertEquals(0f, zeroGoal.fraction, 0.001f)
    }

    @Test
    fun computeDailySteps_handlesDayRolloverAndDeviceReboot() {
        // Primeiro uso do dia ancora em 5000
        val first = RunMetricsCalculator.computeDailyStepsFromSensor(
            todayIso = "2026-12-24",
            currentSensorTotal = 5000L,
            previous = DailyStepStorageSnapshot(null, null, 0, 0),
        )
        assertEquals(0, first.todaySteps)

        // Caminhou +1200 passos no mesmo dia
        val walked = RunMetricsCalculator.computeDailyStepsFromSensor(
            todayIso = "2026-12-24",
            currentSensorTotal = 6200L,
            previous = first.updatedSnapshot,
        )
        assertEquals(1200, walked.todaySteps)

        // Celular reiniciou no mesmo dia (sensor voltou para 300): deve preservar 1200 + 300 = 1500
        val afterReboot = RunMetricsCalculator.computeDailyStepsFromSensor(
            todayIso = "2026-12-24",
            currentSensorTotal = 300L,
            previous = walked.updatedSnapshot,
        )
        assertEquals(1500, afterReboot.todaySteps)

        // Virada de dia zera a contagem do novo dia e ancora no valor atual do sensor
        val nextDay = RunMetricsCalculator.computeDailyStepsFromSensor(
            todayIso = "2026-12-25",
            currentSensorTotal = 350L,
            previous = afterReboot.updatedSnapshot,
        )
        assertEquals(0, nextDay.todaySteps)
        assertEquals(350L, nextDay.updatedSnapshot.baselineSensorSteps)
    }
}
