package com.biofit.health.data

import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.RecipeEntity
import com.biofit.health.data.entity.RecipeIngredientEntity
import kotlin.math.round

data class MacroTotals(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
) {
    operator fun plus(other: MacroTotals): MacroTotals = MacroTotals(
        kcal = round1(kcal + other.kcal),
        protein = round1(protein + other.protein),
        carbs = round1(carbs + other.carbs),
        fat = round1(fat + other.fat),
    )

    companion object {
        val ZERO = MacroTotals(0.0, 0.0, 0.0, 0.0)
    }
}

data class DietGoals(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
) {
    val hasAnyGoal: Boolean
        get() = kcal > 0.0 || protein > 0.0 || carbs > 0.0 || fat > 0.0
}

data class RecipeIngredientDraft(
    val foodId: Long?,
    val foodName: String,
    val quantityGrams: Double,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
)

data class RecipeMacroSummary(
    val total: MacroTotals,
    val perServing: MacroTotals,
    val totalGrams: Double,
)

data class RecipeWithSummary(
    val recipe: RecipeEntity,
    val ingredients: List<RecipeIngredientEntity>,
    val summary: RecipeMacroSummary,
)

data class DayDietSummary(
    val planned: MacroTotals,
    val consumed: MacroTotals,
    val consumedCount: Int,
    val totalCount: Int,
)

object DietCalculator {

    val DEFAULT_MEAL_SLOTS = listOf(
        "Café da manhã",
        "Lanche da manhã",
        "Almoço",
        "Lanche da tarde",
        "Jantar",
        "Ceia",
    )

    val WEEK_DAYS_PT = listOf(
        1 to "Seg",
        2 to "Ter",
        3 to "Qua",
        4 to "Qui",
        5 to "Sex",
        6 to "Sáb",
        7 to "Dom",
    )

    fun dayNameFullPt(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Segunda-feira"
        2 -> "Terça-feira"
        3 -> "Quarta-feira"
        4 -> "Quinta-feira"
        5 -> "Sexta-feira"
        6 -> "Sábado"
        7 -> "Domingo"
        else -> "Dia $dayOfWeek"
    }

    /**
     * Calcula energia (kcal) e macronutrientes proporcionalmente à quantidade em gramas.
     */
    fun calculateFoodMacros(
        kcalPer100g: Double,
        proteinPer100g: Double,
        carbsPer100g: Double,
        fatPer100g: Double,
        grams: Double,
    ): MacroTotals {
        val safeGrams = grams.coerceAtLeast(0.0)
        val factor = safeGrams / 100.0
        return MacroTotals(
            kcal = round1(kcalPer100g.coerceAtLeast(0.0) * factor),
            protein = round1(proteinPer100g.coerceAtLeast(0.0) * factor),
            carbs = round1(carbsPer100g.coerceAtLeast(0.0) * factor),
            fat = round1(fatPer100g.coerceAtLeast(0.0) * factor),
        )
    }

    fun calculateFoodMacros(food: FoodEntity, grams: Double): MacroTotals =
        calculateFoodMacros(
            kcalPer100g = food.kcalPer100g,
            proteinPer100g = food.proteinPer100g,
            carbsPer100g = food.carbsPer100g,
            fatPer100g = food.fatPer100g,
            grams = grams,
        )

    /**
     * Converte um valor nutricional informado para uma porção de [servingGrams] para a base padrão de 100 g.
     */
    fun normalizePer100g(valueForServing: Double, servingGrams: Double): Double {
        if (servingGrams <= 0.0 || valueForServing <= 0.0) return 0.0
        return round2((valueForServing / servingGrams) * 100.0)
    }

