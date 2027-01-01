package com.biofit.health.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biofit.health.R
import com.biofit.health.data.DietCalculator
import com.biofit.health.data.DietGoals
import com.biofit.health.data.RecipeIngredientDraft
import com.biofit.health.data.RecipeWithSummary
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing

@Composable
fun DietGoalsDialog(
    currentGoals: DietGoals,
    onDismiss: () -> Unit,
    onSave: (DietGoals) -> Unit,
) {
    var kcalText by remember { mutableStateOf(if (currentGoals.kcal > 0) DietCalculator.formatDecimal(currentGoals.kcal) else "") }
    var proteinText by remember { mutableStateOf(if (currentGoals.protein > 0) DietCalculator.formatDecimal(currentGoals.protein) else "") }
    var carbsText by remember { mutableStateOf(if (currentGoals.carbs > 0) DietCalculator.formatDecimal(currentGoals.carbs) else "") }
    var fatText by remember { mutableStateOf(if (currentGoals.fat > 0) DietCalculator.formatDecimal(currentGoals.fat) else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Metas diárias manuais", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Digite suas próprias metas ou as definidas pelo seu nutricionista. O Biofit-Health não calcula nem prescreve dietas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                BiofitTextField(
                    value = kcalText,
                    onValueChange = { kcalText = filterDecimalInput(it) },
                    label = "Energia (kcal / dia)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                BiofitTextField(
                    value = proteinText,
                    onValueChange = { proteinText = filterDecimalInput(it) },
                    label = "Proteína (g / dia)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                BiofitTextField(
                    value = carbsText,
                    onValueChange = { carbsText = filterDecimalInput(it) },
                    label = "Carboidrato (g / dia)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                BiofitTextField(
                    value = fatText,
                    onValueChange = { fatText = filterDecimalInput(it) },
                    label = "Gordura (g / dia)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar metas",
                onClick = {
                    onSave(
                        DietGoals(
                            kcal = parseDecimal(kcalText) ?: 0.0,
                            protein = parseDecimal(proteinText) ?: 0.0,
                            carbs = parseDecimal(carbsText) ?: 0.0,
                            fat = parseDecimal(fatText) ?: 0.0,
                        )
                    )
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun FoodFormDialog(
    title: String,
    initialFood: FoodEntity? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        category: String,
        servingDescription: String,
        servingGrams: Double,
        kcalPer100g: Double,
        proteinPer100g: Double,
        carbsPer100g: Double,
        fatPer100g: Double,
    ) -> Unit,
) {
    var name by remember { mutableStateOf(initialFood?.name.orEmpty()) }
    var category by remember { mutableStateOf(initialFood?.category ?: "Alimentos próprios") }
    var inputByServing by remember { mutableStateOf(false) }
    var servingDesc by remember { mutableStateOf(initialFood?.servingDescription ?: "100 g") }
    var servingGramsText by remember {
        mutableStateOf(
            DietCalculator.formatDecimal(initialFood?.servingGrams ?: 100.0)
        )
    }
    var kcalText by remember {
        mutableStateOf(initialFood?.let { DietCalculator.formatDecimal(it.kcalPer100g) }.orEmpty())
    }
    var proteinText by remember {
        mutableStateOf(initialFood?.let { DietCalculator.formatDecimal(it.proteinPer100g) }.orEmpty())
    }
    var carbsText by remember {
        mutableStateOf(initialFood?.let { DietCalculator.formatDecimal(it.carbsPer100g) }.orEmpty())
    }
    var fatText by remember {
        mutableStateOf(initialFood?.let { DietCalculator.formatDecimal(it.fatPer100g) }.orEmpty())
    }

    val servingGrams = (parseDecimal(servingGramsText) ?: 100.0).coerceAtLeast(1.0)
    val canSubmit = name.isNotBlank() && (parseDecimal(kcalText) ?: -1.0) >= 0.0 && kcalText.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Nome do alimento *",
                )
                BiofitTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = "Categoria",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTabPill(
                        label = "Por 100 g",
                        selected = !inputByServing,
                        onClick = { inputByServing = false },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTabPill(
                        label = "Por porção",
                        selected = inputByServing,
                        onClick = { inputByServing = true },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (inputByServing) {
                    Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                        BiofitTextField(
                            value = servingDesc,
                            onValueChange = { servingDesc = it },
                            label = "Descrição (ex.: 1 scoop)",
                            modifier = Modifier.weight(1.2f),
                        )
                        BiofitTextField(
                            value = servingGramsText,
                            onValueChange = { servingGramsText = filterDecimalInput(it) },
                            label = "Peso (g)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                }

                val suffix = if (inputByServing) "na porção" else "em 100 g"
                BiofitTextField(
                    value = kcalText,
                    onValueChange = { kcalText = filterDecimalInput(it) },
                    label = "Energia (kcal $suffix) *",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    BiofitTextField(
                        value = proteinText,
                        onValueChange = { proteinText = filterDecimalInput(it) },
                        label = "Prot. (g)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = carbsText,
                        onValueChange = { carbsText = filterDecimalInput(it) },
                        label = "Carb. (g)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = fatText,
                        onValueChange = { fatText = filterDecimalInput(it) },
                        label = "Gord. (g)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = canSubmit,
                onClick = {
                    val rawKcal = parseDecimal(kcalText) ?: 0.0
                    val rawP = parseDecimal(proteinText) ?: 0.0
                    val rawC = parseDecimal(carbsText) ?: 0.0
                    val rawF = parseDecimal(fatText) ?: 0.0
                    if (inputByServing) {
                        onConfirm(
                            name.trim(),
                            category.trim(),
                            servingDesc.trim().ifBlank { "${DietCalculator.formatDecimal(servingGrams)} g" },
                            servingGrams,
                            DietCalculator.normalizePer100g(rawKcal, servingGrams),
                            DietCalculator.normalizePer100g(rawP, servingGrams),
                            DietCalculator.normalizePer100g(rawC, servingGrams),
                            DietCalculator.normalizePer100g(rawF, servingGrams),
                        )
                    } else {
                        onConfirm(
                            name.trim(),
                            category.trim(),
                            "100 g",
                            100.0,
                            rawKcal,
                            rawP,
                            rawC,
                            rawF,
                        )
                    }
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun RecipeEditorDialog(
    title: String,
    allFoods: List<FoodEntity>,
    initialRecipe: RecipeWithSummary? = null,
    onDismiss: () -> Unit,
    onConfirm: (name: String, notes: String, servings: Double, ingredients: List<RecipeIngredientDraft>) -> Unit,
) {
    var name by remember { mutableStateOf(initialRecipe?.recipe?.name.orEmpty()) }
    var notes by remember { mutableStateOf(initialRecipe?.recipe?.notes.orEmpty()) }
    var servingsText by remember {
        mutableStateOf(
            DietCalculator.formatDecimal(initialRecipe?.recipe?.servings ?: 1.0)
        )
    }
    val ingredients = remember {
        mutableStateListOf<RecipeIngredientDraft>().apply {
            initialRecipe?.ingredients?.forEach { ing ->
                add(
                    RecipeIngredientDraft(
                        foodId = ing.foodId,
                        foodName = ing.foodNameSnapshot,
                        quantityGrams = ing.quantityGrams,
                        kcalPer100g = ing.kcalPer100gSnapshot,
                        proteinPer100g = ing.proteinPer100gSnapshot,
                        carbsPer100g = ing.carbsPer100gSnapshot,
                        fatPer100g = ing.fatPer100gSnapshot,
                    )
                )
            }
        }
    }

    var showIngredientPicker by remember { mutableStateOf(false) }

    val servings = (parseDecimal(servingsText) ?: 1.0).coerceAtLeast(0.5)
    val summary = DietCalculator.calculateRecipeTotals(ingredients, servings)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = "Nome da receita *",
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                        BiofitTextField(
                            value = servingsText,
                            onValueChange = { servingsText = filterDecimalInput(it) },
                            label = "Rendimento (porções)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    BiofitTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "Modo de preparo / observações (opcional)",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 3,
                    )

                    // Resumo calculado automaticamente
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                            Text(
                                text = "Por porção: ${DietCalculator.formatKcal(summary.perServing.kcal)} • " +
                                    "P ${DietCalculator.formatDecimal(summary.perServing.protein)}g • " +
                                    "C ${DietCalculator.formatDecimal(summary.perServing.carbs)}g • " +
                                    "G ${DietCalculator.formatDecimal(summary.perServing.fat)}g",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Receita inteira (${DietCalculator.formatDecimal(summary.totalGrams)} g): " +
                                    "${DietCalculator.formatKcal(summary.total.kcal)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    BiofitSecondaryButton(
                        text = "Adicionar ingrediente (TACO / próprios)",
                        onClick = { showIngredientPicker = true },
                        leadingIconRes = R.drawable.ic_add,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (ingredients.isEmpty()) {
                        Text(
                            text = "Nenhum ingrediente adicionado ainda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = BiofitSpacing.xs),
                        )
                    } else {
                        ingredients.forEachIndexed { idx, ing ->
                            val m = DietCalculator.calculateFoodMacros(
                                ing.kcalPer100g,
                                ing.proteinPer100g,
                                ing.carbsPer100g,
                                ing.fatPer100g,
                                ing.quantityGrams,
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = BiofitSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ing.foodName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${DietCalculator.formatDecimal(ing.quantityGrams)} g • ${DietCalculator.formatKcal(m.kcal)} • " +
                                                "P ${DietCalculator.formatDecimal(m.protein)}g C ${DietCalculator.formatDecimal(m.carbs)}g G ${DietCalculator.formatDecimal(m.fat)}g",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { ingredients.removeAt(idx) },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_close),
                                            contentDescription = "Remover ingrediente",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = BiofitSpacing.xs),
                    color = MaterialTheme.colorScheme.outline,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "Cancelar",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    BiofitPrimaryButton(
                        text = "Salvar receita",
                        enabled = name.isNotBlank() && ingredients.isNotEmpty(),
                        onClick = { onConfirm(name.trim(), notes.trim(), servings, ingredients.toList()) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showIngredientPicker) {
        FoodPickerWithGramsDialog(
            foods = allFoods,
            onDismiss = { showIngredientPicker = false },
            onSelect = { food, grams ->
                showIngredientPicker = false
                ingredients.add(
                    RecipeIngredientDraft(
                        foodId = food.id,
                        foodName = food.name,
                        quantityGrams = grams,
                        kcalPer100g = food.kcalPer100g,
                        proteinPer100g = food.proteinPer100g,
                        carbsPer100g = food.carbsPer100g,
                        fatPer100g = food.fatPer100g,
                    )
                )
            },
        )
    }
}

@Composable
private fun FoodPickerWithGramsDialog(
    foods: List<FoodEntity>,
    onDismiss: () -> Unit,
    onSelect: (FoodEntity, Double) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedFood by remember { mutableStateOf<FoodEntity?>(null) }
    var gramsText by remember { mutableStateOf("100") }

    val filtered = remember(foods, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) foods.take(80)
        else foods.filter {
            it.name.lowercase().contains(q) || it.category.lowercase().contains(q)
        }.take(80)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                Text(
                    text = "Escolher ingrediente",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                if (selectedFood != null) {
                    val food = selectedFood!!
                    val grams = (parseDecimal(gramsText) ?: 0.0).coerceAtLeast(0.0)
                    val preview = DietCalculator.calculateFoodMacros(food, grams)
                    Text(
                        text = food.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    BiofitTextField(
                        value = gramsText,
                        onValueChange = { gramsText = filterDecimalInput(it) },
                        label = "Quantidade em gramas (g)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Text(
                        text = "${DietCalculator.formatKcal(preview.kcal)} • P ${DietCalculator.formatDecimal(preview.protein)}g • C ${DietCalculator.formatDecimal(preview.carbs)}g • G ${DietCalculator.formatDecimal(preview.fat)}g",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                        BiofitSecondaryButton(
                            text = "Trocar",
                            onClick = { selectedFood = null },
                            modifier = Modifier.weight(1f),
                        )
                        BiofitPrimaryButton(
                            text = "Adicionar",
                            enabled = grams > 0.0,
                            onClick = { onSelect(food, grams) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    BiofitTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Buscar na TACO ou alimentos próprios...",
                        leadingIconRes = R.drawable.ic_search,
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    ) {
                        items(filtered, key = { it.id }) { food ->
                            Surface(
                                onClick = {
                                    selectedFood = food
                                    gramsText = DietCalculator.formatDecimal(food.servingGrams)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = food.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${DietCalculator.formatKcal(food.kcalPer100g)} / 100g • " +
                                            "P ${DietCalculator.formatDecimal(food.proteinPer100g)}g C ${DietCalculator.formatDecimal(food.carbsPer100g)}g G ${DietCalculator.formatDecimal(food.fatPer100g)}g",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        BiofitTextButton(text = "Fechar", onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
fun AddMealItemDialog(
    dayOfWeek: Int,
    foods: List<FoodEntity>,
    recipes: List<RecipeWithSummary>,
    preselectedFood: FoodEntity? = null,
    preselectedRecipe: RecipeWithSummary? = null,
    onDismiss: () -> Unit,
    onAddFood: (mealSlot: String, food: FoodEntity, grams: Double, notes: String) -> Unit,
    onAddRecipe: (mealSlot: String, recipe: RecipeWithSummary, portions: Double, notes: String) -> Unit,
) {
    // 0 = Alimento, 1 = Receita
    var mode by remember { mutableIntStateOf(if (preselectedRecipe != null) 1 else 0) }
    var mealSlot by remember { mutableStateOf("Almoço") }
    var query by remember { mutableStateOf("") }
    var selectedFood by remember { mutableStateOf(preselectedFood) }
    var selectedRecipe by remember { mutableStateOf(preselectedRecipe) }
    var quantityText by remember {
        mutableStateOf(
            when {
                preselectedRecipe != null -> "1"
                preselectedFood != null -> DietCalculator.formatDecimal(preselectedFood.servingGrams)
                else -> "100"
            }
        )
    }
    var notes by remember { mutableStateOf("") }

    val filteredFoods = remember(foods, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) foods.take(60)
        else foods.filter {
            it.name.lowercase().contains(q) || it.category.lowercase().contains(q)
        }.take(60)
    }

    val qty = (parseDecimal(quantityText) ?: 0.0).coerceAtLeast(0.0)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                Text(
                    text = "Adicionar em ${DietCalculator.dayNameFullPt(dayOfWeek)}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                // Escolha da refeição (chips + campo livre)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    DietCalculator.DEFAULT_MEAL_SLOTS.forEach { slot ->
                        FilterChip(
                            selected = mealSlot.equals(slot, ignoreCase = true),
                            onClick = { mealSlot = slot },
                            label = { Text(slot) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                BiofitTextField(
                    value = mealSlot,
                    onValueChange = { mealSlot = it },
                    label = "Nome da refeição",
                )

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                if (selectedFood == null && selectedRecipe == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    ) {
                        BiofitTabPill(
                            label = "Alimentos (TACO)",
                            selected = mode == 0,
                            onClick = { mode = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        BiofitTabPill(
                            label = "Receitas (${recipes.size})",
                            selected = mode == 1,
                            onClick = { mode = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                    if (mode == 0) {
                        BiofitTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "Buscar alimento na TACO ou próprios...",
                            leadingIconRes = R.drawable.ic_search,
                        )
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            items(filteredFoods, key = { it.id }) { food ->
                                Surface(
                                    onClick = {
                                        selectedFood = food
                                        quantityText = DietCalculator.formatDecimal(food.servingGrams)
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = food.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${food.category} • ${DietCalculator.formatKcal(food.kcalPer100g)} / 100g • " +
                                                "P ${DietCalculator.formatDecimal(food.proteinPer100g)}g C ${DietCalculator.formatDecimal(food.carbsPer100g)}g G ${DietCalculator.formatDecimal(food.fatPer100g)}g",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        if (recipes.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Nenhuma receita cadastrada ainda. Crie receitas na aba \"Receitas\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                            ) {
                                items(recipes, key = { it.recipe.id }) { rec ->
                                    Surface(
                                        onClick = {
                                            selectedRecipe = rec
                                            quantityText = "1"
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = rec.recipe.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "1 porção: ${DietCalculator.formatKcal(rec.summary.perServing.kcal)} • " +
                                                    "P ${DietCalculator.formatDecimal(rec.summary.perServing.protein)}g C ${DietCalculator.formatDecimal(rec.summary.perServing.carbs)}g G ${DietCalculator.formatDecimal(rec.summary.perServing.fat)}g",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = BiofitSpacing.xs),
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        BiofitTextButton(text = "Fechar", onClick = onDismiss)
                    }
                } else {
                    val itemTitle = selectedFood?.name ?: selectedRecipe?.recipe?.name.orEmpty()
                    val preview = when {
                        selectedFood != null -> DietCalculator.calculateFoodMacros(selectedFood!!, qty)
                        selectedRecipe != null -> DietCalculator.calculateRecipePortionMacros(selectedRecipe!!.summary.perServing, qty)
                        else -> com.biofit.health.data.MacroTotals.ZERO
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                                Text(
                                    text = itemTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${DietCalculator.formatKcal(preview.kcal)} • " +
                                        "P ${DietCalculator.formatDecimal(preview.protein)}g • " +
                                        "C ${DietCalculator.formatDecimal(preview.carbs)}g • " +
                                        "G ${DietCalculator.formatDecimal(preview.fat)}g",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }

                        BiofitTextField(
                            value = quantityText,
                            onValueChange = { quantityText = filterDecimalInput(it) },
                            label = if (selectedRecipe != null) "Quantidade (porções)" else "Quantidade (gramas)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )

                        // Atalhos rápidos de quantidade
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            val presets = if (selectedRecipe != null) {
                                listOf("0.5" to "0,5x", "1" to "1 porção", "1.5" to "1,5x", "2" to "2 porções")
                            } else {
                                listOf("50" to "50g", "100" to "100g", "150" to "150g", "200" to "200g", "250" to "250g")
                            }
                            presets.forEach { (raw, label) ->
                                FilterChip(
                                    selected = quantityText.replace(',', '.') == raw,
                                    onClick = { quantityText = raw },
                                    label = { Text(label) },
                                )
                            }
                        }

                        BiofitTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "Observação (opcional)",
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    ) {
                        BiofitSecondaryButton(
                            text = "Trocar",
                            onClick = {
                                selectedFood = null
                                selectedRecipe = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        BiofitPrimaryButton(
                            text = "Adicionar",
                            enabled = qty > 0.0 && mealSlot.isNotBlank(),
                            onClick = {
                                selectedFood?.let { onAddFood(mealSlot, it, qty, notes) }
                                selectedRecipe?.let { onAddRecipe(mealSlot, it, qty, notes) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditMealEntryDialog(
    entry: MealPlanEntryEntity,
    onDismiss: () -> Unit,
    onConfirm: (mealSlot: String, quantity: Double, notes: String) -> Unit,
) {
    var mealSlot by remember { mutableStateOf(entry.mealSlotName) }
    var quantityText by remember { mutableStateOf(DietCalculator.formatDecimal(entry.quantityValue)) }
    var notes by remember { mutableStateOf(entry.notes) }
    val qty = (parseDecimal(quantityText) ?: 0.0).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.itemNameSnapshot, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitTextField(
                    value = mealSlot,
                    onValueChange = { mealSlot = it },
                    label = "Refeição",
                )
                BiofitTextField(
                    value = quantityText,
                    onValueChange = { quantityText = filterDecimalInput(it) },
                    label = if (entry.isRecipe) "Porções" else "Gramas (g)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Observação",
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = qty > 0.0 && mealSlot.isNotBlank(),
                onClick = { onConfirm(mealSlot.trim(), qty, notes.trim()) },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun CopyDayDialog(
    sourceDayOfWeek: Int,
    onDismiss: () -> Unit,
    onCopy: (targetDayOfWeek: Int, replaceTarget: Boolean) -> Unit,
) {
    val otherDays = remember(sourceDayOfWeek) {
        DietCalculator.WEEK_DAYS_PT.filter { it.first != sourceDayOfWeek }
    }
    var selectedTargetDay by remember { mutableIntStateOf(otherDays.first().first) }
    var replaceTarget by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copiar ${DietCalculator.dayNameFullPt(sourceDayOfWeek)}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Escolha o dia de destino. Os itens copiados chegam desmarcados para o novo dia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    otherDays.forEach { (dayNum, shortLabel) ->
                        FilterChip(
                            selected = selectedTargetDay == dayNum,
                            onClick = { selectedTargetDay = dayNum },
                            label = { Text(shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTabPill(
                        label = "Substituir dia",
                        selected = replaceTarget,
                        onClick = { replaceTarget = true },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTabPill(
                        label = "Somar ao dia",
                        selected = !replaceTarget,
                        onClick = { replaceTarget = false },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Copiar",
                onClick = { onCopy(selectedTargetDay, replaceTarget) },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

private fun filterDecimalInput(raw: String): String =
    raw.filter { c -> c.isDigit() || c == '.' || c == ',' }

private fun parseDecimal(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()
