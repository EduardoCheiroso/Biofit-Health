package com.biofit.health.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.DayDietSummary
import com.biofit.health.data.DietCalculator
import com.biofit.health.data.DietGoals
import com.biofit.health.data.RecipeWithSummary
import com.biofit.health.data.entity.FoodEntity
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitStatCard
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun DietScreen(
    repository: BiofitRepository,
    isSeeding: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val goals by repository.observeDietGoals().collectAsStateWithLifecycle(initialValue = DietGoals())
    val foods by repository.observeActiveFoods().collectAsStateWithLifecycle(initialValue = emptyList())
    val recipes by repository.observeRecipesWithSummary().collectAsStateWithLifecycle(initialValue = emptyList())

    // 0 = Planner, 1 = Alimentos (TACO), 2 = Receitas
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedDayOfWeek by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }

    val dayEntriesFlow = remember(selectedDayOfWeek) { repository.observeMealPlanForDay(selectedDayOfWeek) }
    val dayEntries by dayEntriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var showGoalsDialog by remember { mutableStateOf(false) }
    var showAddMealDialog by remember { mutableStateOf(false) }
    var preselectedFoodForPlan by remember { mutableStateOf<FoodEntity?>(null) }
    var preselectedRecipeForPlan by remember { mutableStateOf<RecipeWithSummary?>(null) }
    var editingEntry by remember { mutableStateOf<MealPlanEntryEntity?>(null) }
    var showCopyDayDialog by remember { mutableStateOf(false) }

    if (isSeeding && foods.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                Text(
                    text = "Importando Tabela TACO offline...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm),
    ) {
        // Abas principais: Planner | Alimentos | Receitas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = BiofitSpacing.xs, bottom = BiofitSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitTabPill(
                label = "Planner",
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f),
            )
            BiofitTabPill(
                label = "Alimentos",
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f),
            )
            BiofitTabPill(
                label = "Receitas",
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                modifier = Modifier.weight(1f),
            )
        }

        when (selectedTab) {
            0 -> DietPlannerTab(
                selectedDayOfWeek = selectedDayOfWeek,
                onSelectDay = { selectedDayOfWeek = it },
                goals = goals,
                entries = dayEntries,
                onOpenGoals = { showGoalsDialog = true },
                onAddMealItem = {
                    preselectedFoodForPlan = null
                    preselectedRecipeForPlan = null
                    showAddMealDialog = true
                },
                onOpenCopyDay = { showCopyDayDialog = true },
                onToggleConsumed = { entry, consumed ->
                    scope.launch { repository.toggleMealPlanEntryConsumed(entry.id, consumed) }
                },
                onEditEntry = { editingEntry = it },
                onDeleteEntry = { entry ->
                    scope.launch { repository.deleteMealPlanEntry(entry.id) }
                },
            )

            1 -> DietFoodsTab(
                foods = foods,
                selectedDayOfWeek = selectedDayOfWeek,
                repository = repository,
                onAddFoodToDay = { food ->
                    preselectedFoodForPlan = food
                    preselectedRecipeForPlan = null
                    showAddMealDialog = true
                },
            )

            else -> DietRecipesTab(
                recipes = recipes,
                allFoods = foods,
                selectedDayOfWeek = selectedDayOfWeek,
                repository = repository,
                onAddRecipeToDay = { recipe ->
                    preselectedFoodForPlan = null
                    preselectedRecipeForPlan = recipe
                    showAddMealDialog = true
                },
            )
        }
    }

    if (showGoalsDialog) {
        DietGoalsDialog(
            currentGoals = goals,
            onDismiss = { showGoalsDialog = false },
            onSave = { newGoals ->
                showGoalsDialog = false
                scope.launch { repository.saveDietGoals(newGoals) }
            },
        )
    }

    if (showAddMealDialog) {
        AddMealItemDialog(
            dayOfWeek = selectedDayOfWeek,
            foods = foods,
            recipes = recipes,
            preselectedFood = preselectedFoodForPlan,
            preselectedRecipe = preselectedRecipeForPlan,
            onDismiss = {
                showAddMealDialog = false
                preselectedFoodForPlan = null
                preselectedRecipeForPlan = null
            },
            onAddFood = { mealSlot, food, grams, notes ->
                showAddMealDialog = false
                preselectedFoodForPlan = null
                scope.launch {
                    repository.addFoodToMealPlan(
                        dayOfWeek = selectedDayOfWeek,
                        mealSlotName = mealSlot,
                        food = food,
                        grams = grams,
                        notes = notes,
                    )
                }
            },
            onAddRecipe = { mealSlot, recipe, portions, notes ->
                showAddMealDialog = false
                preselectedRecipeForPlan = null
                scope.launch {
                    repository.addRecipeToMealPlan(
                        dayOfWeek = selectedDayOfWeek,
                        mealSlotName = mealSlot,
                        recipeWithSummary = recipe,
                        portions = portions,
                        notes = notes,
                    )
                }
            },
        )
    }

    editingEntry?.let { target ->
        EditMealEntryDialog(
            entry = target,
            onDismiss = { editingEntry = null },
            onConfirm = { mealSlot, qty, notes ->
                editingEntry = null
                scope.launch {
                    repository.updateMealPlanEntryQuantity(
                        entryId = target.id,
                        newMealSlotName = mealSlot,
                        newQuantity = qty,
                        notes = notes,
                    )
                }
            },
        )
    }

    if (showCopyDayDialog) {
        CopyDayDialog(
            sourceDayOfWeek = selectedDayOfWeek,
            onDismiss = { showCopyDayDialog = false },
            onCopy = { targetDay, replace ->
                showCopyDayDialog = false
                scope.launch {
                    repository.copyMealPlanDay(
                        sourceDayOfWeek = selectedDayOfWeek,
                        targetDayOfWeek = targetDay,
                        replaceTarget = replace,
                    )
                    selectedDayOfWeek = targetDay
                }
            },
        )
    }
}