    /**
     * Soma os macros de todos os ingredientes de uma receita e calcula o valor por porção.
     */
    fun calculateRecipeTotals(
        ingredients: List<RecipeIngredientDraft>,
        servings: Double,
    ): RecipeMacroSummary {
        val safeServings = servings.coerceAtLeast(0.1)
        var kcal = 0.0
        var protein = 0.0
        var carbs = 0.0
        var fat = 0.0
        var totalGrams = 0.0

        ingredients.forEach { ing ->
            val factor = ing.quantityGrams.coerceAtLeast(0.0) / 100.0
            kcal += ing.kcalPer100g.coerceAtLeast(0.0) * factor
            protein += ing.proteinPer100g.coerceAtLeast(0.0) * factor
            carbs += ing.carbsPer100g.coerceAtLeast(0.0) * factor
            fat += ing.fatPer100g.coerceAtLeast(0.0) * factor
            totalGrams += ing.quantityGrams.coerceAtLeast(0.0)
        }

        val total = MacroTotals(
            kcal = round1(kcal),
            protein = round1(protein),
            carbs = round1(carbs),
            fat = round1(fat),
        )
        val perServing = MacroTotals(
            kcal = round1(kcal / safeServings),
            protein = round1(protein / safeServings),
            carbs = round1(carbs / safeServings),
            fat = round1(fat / safeServings),
        )
        return RecipeMacroSummary(
            total = total,
            perServing = perServing,
            totalGrams = round1(totalGrams),
        )
    }

    fun calculateRecipeTotalsFromEntities(
        ingredients: List<RecipeIngredientEntity>,
        servings: Double,
    ): RecipeMacroSummary = calculateRecipeTotals(
        ingredients = ingredients.map {
            RecipeIngredientDraft(
                foodId = it.foodId,
                foodName = it.foodNameSnapshot,
                quantityGrams = it.quantityGrams,
                kcalPer100g = it.kcalPer100gSnapshot,
                proteinPer100g = it.proteinPer100gSnapshot,
                carbsPer100g = it.carbsPer100gSnapshot,
                fatPer100g = it.fatPer100gSnapshot,
            )
        },
        servings = servings,
    )

    fun calculateRecipePortionMacros(perServing: MacroTotals, portions: Double): MacroTotals {
        val safePortions = portions.coerceAtLeast(0.0)
        return MacroTotals(
            kcal = round1(perServing.kcal * safePortions),
            protein = round1(perServing.protein * safePortions),
            carbs = round1(perServing.carbs * safePortions),
            fat = round1(perServing.fat * safePortions),
        )
    }

    /**
     * Resume os totais planejados e consumidos de um dia do planner semanal.
     */
    fun summarizeDay(entries: List<MealPlanEntryEntity>): DayDietSummary {
        var plannedKcal = 0.0
        var plannedP = 0.0
        var plannedC = 0.0
        var plannedF = 0.0

        var consumedKcal = 0.0
        var consumedP = 0.0
        var consumedC = 0.0
        var consumedF = 0.0
        var consumedCount = 0

        entries.forEach { e ->
            plannedKcal += e.kcalTotal
            plannedP += e.proteinTotal
            plannedC += e.carbsTotal
            plannedF += e.fatTotal
            if (e.isConsumed) {
                consumedCount++
                consumedKcal += e.kcalTotal
                consumedP += e.proteinTotal
                consumedC += e.carbsTotal
                consumedF += e.fatTotal
            }
        }

        return DayDietSummary(
            planned = MacroTotals(
                kcal = round1(plannedKcal),
                protein = round1(plannedP),
                carbs = round1(plannedC),
                fat = round1(plannedF),
            ),
            consumed = MacroTotals(
                kcal = round1(consumedKcal),
                protein = round1(consumedP),
                carbs = round1(consumedC),
                fat = round1(consumedF),
            ),
            consumedCount = consumedCount,
            totalCount = entries.size,
        )
    }

    fun progressFraction(current: Double, goal: Double): Float {
        if (goal <= 0.0) return 0f
        return (current / goal).toFloat().coerceIn(0f, 1f)
    }

    fun formatDecimal(value: Double): String {
        val rounded = round1(value)
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            rounded.toString().replace('.', ',')
        }
    }

    fun formatKcal(value: Double): String = "${round(value).toInt()} kcal"
}

private fun round1(v: Double): Double = kotlin.math.floor(v * 10.0 + 0.5) / 10.0
private fun round2(v: Double): Double = kotlin.math.floor(v * 100.0 + 0.5) / 100.0
