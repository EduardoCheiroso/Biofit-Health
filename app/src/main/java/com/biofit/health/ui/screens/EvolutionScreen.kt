package com.biofit.health.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.EvolutionMonthlySummary
import com.biofit.health.data.ExerciseMonthComparison
import com.biofit.health.data.MuscleVolumeEntry
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitBarChartEntry
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitHorizontalBarChart
import com.biofit.health.ui.components.MuscleHeatmapCard
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitStatCard
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun EvolutionScreen(
    repository: BiofitRepository,
    onStartWorkout: () -> Unit,
    onOpenBodyMeasurements: () -> Unit = {},
    onOpenFullHistory: () -> Unit = {},
    onOpenYearReview: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val currentMonth = remember { YearMonth.now() }
    var selectedMonthStr by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    val selectedMonth = remember(selectedMonthStr) { YearMonth.parse(selectedMonthStr) }
    val previousMonth = remember(selectedMonth) { selectedMonth.minusMonths(1) }

    val summaryFlow = remember(selectedMonth) { repository.observeEvolutionMonthly(selectedMonth) }
    val summary by summaryFlow.collectAsStateWithLifecycle(
        initialValue = EvolutionMonthlySummary(
            month = selectedMonth,
            completedWorkoutsCount = 0,
            recordsBrokenCount = 0,
            totalWorkingSets = 0,
            muscleVolume = emptyList(),
            exerciseComparisons = emptyList(),
        )
    )
    val last7DaysMuscleVolumeFlow = remember { repository.observeMuscleVolumeLastDays(days = 7) }
    val last7DaysMuscleVolume by last7DaysMuscleVolumeFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var showLast7DaysHeatmap by rememberSaveable { mutableStateOf(false) }
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.md),
    ) {
        // Barra de seleção de mês + alternância kg/lb
        item {
            MonthSelectorBar(
                selectedMonth = selectedMonth,
                isCurrentMonth = selectedMonth == currentMonth,
                weightUnit = weightUnit,
                onPreviousMonth = { selectedMonthStr = selectedMonth.minusMonths(1).toString() },
                onNextMonth = { selectedMonthStr = selectedMonth.plusMonths(1).toString() },
                onResetCurrentMonth = { selectedMonthStr = currentMonth.toString() },
                onToggleUnit = {
                    val next = if (weightUnit == WeightUnit.KG) WeightUnit.LB else WeightUnit.KG
                    scope.launch { repository.setWeightUnit(next) }
                },
            )
        }

        // Cartões de resumo no topo: Treinos no mês + Recordes batidos no mês
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
            ) {
                BiofitStatCard(
                    title = "Treinos no mês",
                    value = summary.completedWorkoutsCount.toString(),
                    subtitle = if (summary.completedWorkoutsCount == 1) "sessão concluída" else "sessões concluídas",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
                BiofitStatCard(
                    title = "Recordes no mês",
                    value = summary.recordsBrokenCount.toString(),
                    subtitle = if (summary.recordsBrokenCount == 1) "marca superada" else "marcas superadas",
                    highlight = summary.recordsBrokenCount > 0,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Atalhos rápidos da Evolução: Medidas Corporais, Histórico Completo e Retrospectiva
        item {
            val yearReviewPresentation = remember {
                com.biofit.health.data.YearReviewCalculator.resolvePresentation(java.time.LocalDate.now().year)
            }
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "Medidas corporais",
                        onClick = onOpenBodyMeasurements,
                        leadingIconRes = R.drawable.ic_measurements,
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = "Histórico completo",
                        onClick = onOpenFullHistory,
                        leadingIconRes = R.drawable.ic_workout,
                        modifier = Modifier.weight(1f),
                    )
                }
                BiofitSecondaryButton(
                    text = yearReviewPresentation.title,
                    onClick = onOpenYearReview,
                    tonal = true,
                    leadingIconRes = R.drawable.ic_records,
                    modifier = Modifier.fillMaxWidth(),
                )
                yearReviewPresentation.subtitle?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        // Mapa Muscular 2D (Frente e Costas): alternância entre Este mês e Últimos 7 dias
        item {
            val activeHeatmapVolume = if (showLast7DaysHeatmap) {
                last7DaysMuscleVolume
            } else {
                summary.muscleVolume
            }
            val activeHeatmapSets = remember(activeHeatmapVolume) {
                activeHeatmapVolume.sumOf { it.workingSets }
            }
            val monthChipLabel = if (selectedMonth == currentMonth) {
                "Este mês"
            } else {
                formatMonthShortPt(selectedMonth)
            }
            val heatmapSubtitle = if (showLast7DaysHeatmap) {
                "Séries válidas nos últimos 7 dias por grupo muscular"
            } else {
                "Volume de ${formatMonthYearPt(selectedMonth)} por grupo muscular"
            }
            MuscleHeatmapCard(
                title = "Mapa Muscular do Mês",
                subtitle = heatmapSubtitle,
                badgeText = if (activeHeatmapSets > 0) {
                    if (activeHeatmapSets == 1) "1 série" else "$activeHeatmapSets séries"
                } else {
                    null
                },
                muscleVolume = activeHeatmapVolume,
                headerContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = !showLast7DaysHeatmap,
                            onClick = { showLast7DaysHeatmap = false },
                            label = { Text(monthChipLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                        FilterChip(
                            selected = showLast7DaysHeatmap,
                            onClick = { showLast7DaysHeatmap = true },
                            label = { Text("Últimos 7 dias") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                },
            )
        }

        // Gráfico de barras horizontais: séries válidas do mês por grupo muscular
        item {
            MuscleVolumeCard(
                muscleVolume = summary.muscleVolume,
                totalWorkingSets = summary.totalWorkingSets,
                monthLabel = formatMonthYearPt(selectedMonth),
                onStartWorkout = onStartWorkout,
            )
        }

        // Tabela comparativa de carga por exercício (Mês passado vs Mês atual)
        item {
            ExerciseComparisonCard(
                comparisons = summary.exerciseComparisons,
                previousMonthLabel = formatMonthShortPt(previousMonth),
                currentMonthLabel = formatMonthShortPt(selectedMonth),
                weightUnit = weightUnit,
            )
        }

        item { Spacer(modifier = Modifier.height(BiofitSpacing.sm)) }
    }
}

@Composable
private fun MonthSelectorBar(
    selectedMonth: YearMonth,
    isCurrentMonth: Boolean,
    weightUnit: WeightUnit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetCurrentMonth: () -> Unit,
    onToggleUnit: () -> Unit,
) {
    BiofitCard(contentPadding = BiofitSpacing.xs) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPreviousMonth,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_chevron_left),
                    contentDescription = "Mês anterior",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = formatMonthYearPt(selectedMonth),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (!isCurrentMonth) {
                    BiofitTextButton(
                        text = "Voltar ao mês atual",
                        onClick = onResetCurrentMonth,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onToggleUnit,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = weightUnit.symbol,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                IconButton(
                    onClick = onNextMonth,
                    enabled = !isCurrentMonth,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_chevron_right),
                        contentDescription = "Próximo mês",
                        tint = if (isCurrentMonth) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleVolumeCard(
    muscleVolume: List<MuscleVolumeEntry>,
    totalWorkingSets: Int,
    monthLabel: String,
    onStartWorkout: () -> Unit,
) {
    if (muscleVolume.isEmpty()) {
        BiofitEmptyState(
            title = "Sem séries válidas em $monthLabel",
            description = "Conclua um treino para acompanhar o volume mensal por grupo muscular (séries de aquecimento são ignoradas).",
            iconRes = R.drawable.ic_evolution,
            actionLabel = "Registrar treino de hoje",
            onActionClick = onStartWorkout,
        )
        return
    }

    val chartEntries = remember(muscleVolume) {
        muscleVolume.map { entry ->
            BiofitBarChartEntry(
                label = entry.muscleGroupName,
                value = entry.workingSets,
                formattedValue = if (entry.workingSets == 1) "1 série" else "${entry.workingSets} séries",
            )
        }
    }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Séries do mês por grupo muscular",
            subtitle = "Somente séries válidas concluídas (aquecimento ignorado)",
            badgeText = if (totalWorkingSets > 0) "$totalWorkingSets séries" else null,
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.md))
        BiofitHorizontalBarChart(entries = chartEntries)
    }
}

@Composable
private fun ExerciseComparisonCard(
    comparisons: List<ExerciseMonthComparison>,
    previousMonthLabel: String,
    currentMonthLabel: String,
    weightUnit: WeightUnit,
) {
    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Comparativo por exercício",
            subtitle = "Melhor marca de $previousMonthLabel vs. $currentMonthLabel (${weightUnit.symbol})",
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        if (comparisons.isEmpty()) {
            Text(
                text = "Conclua treinos neste mês ou no mês anterior para comparar a evolução de carga, repetições ou tempo por exercício.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = BiofitSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Exercício",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.4f),
                )
                Text(
                    text = previousMonthLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.85f),
                )
                Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                Text(
                    text = currentMonthLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.05f),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            comparisons.forEachIndexed { index, item ->
                ExerciseComparisonRow(
                    item = item,
                    weightUnit = weightUnit,
                )
                if (index < comparisons.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun ExerciseComparisonRow(
    item: ExerciseMonthComparison,
    weightUnit: WeightUnit,
) {
    val prevPrimary = item.primaryFormatted(item.previousMonthBest, weightUnit)
    val prevSub = item.secondaryFormatted(item.previousMonthBest)
    val currPrimary = item.primaryFormatted(item.currentMonthBest, weightUnit)
    val currSub = item.secondaryFormatted(item.currentMonthBest)
    val delta = item.deltaLabel(weightUnit)
    val trend = item.comparisonTrend

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = BiofitSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1.4f)) {
            Text(
                text = item.exerciseName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (delta != null) {
                val prefix = when {
                    trend > 0 -> "▲ "
                    trend < 0 -> "▼ "
                    else -> "• "
                }
                Text(
                    text = "$prefix$delta",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (trend > 0) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        Column(
            modifier = Modifier.weight(0.85f),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = prevPrimary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
            if (prevSub != null) {
                Text(
                    text = prevSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.width(BiofitSpacing.xs))

        Box(
            modifier = Modifier.weight(1.05f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (item.currentMonthBest != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 76.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = BiofitSpacing.xs),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = currPrimary,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            textAlign = TextAlign.End,
                        )
                        if (currSub != null) {
                            Text(
                                text = currSub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatMonthYearPt(ym: YearMonth): String {
    val locale = Locale("pt", "BR")
    val monthName = ym.month.getDisplayName(TextStyle.FULL, locale)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    return "$monthName ${ym.year}"
}

private fun formatMonthShortPt(ym: YearMonth): String {
    val locale = Locale("pt", "BR")
    val monthShort = ym.month.getDisplayName(TextStyle.SHORT, locale)
        .replace(".", "")
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    return "$monthShort/${ym.year % 100}"
}