@Composable
private fun DietPlannerTab(
    selectedDayOfWeek: Int,
    onSelectDay: (Int) -> Unit,
    goals: DietGoals,
    entries: List<MealPlanEntryEntity>,
    onOpenGoals: () -> Unit,
    onAddMealItem: () -> Unit,
    onOpenCopyDay: () -> Unit,
    onToggleConsumed: (MealPlanEntryEntity, Boolean) -> Unit,
    onEditEntry: (MealPlanEntryEntity) -> Unit,
    onDeleteEntry: (MealPlanEntryEntity) -> Unit,
) {
    val summary = remember(entries) { DietCalculator.summarizeDay(entries) }
    val groupedMeals = remember(entries) { entries.groupBy { it.mealSlotName } }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
        contentPadding = PaddingValues(bottom = BiofitSpacing.md),
    ) {
        // Seletor de dia da semana (Seg..Dom)
        item(key = "day_selector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                DietCalculator.WEEK_DAYS_PT.forEach { (dayNum, shortLabel) ->
                    BiofitTabPill(
                        label = shortLabel,
                        selected = selectedDayOfWeek == dayNum,
                        onClick = { onSelectDay(dayNum) },
                    )
                }
            }
        }

        // Resumo do dia (Consumido vs Planejado vs Metas manuais)
        item(key = "day_summary") {
            DaySummaryCard(
                dayName = DietCalculator.dayNameFullPt(selectedDayOfWeek),
                summary = summary,
                goals = goals,
                onOpenGoals = onOpenGoals,
            )
        }

        // Ações rápidas do dia
        item(key = "day_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitPrimaryButton(
                    text = "Adicionar refeição",
                    onClick = onAddMealItem,
                    leadingIconRes = R.drawable.ic_add,
                    modifier = Modifier.weight(1f),
                )
                BiofitSecondaryButton(
                    text = "Copiar dia",
                    onClick = onOpenCopyDay,
                    enabled = entries.isNotEmpty(),
                )
            }
        }

        if (entries.isEmpty()) {
            item(key = "empty_day") {
                BiofitEmptyState(
                    title = "Nenhuma refeição em ${DietCalculator.dayNameFullPt(selectedDayOfWeek)}",
                    description = "Adicione alimentos da Tabela TACO, alimentos próprios ou suas receitas para montar o plano deste dia e marcar o que comer.",
                    iconRes = R.drawable.ic_diet,
                    actionLabel = "Adicionar primeiro item",
                    onActionClick = onAddMealItem,
                )
            }
        } else {
            groupedMeals.forEach { (mealSlotName, slotItems) ->
                item(key = "meal_$mealSlotName") {
                    MealSlotCard(
                        mealSlotName = mealSlotName,
                        items = slotItems,
                        onToggleConsumed = onToggleConsumed,
                        onEditEntry = onEditEntry,
                        onDeleteEntry = onDeleteEntry,
                    )
                }
            }
        }
    }
}

