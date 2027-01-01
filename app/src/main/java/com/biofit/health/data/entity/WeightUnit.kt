package com.biofit.health.data.entity

import java.util.Locale
import kotlin.math.roundToInt

enum class WeightUnit(val symbol: String) {
    KG("kg"),
    LB("lb"),
    ;

    fun fromKg(kg: Double): Double = when (this) {
        KG -> kg
        LB -> kg * KG_TO_LB
    }

    fun toKg(displayValue: Double): Double = when (this) {
        KG -> displayValue
        LB -> displayValue / KG_TO_LB
    }

    fun formatValue(kg: Double): String {
        val converted = fromKg(kg)
        val rounded = (converted * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale("pt", "BR"), "%.1f", rounded)
        }
    }

    fun formatWithUnit(kg: Double): String = "${formatValue(kg)} $symbol"

    fun formatForInput(kg: Double?): String {
        if (kg == null) return ""
        val converted = fromKg(kg)
        val rounded = (converted * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    companion object {
        private const val KG_TO_LB = 2.20462262185

        fun fromName(raw: String?): WeightUnit {
            return entries.firstOrNull { it.name == raw } ?: KG
        }
    }
}
