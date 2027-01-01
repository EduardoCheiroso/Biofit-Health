package com.biofit.health.data

import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyMeasurementCalculatorTest {

    @Test
    fun calculateBuiltInMetric_computesLatestAndDeltasFromPreviousAndFirst() {
        val entries = listOf(
            BodyMeasurementEntity(id = 1L, dateIso = "2026-01-10", recordedAt = 100L, weightKg = 80.0, bodyFatPercent = 20.0, waistCm = 90.0),
            BodyMeasurementEntity(id = 2L, dateIso = "2026-02-10", recordedAt = 200L, weightKg = 78.5, bodyFatPercent = 18.5, waistCm = 88.0),
            BodyMeasurementEntity(id = 3L, dateIso = "2026-03-10", recordedAt = 300L, weightKg = 77.0, bodyFatPercent = 17.0, waistCm = 86.0),
        )

        val weightSummary = BodyMeasurementCalculator.calculateBuiltInMetric(entries, BodyMetricKey.WEIGHT, WeightUnit.KG)
        assertEquals(3, weightSummary.points.size)
        assertEquals(77.0, weightSummary.latestValue ?: 0.0, 0.01)
        assertEquals("2026-03-10", weightSummary.latestDateIso)
        assertEquals(-1.5, weightSummary.deltaFromPrevious ?: 0.0, 0.01)
        assertEquals(-3.0, weightSummary.deltaFromFirst ?: 0.0, 0.01)

        // Massa magra estimada automaticamente quando não informada diretamente: 77 * (1 - 0.17) = 63.91 kg
        val leanSummary = BodyMeasurementCalculator.calculateBuiltInMetric(entries, BodyMetricKey.LEAN_MASS, WeightUnit.KG)
        assertEquals(63.91, leanSummary.latestValue ?: 0.0, 0.05)

        // Conversão para libras
        val weightLb = BodyMeasurementCalculator.calculateBuiltInMetric(entries, BodyMetricKey.WEIGHT, WeightUnit.LB)
        assertEquals("lb", weightLb.unitLabel)
        assertTrue((weightLb.latestValue ?: 0.0) > 160.0)
    }

    @Test
    fun calculateBilateralAsymmetries_detectsNotableAndSymmetricPairs() {
        val entries = listOf(
            BodyMeasurementEntity(
                id = 10L,
                dateIso = "2026-06-01",
                recordedAt = 1000L,
                leftArmCm = 34.0,
                rightArmCm = 36.0, // 2.0 cm -> notável (>= 1.5 cm)
                leftThighCm = 56.0,
                rightThighCm = 56.0, // simétrico
                leftCalfCm = 38.0,
                rightCalfCm = 38.4, // 0.4 cm (~1%) -> não notável
            )
        )

        val asymmetries = BodyMeasurementCalculator.calculateBilateralAsymmetries(entries)
        assertEquals(3, asymmetries.size)

        val arm = asymmetries.first { it.bodyPartLabel == "Braço" }
        assertEquals(AsymmetrySide.RIGHT, arm.largerSide)
        assertEquals(2.0, arm.diffCm, 0.01)
        assertTrue(arm.isNotable)

        val thigh = asymmetries.first { it.bodyPartLabel == "Coxa" }
        assertEquals(AsymmetrySide.SYMMETRIC, thigh.largerSide)
        assertFalse(thigh.isNotable)

        val calf = asymmetries.first { it.bodyPartLabel == "Panturrilha" }
        assertEquals(AsymmetrySide.RIGHT, calf.largerSide)
        assertFalse(calf.isNotable)
    }

    @Test
    fun calculateCustomMetric_computesSummaryForSelectedCustomMetricOnly() {
        val metric = CustomBodyMetricEntity(id = 7L, name = "Dobra tricipital", unit = "mm")
        val values = listOf(
            CustomBodyMetricValueEntity(id = 1L, metricId = 7L, dateIso = "2026-01-05", recordedAt = 10L, value = 16.0),
            CustomBodyMetricValueEntity(id = 2L, metricId = 7L, dateIso = "2026-02-05", recordedAt = 20L, value = 13.5),
            CustomBodyMetricValueEntity(id = 3L, metricId = 99L, dateIso = "2026-02-05", recordedAt = 30L, value = 180.0),
        )

        val summary = BodyMeasurementCalculator.calculateCustomMetric(metric, values)
        assertEquals("Dobra tricipital", summary.title)
        assertEquals("mm", summary.unitLabel)
        assertEquals(2, summary.points.size)
        assertNotNull(summary.deltaFromPrevious)
        assertEquals(-2.5, summary.deltaFromPrevious ?: 0.0, 0.01)
    }
}