@Composable
private fun DaySummaryCard(
    dayName: String,
    summary: DayDietSummary,
    goals: DietGoals,
    onOpenGoals: () -> Unit,
) {
    BiofitCard(contentPadding = BiofitSpacing.sm) {
        BiofitSectionHeader(
            title = dayName,
            subtitle = "Metas manuais (suas ou do nutricionista) — o app não prescreve dieta",
            trailing = {
                BiofitSecondaryButton(
                    text = "Metas",
                    onClick = onOpenGoals,
                    tonal = true,
                )
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitStatCard(
                title = "Consumido",
                value = "${summary.consumed.kcal.roundToInt()}",
                subtitle = if (goals.kcal > 0) "kcal de ${goals.kcal.roundToInt()}" else "kcal marcadas",
                highlight = summary.consumedCount > 0,
                modifier = Modifier.weight(1f),
            )
            BiofitStatCard(
                title = "Planejado",
                value = "${summary.planned.kcal.roundToInt()}",
                subtitle = "${summary.consumedCount}/${summary.totalCount} itens comidos",
                highlight = false,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        MacroProgressRow(
            label = "Energia",
            consumed = summary.consumed.kcal,
            planned = summary.planned.kcal,
            goal = goals.kcal,
            unit = "kcal",
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        MacroProgressRow(
            label = "Proteína",
            consumed = summary.consumed.protein,
            planned = summary.planned.protein,
            goal = goals.protein,
            unit = "g",
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        MacroProgressRow(
            label = "Carboidrato",
            consumed = summary.consumed.carbs,
            planned = summary.planned.carbs,
            goal = goals.carbs,
            unit = "g",
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        MacroProgressRow(
            label = "Gordura",
            consumed = summary.consumed.fat,
            planned = summary.planned.fat,
            goal = goals.fat,
            unit = "g",
        )
    }
}

@Composable
private fun MacroProgressRow(
    label: String,
    consumed: Double,
    planned: Double,
    goal: Double,
    unit: String,
) {
    val reference = if (goal > 0.0) goal else planned.coerceAtLeast(1.0)
    val fraction = DietCalculator.progressFraction(consumed, reference)
    val rightText = buildString {
        append("${DietCalculator.formatDecimal(consumed)} $unit comido")
        append(" • ${DietCalculator.formatDecimal(planned)} plan.")
        if (goal > 0.0) {
            append(" / ${DietCalculator.formatDecimal(goal)} meta")
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(BiofitSpacing.xs))
            Text(
                text = rightText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(8.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun MealSlotCard(
    mealSlotName: String,
    items: List<MealPlanEntryEntity>,
    onToggleConsumed: (MealPlanEntryEntity, Boolean) -> Unit,
    onEditEntry: (MealPlanEntryEntity) -> Unit,
    onDeleteEntry: (MealPlanEntryEntity) -> Unit,
) {
    val slotSummary = remember(items) { DietCalculator.summarizeDay(items) }

    BiofitCard(contentPadding = BiofitSpacing.sm) {
        BiofitSectionHeader(
            title = mealSlotName,
            subtitle = "P ${DietCalculator.formatDecimal(slotSummary.planned.protein)}g • " +
                "C ${DietCalculator.formatDecimal(slotSummary.planned.carbs)}g • " +
                "G ${DietCalculator.formatDecimal(slotSummary.planned.fat)}g",
            badgeText = DietCalculator.formatKcal(slotSummary.planned.kcal),
            badgeHighlighted = slotSummary.consumedCount == slotSummary.totalCount && slotSummary.totalCount > 0,
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        items.forEachIndexed { index, entry ->
            MealEntryRow(
                entry = entry,
                onToggleConsumed = { onToggleConsumed(entry, !entry.isConsumed) },
                onEdit = { onEditEntry(entry) },
                onDelete = { onDeleteEntry(entry) },
            )
            if (index < items.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun MealEntryRow(
    entry: MealPlanEntryEntity,
    onToggleConsumed: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val rowBg by animateColorAsState(
        targetValue = if (entry.isConsumed) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "meal_row_${entry.id}",
    )
    val checkBg by animateColorAsState(
        targetValue = if (entry.isConsumed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(durationMillis = 180),
        label = "meal_check_${entry.id}",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .padding(vertical = BiofitSpacing.xs, horizontal = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            Surface(
                onClick = onToggleConsumed,
                shape = RoundedCornerShape(16.dp),
                color = checkBg,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_check),
                        contentDescription = if (entry.isConsumed) "Comido" else "Marcar como comido",
                        tint = if (entry.isConsumed) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.itemNameSnapshot,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${DietCalculator.formatDecimal(entry.quantityValue)} ${entry.unitLabel} • ${DietCalculator.formatKcal(entry.kcalTotal)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "P ${DietCalculator.formatDecimal(entry.proteinTotal)}g • C ${DietCalculator.formatDecimal(entry.carbsTotal)}g • G ${DietCalculator.formatDecimal(entry.fatTotal)}g",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            BiofitTextButton(text = "Ajustar", onClick = onEdit)
            BiofitTextButton(
                text = "Remover",
                onClick = onDelete,
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun DietFoodsTab(
    foods: List<FoodEntity>,
    selectedDayOfWeek: Int,
    repository: BiofitRepository,
    onAddFoodToDay: (FoodEntity) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var onlyCustom by rememberSaveable { mutableStateOf(false) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }

    var showCreateFood by remember { mutableStateOf(false) }
    var editingFood by remember { mutableStateOf<FoodEntity?>(null) }
    var deletingFood by remember { mutableStateOf<FoodEntity?>(null) }

    val categories = remember(foods) {
        foods.map { it.category }.distinct().sorted()
    }

    val filtered = remember(foods, query, onlyCustom, selectedCategory) {
        val q = query.trim().lowercase()
        foods.filter { f ->
            val matchesCustom = !onlyCustom || f.isCustom
            val matchesCat = selectedCategory == null || f.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                f.name.lowercase().contains(q) ||
                f.category.lowercase().contains(q)
            matchesCustom && matchesCat && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BiofitTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Buscar na TACO (arroz, frango, ovo, aveia...)",
            leadingIconRes = R.drawable.ic_search,
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = "Limpar busca",
                        )
                    }
                }
            } else {
                null
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            FilterChip(
                selected = onlyCustom,
                onClick = { onlyCustom = !onlyCustom },
                label = { Text("Só próprios") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("Todas categorias") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        BiofitSecondaryButton(
            text = "Criar alimento próprio",
            onClick = { showCreateFood = true },
            leadingIconRes = R.drawable.ic_add,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Text(
            text = "${filtered.size} alimentos • valores por 100 g (TACO / próprios)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        if (filtered.isEmpty()) {
            BiofitEmptyState(
                title = "Nenhum alimento encontrado",
                description = "Tente outro termo ou cadastre seu alimento próprio.",
                iconRes = R.drawable.ic_search,
                actionLabel = "Criar alimento próprio",
                onActionClick = { showCreateFood = true },
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                items(filtered, key = { it.id }) { food ->
                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        Text(
                            text = food.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (food.isCustom) "${food.category} • Próprio" else "${food.category} • TACO",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Text(
                            text = "${DietCalculator.formatKcal(food.kcalPer100g)} • " +
                                "P ${DietCalculator.formatDecimal(food.proteinPer100g)}g • " +
                                "C ${DietCalculator.formatDecimal(food.carbsPer100g)}g • " +
                                "G ${DietCalculator.formatDecimal(food.fatPer100g)}g (100 g)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            BiofitSecondaryButton(
                                text = "+ ${DietCalculator.WEEK_DAYS_PT.first { it.first == selectedDayOfWeek }.second}",
                                onClick = { onAddFoodToDay(food) },
                                tonal = true,
                            )
                            BiofitTextButton(text = "Editar", onClick = { editingFood = food })
                            BiofitTextButton(
                                text = if (food.isCustom) "Apagar" else "Ocultar",
                                onClick = { deletingFood = food },
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateFood) {
        FoodFormDialog(
            title = "Novo alimento próprio",
            onDismiss = { showCreateFood = false },
            onConfirm = { name, cat, desc, grams, kcal, p, c, f ->
                showCreateFood = false
                scope.launch {
                    repository.createCustomFood(name, cat, desc, grams, kcal, p, c, f)
                }
            },
        )
    }

    editingFood?.let { target ->
        FoodFormDialog(
            title = "Editar alimento",
            initialFood = target,
            onDismiss = { editingFood = null },
            onConfirm = { name, cat, desc, grams, kcal, p, c, f ->
                editingFood = null
                scope.launch {
                    repository.updateFood(target.id, name, cat, desc, grams, kcal, p, c, f)
                }
            },
        )
    }

    deletingFood?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingFood = null },
            title = { Text(if (target.isCustom) "Apagar alimento?" else "Ocultar alimento?") },
            text = {
                Text("Deseja remover \"${target.name}\" da sua lista? Refeições já planejadas manterão os valores salvos.")
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Confirmar",
                    onClick = {
                        deletingFood = null
                        scope.launch { repository.deleteOrArchiveFood(target.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingFood = null })
            },
        )
    }
}

@Composable
private fun DietRecipesTab(
    recipes: List<RecipeWithSummary>,
    allFoods: List<FoodEntity>,
    selectedDayOfWeek: Int,
    repository: BiofitRepository,
    onAddRecipeToDay: (RecipeWithSummary) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showCreateRecipe by remember { mutableStateOf(false) }
    var editingRecipe by remember { mutableStateOf<RecipeWithSummary?>(null) }
    var deletingRecipe by remember { mutableStateOf<RecipeWithSummary?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        BiofitPrimaryButton(
            text = "Nova receita",
            onClick = { showCreateRecipe = true },
            leadingIconRes = R.drawable.ic_add,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        if (recipes.isEmpty()) {
            BiofitEmptyState(
                title = "Nenhuma receita criada ainda",
                description = "Combine ingredientes da Tabela TACO ou alimentos próprios para calcular automaticamente energia e macronutrientes por porção.",
                iconRes = R.drawable.ic_diet,
                actionLabel = "Criar primeira receita",
                onActionClick = { showCreateRecipe = true },
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                items(recipes, key = { it.recipe.id }) { item ->
                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        BiofitSectionHeader(
                            title = item.recipe.name,
                            subtitle = "${item.ingredients.size} ingredientes • rende ${DietCalculator.formatDecimal(item.recipe.servings)} porç.",
                            badgeText = "${DietCalculator.formatKcal(item.summary.perServing.kcal)}/porç.",
                        )
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Text(
                            text = "Por porção: P ${DietCalculator.formatDecimal(item.summary.perServing.protein)}g • " +
                                "C ${DietCalculator.formatDecimal(item.summary.perServing.carbs)}g • " +
                                "G ${DietCalculator.formatDecimal(item.summary.perServing.fat)}g",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (item.recipe.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.recipe.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            BiofitSecondaryButton(
                                text = "+ ${DietCalculator.WEEK_DAYS_PT.first { it.first == selectedDayOfWeek }.second}",
                                onClick = { onAddRecipeToDay(item) },
                                tonal = true,
                            )
                            BiofitTextButton(text = "Editar", onClick = { editingRecipe = item })
                            BiofitTextButton(
                                text = "Apagar",
                                onClick = { deletingRecipe = item },
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateRecipe) {
        RecipeEditorDialog(
            title = "Nova receita",
            allFoods = allFoods,
            onDismiss = { showCreateRecipe = false },
            onConfirm = { name, notes, servings, ingredients ->
                showCreateRecipe = false
                scope.launch {
                    repository.saveRecipe(null, name, notes, servings, ingredients)
                }
            },
        )
    }

    editingRecipe?.let { target ->
        RecipeEditorDialog(
            title = "Editar receita",
            allFoods = allFoods,
            initialRecipe = target,
            onDismiss = { editingRecipe = null },
            onConfirm = { name, notes, servings, ingredients ->
                editingRecipe = null
                scope.launch {
                    repository.saveRecipe(target.recipe.id, name, notes, servings, ingredients)
                }
            },
        )
    }

    deletingRecipe?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingRecipe = null },
            title = { Text("Apagar receita?") },
            text = {
                Text("Deseja apagar \"${target.recipe.name}\"? Refeições já salvas no planner continuarão com seus valores registrados.")
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Apagar",
                    onClick = {
                        deletingRecipe = null
                        scope.launch { repository.deleteRecipe(target.recipe.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingRecipe = null })
            },
        )
    }
}
