package com.biofit.health.data

import com.biofit.health.data.entity.MealPlanEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class DietCalculatorTest {

    @Test
    fun `calcula macros proporcionais por gramas corretamente`() {
        // Arroz tipo 1 cozido (TACO): 128 kcal, 2.5g P, 28.1g C, 0.2g G por 100 g
        val result150g = DietCalculator.calculateFoodMacros(
            kcalPer100g = 128.0,
            proteinPer100g = 2.5,
            carbsPer100g = 28.1,
            fatPer100g = 0.2,
            grams = 150.0,
        )

        assertEquals(192.0, result150g.kcal, 0.05)
        assertEquals(3.8, result150g.protein, 0.05)
        assertEquals(42.2, result150g.carbs, 0.05)
        assertEquals(0.3, result150g.fat, 0.05)
    }

    @Test
    fun `quantidade zero ou negativa retorna macros zerados`() {
        val resultZero = DietCalculator.calculateFoodMacros(200.0, 20.0, 10.0, 5.0, 0.0)
        val resultNeg = DietCalculator.calculateFoodMacros(200.0, 20.0, 10.0, 5.0, -50.0)

        assertEquals(MacroTotals.ZERO, resultZero)
        assertEquals(MacroTotals.ZERO, resultNeg)
    }

    @Test
    fun `normaliza valores de porcao personalizada para base de 100g`() {
        // Whey: 30 g de porção com 120 kcal e 24 g proteína -> 400 kcal e 80 g P por 100 g
        assertEquals(400.0, DietCalculator.normalizePer100g(120.0, 30.0), 0.01)
        assertEquals(80.0, DietCalculator.normalizePer100g(24.0, 30.0), 0.01)
        assertEquals(0.0, DietCalculator.normalizePer100g(100.0, 0.0), 0.01)
    }

    @Test
    fun `soma ingredientes da receita e divide corretamente pelo rendimento em porcoes`() {
        val ingredients = listOf(
            // 200 g de frango grelhado (159 kcal, 32g P, 0g C, 2.5g G por 100 g)
            RecipeIngredientDraft(
                foodId = 1L,
                foodName = "Peito de frango grelhado",
                quantityGrams = 200.0,
                kcalPer100g = 159.0,
                proteinPer100g = 32.0,
                carbsPer100g = 0.0,
                fatPer100g = 2.5,
            ),
            // 100 g de arroz cozido (128 kcal, 2.5g P, 28.1g C, 0.2g G por 100 g)
            RecipeIngredientDraft(
                foodId = 2L,
                foodName = "Arroz cozido",
                quantityGrams = 100.0,
                kcalPer100g = 128.0,
                proteinPer100g = 2.5,
                carbsPer100g = 28.1,
                fatPer100g = 0.2,
            ),
        )

        val summary = DietCalculator.calculateRecipeTotals(ingredients, servings = 2.0)

        // Total: 318 + 128 = 446 kcal | P: 64 + 2.5 = 66.5g | C: 28.1g | G: 5.0 + 0.2 = 5.2g
        assertEquals(300.0, summary.totalGrams, 0.05)
        assertEquals(446.0, summary.total.kcal, 0.05)
        assertEquals(66.5, summary.total.protein, 0.05)
        assertEquals(28.1, summary.total.carbs, 0.05)
        assertEquals(5.2, summary.total.fat, 0.05)

        // Por porção (÷ 2): 223 kcal | P: 33.3g | C: 14.1g | G: 2.6g
        assertEquals(223.0, summary.perServing.kcal, 0.05)
        assertEquals(33.3, summary.perServing.protein, 0.05)
        assertEquals(14.1, summary.perServing.carbs, 0.05)
        assertEquals(2.6, summary.perServing.fat, 0.05)

        // 1,5 porção consumida
        val portion15 = DietCalculator.calculateRecipePortionMacros(summary.perServing, 1.5)
        assertEquals(334.5, portion15.kcal, 0.1)
    }

    @Test
    fun `resume dia separando total planejado e total efetivamente consumido`() {
        val entries = listOf(
            MealPlanEntryEntity(
                id = 1,
                dayOfWeek = 1,
                mealSlotName = "Café da manhã",
                itemNameSnapshot = "Ovos mexidos",
                quantityValue = 150.0,
                unitLabel = "g",
                kcalTotal = 220.0,
                proteinTotal = 18.0,
                carbsTotal = 2.0,
                fatTotal = 15.0,
                isConsumed = true,
            ),
            MealPlanEntryEntity(
                id = 2,
                dayOfWeek = 1,
                mealSlotName = "Almoço",
                itemNameSnapshot = "Arroz e frango",
                quantityValue = 1.0,
                unitLabel = "porção",
                kcalTotal = 450.0,
                proteinTotal = 42.0,
                carbsTotal = 55.0,
                fatTotal = 6.0,
                isConsumed = true,
            ),
            MealPlanEntryEntity(
                id = 3,
                dayOfWeek = 1,
                mealSlotName = "Jantar",
                itemNameSnapshot = "Salmão com batata",
                quantityValue = 250.0,
                unitLabel = "g",
                kcalTotal = 520.0,
                proteinTotal = 35.0,
                carbsTotal = 40.0,
                fatTotal = 22.0,
                isConsumed = false,
            ),
        )

        val day = DietCalculator.summarizeDay(entries)

        assertEquals(3, day.totalCount)
        assertEquals(2, day.consumedCount)
        // Planejado: 220 + 450 + 520 = 1190 kcal
        assertEquals(1190.0, day.planned.kcal, 0.05)
        assertEquals(95.0, day.planned.protein, 0.05)
        assertEquals(97.0, day.planned.carbs, 0.05)
        assertEquals(43.0, day.planned.fat, 0.05)

        // Consumido: 220 + 450 = 670 kcal
        assertEquals(670.0, day.consumed.kcal, 0.05)
        assertEquals(60.0, day.consumed.protein, 0.05)
        assertEquals(57.0, day.consumed.carbs, 0.05)
        assertEquals(21.0, day.consumed.fat, 0.05)
    }

    @Test
    fun `progresso em relacao a meta limita entre 0 e 1`() {
        assertEquals(0f, DietCalculator.progressFraction(100.0, 0.0), 0.001f)
        assertEquals(0.5f, DietCalculator.progressFraction(1000.0, 2000.0), 0.001f)
        assertEquals(1f, DietCalculator.progressFraction(2500.0, 2000.0), 0.001f)
    }
}
