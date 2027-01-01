package com.biofit.health.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.AllTimeWorkoutStats
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.SessionHistoryItem
import com.biofit.health.data.WorkoutHistoryCalculator
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitStatCard
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

private const val HISTORY_PAGE_SIZE = 25

@Composable
fun WorkoutHistoryScreen(
    repository: BiofitRepository,
    onOpenSession: (Long) -> Unit,
    onOpenYearReview: () -> Unit,
    onStartWorkout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val historyPair by repository.observeAllTimeWorkoutHistory()
        .collectAsStateWithLifecycle(
            initialValue = AllTimeWorkoutStats(0, 0.0, 0, 0L, 0) to emptyList()
        )
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    val allTimeStats = historyPair.first
    val allItems = historyPair.second

    var query by rememberSaveable { mutableStateOf("") }
    var selectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedMonthIso by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyWithPain by rememberSaveable { mutableStateOf(false) }
    var visibleLimit by rememberSaveable { mutableIntStateOf(HISTORY_PAGE_SIZE) }

    val availableYears = remember(allItems) {
        allItems.map { it.yearMonth.year }.distinct().sortedDescending()
    }
    val availableMonths = remember(allItems, selectedYear) {
        allItems
            .map { it.yearMonth }
            .filter { selectedYear == null || it.year == selectedYear }
            .distinct()
            .sortedDescending()
    }
    val selectedYearMonth = remember(selectedMonthIso) {
        selectedMonthIso?.let {
            try { YearMonth.parse(it) } catch (_: Exception) { null }
        }
    }

    val filteredItems = remember(allItems, query, selectedYearMonth, selectedYear, onlyWithPain) {
        WorkoutHistoryCalculator.filterHistoryItems(
            items = allItems,
            query = query,
            selectedYearMonth = selectedYearMonth,
            selectedYear = selectedYear,
            onlyWithPain = onlyWithPain,
        )
    }

    val pagedItems = remember(filteredItems, visibleLimit) {
        filteredItems.take(visibleLimit)
    }
    val groupedByMonth = remember(pagedItems) {
        WorkoutHistoryCalculator.groupByMonth(pagedItems)
    }

    val dateTimeFormatter = remember {
        SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale("pt", "BR"))
    }
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }

    val totalVolumeFormatted = remember(allTimeStats.totalVolumeKg, weightUnit) {
        val converted = weightUnit.fromKg(allTimeStats.totalVolumeKg)
        if (converted >= 1000.0) {
            String.format(Locale("pt", "BR"), "%.1f mil %s", converted / 1000.0, weightUnit.symbol)
        } else {
            "${numberFmt.format(converted.toLong())} ${weightUnit.symbol}"
        }
    }
    val totalHoursFormatted = remember(allTimeStats.totalDurationMinutes) {
        val hours = allTimeStats.totalDurationMinutes / 60L
        val mins = allTimeStats.totalDurationMinutes % 60L
        when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins} min"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        // Resumo acumulado de toda a história no app
        item {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitSectionHeader(
                    title = "Resumo de toda a história",
                    subtitle = "Todos os seus treinos desde o primeiro dia no app",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitStatCard(
                        title = "Treinos",
                        value = numberFmt.format(allTimeStats.totalWorkouts),
                        subtitle = totalHoursFormatted,
                        highlight = allTimeStats.totalWorkouts > 0,
                        modifier = Modifier.weight(1f),
                    )
                    BiofitStatCard(
                        title = "Volume total",
                        value = totalVolumeFormatted,
                        subtitle = "${numberFmt.format(allTimeStats.totalWorkingSets)} séries válidas",
                        highlight = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitStatCard(
                        title = "Recordes acumulados",
                        value = numberFmt.format(allTimeStats.totalRecordsBroken),
                        subtitle = "marcas pessoais batidas",
                        highlight = false,
                        modifier = Modifier.weight(1f),
                    )
                    val yearReviewPresentation = remember {
                        com.biofit.health.data.YearReviewCalculator.resolvePresentation(java.time.LocalDate.now().year)
                    }
                    BiofitCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = BiofitSpacing.sm,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenYearReview,
                    ) {
                        Text(
                            text = yearReviewPresentation.entryCardLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Text(
                            text = yearReviewPresentation.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = yearReviewPresentation.entryCardSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        // Busca e filtros
        item {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        visibleLimit = HISTORY_PAGE_SIZE
                    },
                    placeholder = "Buscar por rotina ou exercício...",
                    leadingIconRes = R.drawable.ic_search,
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = {
                                    query = ""
                                    visibleLimit = HISTORY_PAGE_SIZE
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    FilterChip(
                        selected = onlyWithPain,
                        onClick = {
                            onlyWithPain = !onlyWithPain
                            visibleLimit = HISTORY_PAGE_SIZE
                        },
                        label = { Text("Com dor registrada") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                    FilterChip(
                        selected = selectedYear == null && selectedYearMonth == null,
                        onClick = {
                            selectedYear = null
                            selectedMonthIso = null
                            visibleLimit = HISTORY_PAGE_SIZE
                        },
                        label = { Text("Todo o período") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                    availableYears.forEach { year ->
                        FilterChip(
                            selected = selectedYear == year && selectedYearMonth == null,
                            onClick = {
                                selectedYear = if (selectedYear == year) null else year
                                selectedMonthIso = null
                                visibleLimit = HISTORY_PAGE_SIZE
                            },
                            label = { Text(year.toString()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                    availableMonths.take(12).forEach { ym ->
                        val iso = ym.toString()
                        FilterChip(
                            selected = selectedMonthIso == iso,
                            onClick = {
                                selectedMonthIso = if (selectedMonthIso == iso) null else iso
                                visibleLimit = HISTORY_PAGE_SIZE
                            },
                            label = { Text(formatHistoryMonthShort(ym)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                Text(
                    text = if (filteredItems.size == 1) {
                        "1 treino encontrado"
                    } else {
                        "${filteredItems.size} treinos encontrados"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (filteredItems.isEmpty()) {
            item {
                BiofitEmptyState(
                    title = if (allItems.isEmpty()) "Nenhum treino concluído ainda" else "Nenhum treino com esses filtros",
                    description = if (allItems.isEmpty()) {
                        "Conclua seu primeiro treino em \"Treino de hoje\" para iniciar sua linha do tempo completa."
                    } else {
                        "Limpe a busca ou troque o período para ver mais treinos."
                    },
                    iconRes = R.drawable.ic_workout,
                    actionLabel = if (allItems.isEmpty()) "Ir para Treino de hoje" else "Limpar filtros",
                    onActionClick = {
                        if (allItems.isEmpty()) {
                            onStartWorkout()
                        } else {
                            query = ""
                            selectedYear = null
                            selectedMonthIso = null
                            onlyWithPain = false
                        }
                    },
                )
            }
        } else {
            groupedByMonth.forEach { group ->
                item(key = "hdr_${group.yearMonth}") {
                    BiofitSectionHeader(
                        title = formatHistoryMonthFull(group.yearMonth),
                        badgeText = if (group.items.size == 1) "1 treino" else "${group.items.size} treinos",
                    )
                }
                items(
                    items = group.items,
                    key = { "hist_${it.session.id}" },
                ) { item ->
                    CompleteHistoryRowCard(
                        item = item,
                        weightUnit = weightUnit,
                        dateLabel = dateTimeFormatter.format(Date(item.session.startedAt)),
                        onClick = { onOpenSession(item.session.id) },
                    )
                }
            }

            if (filteredItems.size > pagedItems.size) {
                item(key = "load_more") {
                    BiofitSecondaryButton(
                        text = "Carregar mais (${filteredItems.size - pagedItems.size} restantes)",
                        onClick = { visibleLimit += HISTORY_PAGE_SIZE },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(BiofitSpacing.sm)) }
    }
}

@Composable
private fun CompleteHistoryRowCard(
    item: SessionHistoryItem,
    weightUnit: WeightUnit,
    dateLabel: String,
    onClick: () -> Unit,
) {
    val durationText = if (item.durationMinutes > 0) " • ${item.durationMinutes} min" else ""
    val volumeText = if (item.volumeKg > 0.0) {
        " • ${weightUnit.formatWithUnit(item.volumeKg)} vol."
    } else {
        ""
    }

    BiofitCard(
        contentPadding = BiofitSpacing.sm,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.session.routineNameSnapshot,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$dateLabel$durationText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.recordsBrokenCount > 0) {
                Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = if (item.recordsBrokenCount == 1) "★ 1 PR" else "★ ${item.recordsBrokenCount} PRs",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        val exText = if (item.session.exerciseCount == 1) "1 exercício" else "${item.session.exerciseCount} exercícios"
        val setText = if (item.session.workingSetCount == 1) "1 série" else "${item.session.workingSetCount} séries"
        Text(
            text = "$exText • $setText$volumeText",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (item.exerciseNames.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.exerciseNames.take(4).joinToString(" • ") +
                    if (item.exerciseNames.size > 4) " +${item.exerciseNames.size - 4}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (item.hasPainRecorded) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "Registro de desconforto/dor neste dia",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private fun formatHistoryMonthFull(ym: YearMonth): String {
    val locale = Locale("pt", "BR")
    val name = ym.month.getDisplayName(TextStyle.FULL, locale)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    return "$name ${ym.year}"
}

private fun formatHistoryMonthShort(ym: YearMonth): String {
    val locale = Locale("pt", "BR")
    val short = ym.month.getDisplayName(TextStyle.SHORT, locale)
        .replace(".", "")
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    return "$short/${ym.year % 100}"
}
