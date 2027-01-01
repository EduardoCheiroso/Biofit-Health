package com.biofit.health.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.AsymmetrySide
import com.biofit.health.data.BilateralAsymmetry
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.BodyMeasurementCalculator
import com.biofit.health.data.BodyMetricCategory
import com.biofit.health.data.BodyMetricKey
import com.biofit.health.data.MeasurementPoint
import com.biofit.health.data.MetricEvolutionSummary
import com.biofit.health.data.entity.BodyMeasurementEntity
import com.biofit.health.data.entity.CustomBodyMetricEntity
import com.biofit.health.data.entity.CustomBodyMetricValueEntity
import com.biofit.health.data.entity.WeightUnit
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
import java.time.format.DateTimeFormatter
import java.util.Locale

private val brDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("pt", "BR"))
private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", Locale("pt", "BR"))

private fun formatIsoToBr(dateIso: String): String {
    return try {
        LocalDate.parse(dateIso).format(brDateFormatter)
    } catch (_: Exception) {
        dateIso
    }
}

private fun formatIsoShort(dateIso: String): String {
    return try {
        LocalDate.parse(dateIso).format(shortDateFormatter)
    } catch (_: Exception) {
        dateIso.takeLast(5)
    }
}

@Composable
fun BodyMeasurementsScreen(
    repository: BiofitRepository,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val entries by repository.observeBodyMeasurements().collectAsStateWithLifecycle(initialValue = emptyList())
    val customMetrics by repository.observeCustomBodyMetrics().collectAsStateWithLifecycle(initialValue = emptyList())
    val customValues by repository.observeCustomBodyMetricValues().collectAsStateWithLifecycle(initialValue = emptyList())
    val weightUnit by repository.observeWeightUnit().collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    // 0 = Composição, 1 = Circunferências, 2 = Personalizadas
    var selectedSection by rememberSaveable { mutableStateOf(0) }
    var selectedBuiltInName by rememberSaveable { mutableStateOf(BodyMetricKey.WEIGHT.name) }
    var selectedCustomMetricId by rememberSaveable { mutableStateOf<Long?>(null) }

    var editingEntry by remember { mutableStateOf<BodyMeasurementEntity?>(null) }
    var showNewEntryDialog by remember { mutableStateOf(false) }
    var deletingEntry by remember { mutableStateOf<BodyMeasurementEntity?>(null) }

    var showCreateCustomMetricDialog by remember { mutableStateOf(false) }
    var loggingCustomMetric by remember { mutableStateOf<CustomBodyMetricEntity?>(null) }
    var deletingCustomMetric by remember { mutableStateOf<CustomBodyMetricEntity?>(null) }
    var deletingCustomValue by remember { mutableStateOf<CustomBodyMetricValueEntity?>(null) }

    val selectedBuiltInMetric = remember(selectedBuiltInName) {
        BodyMetricKey.entries.firstOrNull { it.name == selectedBuiltInName } ?: BodyMetricKey.WEIGHT
    }

    val activeCustomMetric = remember(customMetrics, selectedCustomMetricId) {
        customMetrics.firstOrNull { it.id == selectedCustomMetricId } ?: customMetrics.firstOrNull()
    }

    val evolutionSummary: MetricEvolutionSummary? = remember(
        selectedSection,
        selectedBuiltInMetric,
        activeCustomMetric,
        entries,
        customValues,
        weightUnit,
    ) {
        when (selectedSection) {
            2 -> activeCustomMetric?.let { BodyMeasurementCalculator.calculateCustomMetric(it, customValues) }
            else -> BodyMeasurementCalculator.calculateBuiltInMetric(entries, selectedBuiltInMetric, weightUnit)
        }
    }

    val asymmetries = remember(entries) {
        BodyMeasurementCalculator.calculateBilateralAsymmetries(entries)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.md),
    ) {
        // Ações principais
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitPrimaryButton(
                    text = "Nova medição",
                    onClick = { showNewEntryDialog = true },
                    leadingIconRes = R.drawable.ic_add,
                    modifier = Modifier.weight(1f),
                )
                BiofitSecondaryButton(
                    text = "Métrica própria",
                    onClick = { showCreateCustomMetricDialog = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Aviso discreto de Educação Física / Fisioterapia sobre padronização
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Padronização: meça sempre no mesmo horário e condição (ex.: pela manhã em jejum, fita relaxada sem comprimir a pele) para comparar tendências com precisão.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = BiofitSpacing.sm, vertical = 12.dp),
                )
            }
        }

        // Abas: Composição | Circunferências | Personalizadas
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTabPill(
                    label = "Composição",
                    selected = selectedSection == 0,
                    onClick = {
                        selectedSection = 0
                        if (selectedBuiltInMetric.category != BodyMetricCategory.COMPOSITION) {
                            selectedBuiltInName = BodyMetricKey.WEIGHT.name
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                BiofitTabPill(
                    label = "Medidas",
                    selected = selectedSection == 1,
                    onClick = {
                        selectedSection = 1
                        if (selectedBuiltInMetric.category != BodyMetricCategory.CIRCUMFERENCES) {
                            selectedBuiltInName = BodyMetricKey.WAIST.name
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                BiofitTabPill(
                    label = "Próprias (${customMetrics.size})",
                    selected = selectedSection == 2,
                    onClick = { selectedSection = 2 },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Chips de seleção da métrica
        item {
            when (selectedSection) {
                0, 1 -> {
                    val category = if (selectedSection == 0) BodyMetricCategory.COMPOSITION else BodyMetricCategory.CIRCUMFERENCES
                    val metrics = BodyMetricKey.entries.filter { it.category == category }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    ) {
                        metrics.forEach { metric ->
                            FilterChip(
                                selected = selectedBuiltInMetric == metric,
                                onClick = { selectedBuiltInName = metric.name },
                                label = { Text(metric.shortLabelPt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                }
                else -> {
                    if (customMetrics.isEmpty()) {
                        BiofitEmptyState(
                            title = "Nenhuma métrica personalizada",
                            description = "Crie métricas próprias como dobras cutâneas (mm), envergadura (cm) ou qualquer circunferência específica.",
                            iconRes = R.drawable.ic_measurements,
                            actionLabel = "Criar métrica própria",
                            onActionClick = { showCreateCustomMetricDialog = true },
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                            ) {
                                customMetrics.forEach { cm ->
                                    FilterChip(
                                        selected = activeCustomMetric?.id == cm.id,
                                        onClick = { selectedCustomMetricId = cm.id },
                                        label = { Text("${cm.name} (${cm.unit})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    )
                                }
                            }
                            activeCustomMetric?.let { cm ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                                ) {
                                    BiofitSecondaryButton(
                                        text = "Registrar ${cm.name}",
                                        onClick = { loggingCustomMetric = cm },
                                        tonal = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    BiofitTextButton(
                                        text = "Excluir métrica",
                                        onClick = { deletingCustomMetric = cm },
                                        contentColor = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Resumo e gráfico em Compose nativo da métrica selecionada
        if (evolutionSummary != null) {
            item {
                MetricEvolutionCard(summary = evolutionSummary)
            }
        }

        // Destaque visual de assimetrias esquerda vs. direita (Educação Física / Fisioterapia)
        if (asymmetries.isNotEmpty() && selectedSection != 2) {
            item {
                BilateralAsymmetryCard(asymmetries = asymmetries)
            }
        }

        // Histórico editável/excluível
        if (selectedSection == 2) {
            val activeMetric = activeCustomMetric
            if (activeMetric != null) {
                val valuesForMetric = customValues.filter { it.metricId == activeMetric.id }
                item {
                    BiofitSectionHeader(
                        title = "Registros de ${activeMetric.name}",
                        badgeText = if (valuesForMetric.isNotEmpty()) "${valuesForMetric.size}" else null,
                    )
                }
                if (valuesForMetric.isEmpty()) {
                    item {
                        Text(
                            text = "Nenhum valor registrado ainda para ${activeMetric.name}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(valuesForMetric, key = { "cv_${it.id}" }) { item ->
                        BiofitCard(contentPadding = BiofitSpacing.sm) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = BodyMeasurementCalculator.formatValue(item.value, activeMetric.unit),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = formatIsoToBr(item.dateIso),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (item.notes.isNotBlank()) {
                                        Text(
                                            text = item.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                BiofitTextButton(
                                    text = "Excluir",
                                    onClick = { deletingCustomValue = item },
                                    contentColor = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item {
                BiofitSectionHeader(
                    title = "Histórico de medições",
                    subtitle = "Toque em Editar para ajustar qualquer valor ou data",
                    badgeText = if (entries.isNotEmpty()) "${entries.size}" else null,
                )
            }
            if (entries.isEmpty()) {
                item {
                    BiofitEmptyState(
                        title = "Nenhuma medição registrada",
                        description = "Registre peso, percentual de gordura ou circunferências para acompanhar sua evolução no gráfico.",
                        iconRes = R.drawable.ic_measurements,
                        actionLabel = "Registrar primeira medição",
                        onActionClick = { showNewEntryDialog = true },
                    )
                }
            } else {
                items(entries, key = { "bm_${it.id}" }) { entry ->
                    BodyMeasurementHistoryCard(
                        entry = entry,
                        weightUnit = weightUnit,
                        onEdit = { editingEntry = entry },
                        onDelete = { deletingEntry = entry },
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(BiofitSpacing.sm)) }
    }

    if (showNewEntryDialog) {
        BodyMeasurementEditorDialog(
            title = "Nova medição corporal",
            initial = BodyMeasurementEntity(dateIso = LocalDate.now().toString()),
            weightUnit = weightUnit,
            onDismiss = { showNewEntryDialog = false },
            onConfirm = { saved ->
                showNewEntryDialog = false
                scope.launch { repository.saveBodyMeasurement(saved) }
            },
        )
    }

    editingEntry?.let { target ->
        BodyMeasurementEditorDialog(
            title = "Editar medição",
            initial = target,
            weightUnit = weightUnit,
            onDismiss = { editingEntry = null },
            onConfirm = { saved ->
                editingEntry = null
                scope.launch { repository.saveBodyMeasurement(saved) }
            },
        )
    }

    deletingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text("Excluir medição?") },
            text = { Text("Deseja remover a medição de ${formatIsoToBr(target.dateIso)}?") },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        deletingEntry = null
                        scope.launch { repository.deleteBodyMeasurement(target.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingEntry = null })
            },
        )
    }

    if (showCreateCustomMetricDialog) {
        CreateCustomMetricDialog(
            onDismiss = { showCreateCustomMetricDialog = false },
            onConfirm = { name, unit, notes ->
                showCreateCustomMetricDialog = false
                scope.launch {
                    val newId = repository.saveCustomBodyMetric(name = name, unit = unit, notes = notes)
                    selectedCustomMetricId = newId
                    selectedSection = 2
                }
            },
        )
    }

    loggingCustomMetric?.let { metric ->
        LogCustomMetricValueDialog(
            metric = metric,
            onDismiss = { loggingCustomMetric = null },
            onConfirm = { dateIso, value, notes ->
                loggingCustomMetric = null
                scope.launch {
                    repository.saveCustomBodyMetricValue(
                        metricId = metric.id,
                        dateIso = dateIso,
                        value = value,
                        notes = notes,
                    )
                }
            },
        )
    }

    deletingCustomMetric?.let { metric ->
        AlertDialog(
            onDismissRequest = { deletingCustomMetric = null },
            title = { Text("Excluir métrica personalizada?") },
            text = { Text("Deseja excluir \"${metric.name}\" e todos os registros dela?") },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        deletingCustomMetric = null
                        scope.launch { repository.deleteCustomBodyMetric(metric.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingCustomMetric = null })
            },
        )
    }

    deletingCustomValue?.let { value ->
        AlertDialog(
            onDismissRequest = { deletingCustomValue = null },
            title = { Text("Excluir registro?") },
            text = { Text("Deseja remover este valor de ${formatIsoToBr(value.dateIso)}?") },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        deletingCustomValue = null
                        scope.launch { repository.deleteCustomBodyMetricValue(value.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingCustomValue = null })
            },
        )
    }
}

@Composable
private fun MetricEvolutionCard(summary: MetricEvolutionSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitStatCard(
                title = "Último valor",
                value = summary.latestValue?.let {
                    BodyMeasurementCalculator.formatValue(it, summary.unitLabel)
                } ?: "—",
                subtitle = summary.latestDateIso?.let { formatIsoToBr(it) } ?: "Sem registros",
                highlight = summary.latestValue != null,
                modifier = Modifier.weight(1f),
            )
            BiofitStatCard(
                title = "Vs. anterior",
                value = summary.deltaFromPrevious?.let {
                    BodyMeasurementCalculator.formatDelta(it, summary.unitLabel)
                } ?: "—",
                subtitle = summary.deltaFromFirst?.let {
                    "Vs. 1ª: ${BodyMeasurementCalculator.formatDelta(it, summary.unitLabel)}"
                } ?: "Adicione 2+ datas",
                highlight = false,
                modifier = Modifier.weight(1f),
            )
        }

        BiofitCard(contentPadding = BiofitSpacing.md) {
            BiofitSectionHeader(
                title = "Evolução • ${summary.title}",
                subtitle = if (summary.points.size >= 2) {
                    "${summary.points.size} medições registradas (${summary.unitLabel})"
                } else {
                    "Registre pelo menos 2 datas para visualizar a curva de evolução"
                },
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))

            if (summary.points.isEmpty()) {
                Text(
                    text = "Nenhum dado registrado para ${summary.title} ainda.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                BodyMeasurementLineChart(
                    points = summary.points,
                    unitLabel = summary.unitLabel,
                )
            }
        }
    }
}

/**
 * Gráfico de linha leve em Compose Canvas nativo (zero bibliotecas externas, ideal para 4 GB de RAM).
 */
@Composable
private fun BodyMeasurementLineChart(
    points: List<MeasurementPoint>,
    unitLabel: String,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillTopColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val fillBottomColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.02f)
    val gridColor = MaterialTheme.colorScheme.outline
    val pointInnerColor = MaterialTheme.colorScheme.surface

    val minVal = remember(points) { points.minOf { it.value } }
    val maxVal = remember(points) { points.maxOf { it.value } }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Máx: ${BodyMeasurementCalculator.formatValue(maxVal, unitLabel)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Mín: ${BodyMeasurementCalculator.formatValue(minVal, unitLabel)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
        ) {
            val padHorizontal = 16.dp.toPx()
            val padVertical = 16.dp.toPx()
            val chartWidth = (size.width - padHorizontal * 2).coerceAtLeast(1f)
            val chartHeight = (size.height - padVertical * 2).coerceAtLeast(1f)

            // Linhas horizontais sutis de grade
            for (i in 0..2) {
                val y = padVertical + chartHeight * (i / 2f)
                drawLine(
                    color = gridColor.copy(alpha = 0.55f),
                    start = Offset(padHorizontal, y),
                    end = Offset(size.width - padHorizontal, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val range = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0
            val offsets = points.mapIndexed { idx, pt ->
                val x = if (points.size == 1) {
                    size.width / 2f
                } else {
                    padHorizontal + (idx.toFloat() / (points.size - 1).toFloat()) * chartWidth
                }
                val normalized = if (maxVal - minVal <= 0.001) {
                    0.5f
                } else {
                    ((pt.value - minVal) / range).toFloat()
                }
                val y = padVertical + chartHeight * (1f - normalized)
                Offset(x, y)
            }

            if (offsets.size >= 2) {
                val linePath = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    for (i in 1 until offsets.size) {
                        lineTo(offsets[i].x, offsets[i].y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(offsets.last().x, padVertical + chartHeight)
                    lineTo(offsets.first().x, padVertical + chartHeight)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(fillTopColor, fillBottomColor),
                        startY = padVertical,
                        endY = padVertical + chartHeight,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            offsets.forEach { center ->
                drawCircle(
                    color = lineColor,
                    radius = 5.5.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = pointInnerColor,
                    radius = 2.5.dp.toPx(),
                    center = center,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatIsoShort(points.first().dateIso),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (points.size > 2) {
                Text(
                    text = formatIsoShort(points[points.size / 2].dateIso),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = formatIsoShort(points.last().dateIso),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BilateralAsymmetryCard(asymmetries: List<BilateralAsymmetry>) {
    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Simetria Esquerda vs. Direita",
            subtitle = "Comparação bilateral mais recente (destaque quando diferença ≥ 1,5 cm ou ≥ 5%)",
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        asymmetries.forEachIndexed { idx, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.bodyPartLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "E: ${BodyMeasurementCalculator.formatValue(item.leftCm, "cm")} • D: ${BodyMeasurementCalculator.formatValue(item.rightCm, "cm")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (item.isNotable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    val label = if (item.largerSide == AsymmetrySide.SYMMETRIC) {
                        "Simétrico"
                    } else {
                        val sideShort = if (item.largerSide == AsymmetrySide.LEFT) "E+" else "D+"
                        val pctText = String.format(Locale("pt", "BR"), "%.1f%%", item.diffPercent)
                        "$sideShort ${BodyMeasurementCalculator.formatValue(item.diffCm, "cm")} ($pctText)"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (item.isNotable) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            if (idx < asymmetries.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun BodyMeasurementHistoryCard(
    entry: BodyMeasurementEntity,
    weightUnit: WeightUnit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val filledSummary = remember(entry, weightUnit) {
        val parts = mutableListOf<String>()
        entry.weightKg?.let { parts.add("Peso ${weightUnit.formatWithUnit(it)}") }
        entry.bodyFatPercent?.let { parts.add("Gordura ${BodyMeasurementCalculator.formatValue(it, "%")}") }
        BodyMetricKey.LEAN_MASS.extractRawValue(entry)?.let {
            parts.add("Massa magra ${weightUnit.formatWithUnit(it)}")
        }
        entry.waistCm?.let { parts.add("Cintura ${BodyMeasurementCalculator.formatValue(it, "cm")}") }
        entry.abdomenCm?.let { parts.add("Abdômen ${BodyMeasurementCalculator.formatValue(it, "cm")}") }
        entry.chestCm?.let { parts.add("Peito ${BodyMeasurementCalculator.formatValue(it, "cm")}") }
        entry.hipsCm?.let { parts.add("Quadril ${BodyMeasurementCalculator.formatValue(it, "cm")}") }
        if (entry.leftArmCm != null || entry.rightArmCm != null) {
            parts.add("Braços ${entry.leftArmCm?.let { BodyMeasurementCalculator.formatValue(it, "") } ?: "—"} / ${entry.rightArmCm?.let { BodyMeasurementCalculator.formatValue(it, "cm") } ?: "—"}")
        }
        if (entry.leftThighCm != null || entry.rightThighCm != null) {
            parts.add("Coxas ${entry.leftThighCm?.let { BodyMeasurementCalculator.formatValue(it, "") } ?: "—"} / ${entry.rightThighCm?.let { BodyMeasurementCalculator.formatValue(it, "cm") } ?: "—"}")
        }
        if (parts.isEmpty()) "Medição salva" else parts.joinToString(" • ")
    }

    BiofitCard(contentPadding = BiofitSpacing.sm) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatIsoToBr(entry.dateIso),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row {
                BiofitTextButton(text = "Editar", onClick = onEdit)
                BiofitTextButton(
                    text = "Excluir",
                    onClick = onDelete,
                    contentColor = MaterialTheme.colorScheme.error,
                )
            }
        }
        Text(
            text = filledSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (entry.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun BodyMeasurementEditorDialog(
    title: String,
    initial: BodyMeasurementEntity,
    weightUnit: WeightUnit,
    onDismiss: () -> Unit,
    onConfirm: (BodyMeasurementEntity) -> Unit,
) {
    fun fmt(v: Double?): String = v?.let {
        if (kotlin.math.abs(it - it.toInt()) < 0.05) it.toInt().toString()
        else String.format(Locale.US, "%.1f", it)
    }.orEmpty()

    fun parseDec(s: String): Double? = s.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it > 0.0 }

    var dateIso by remember { mutableStateOf(initial.dateIso) }
    var weightText by remember { mutableStateOf(fmt(initial.weightKg?.let { weightUnit.fromKg(it) })) }
    var bodyFatText by remember { mutableStateOf(fmt(initial.bodyFatPercent)) }
    var leanMassText by remember { mutableStateOf(fmt(initial.leanMassKg?.let { weightUnit.fromKg(it) })) }

    var neckText by remember { mutableStateOf(fmt(initial.neckCm)) }
    var shouldersText by remember { mutableStateOf(fmt(initial.shouldersCm)) }
    var chestText by remember { mutableStateOf(fmt(initial.chestCm)) }
    var leftArmText by remember { mutableStateOf(fmt(initial.leftArmCm)) }
    var rightArmText by remember { mutableStateOf(fmt(initial.rightArmCm)) }
    var leftForearmText by remember { mutableStateOf(fmt(initial.leftForearmCm)) }
    var rightForearmText by remember { mutableStateOf(fmt(initial.rightForearmCm)) }
    var waistText by remember { mutableStateOf(fmt(initial.waistCm)) }
    var abdomenText by remember { mutableStateOf(fmt(initial.abdomenCm)) }
    var hipsText by remember { mutableStateOf(fmt(initial.hipsCm)) }
    var leftThighText by remember { mutableStateOf(fmt(initial.leftThighCm)) }
    var rightThighText by remember { mutableStateOf(fmt(initial.rightThighCm)) }
    var leftCalfText by remember { mutableStateOf(fmt(initial.leftCalfCm)) }
    var rightCalfText by remember { mutableStateOf(fmt(initial.rightCalfCm)) }
    var notes by remember { mutableStateOf(initial.notes) }

    val dateValid = remember(dateIso) {
        try {
            LocalDate.parse(dateIso.trim())
            true
        } catch (_: Exception) {
            false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = "Data (AAAA-MM-DD)",
                )

                Text(
                    text = "Composição corporal",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Peso (${weightUnit.symbol})", weightText, { weightText = it }, Modifier.weight(1f))
                    DecimalMeasureField("% Gordura", bodyFatText, { bodyFatText = it }, Modifier.weight(1f))
                }
                DecimalMeasureField("Massa magra (${weightUnit.symbol}, opcional)", leanMassText, { leanMassText = it })

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Circunferências (cm)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Pescoço", neckText, { neckText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Ombros", shouldersText, { shouldersText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Peito/Tórax", chestText, { chestText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Cintura", waistText, { waistText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Abdômen", abdomenText, { abdomenText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Quadril", hipsText, { hipsText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Braço E", leftArmText, { leftArmText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Braço D", rightArmText, { rightArmText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Antebraço E", leftForearmText, { leftForearmText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Antebraço D", rightForearmText, { rightForearmText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Coxa E", leftThighText, { leftThighText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Coxa D", rightThighText, { rightThighText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    DecimalMeasureField("Panturrilha E", leftCalfText, { leftCalfText = it }, Modifier.weight(1f))
                    DecimalMeasureField("Panturrilha D", rightCalfText, { rightCalfText = it }, Modifier.weight(1f))
                }

                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Observações (ex.: jejum, manhã)",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = dateValid,
                onClick = {
                    val parsedWeightKg = parseDec(weightText)?.let { weightUnit.toKg(it) }
                    val parsedLeanKg = parseDec(leanMassText)?.let { weightUnit.toKg(it) }
                    onConfirm(
                        initial.copy(
                            dateIso = dateIso.trim(),
                            recordedAt = if (initial.id == 0L) System.currentTimeMillis() else initial.recordedAt,
                            weightKg = parsedWeightKg,
                            bodyFatPercent = parseDec(bodyFatText),
                            leanMassKg = parsedLeanKg,
                            neckCm = parseDec(neckText),
                            shouldersCm = parseDec(shouldersText),
                            chestCm = parseDec(chestText),
                            leftArmCm = parseDec(leftArmText),
                            rightArmCm = parseDec(rightArmText),
                            leftForearmCm = parseDec(leftForearmText),
                            rightForearmCm = parseDec(rightForearmText),
                            waistCm = parseDec(waistText),
                            abdomenCm = parseDec(abdomenText),
                            hipsCm = parseDec(hipsText),
                            leftThighCm = parseDec(leftThighText),
                            rightThighCm = parseDec(rightThighText),
                            leftCalfCm = parseDec(leftCalfText),
                            rightCalfCm = parseDec(rightCalfText),
                            notes = notes.trim(),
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
private fun DecimalMeasureField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BiofitTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter { c -> c.isDigit() || c == '.' || c == ',' }) },
        label = label,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun CreateCustomMetricDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, unit: String, notes: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("cm") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova métrica personalizada", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Nome (ex.: Dobra tricipital, Envergadura)",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    listOf("cm", "mm", "kg", "%", "bpm").forEach { preset ->
                        FilterChip(
                            selected = unit == preset,
                            onClick = { unit = preset },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                BiofitTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = "Unidade",
                )
                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Descrição / protocolo (opcional)",
                    singleLine = false,
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Criar",
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim(), unit.trim().ifBlank { "cm" }, notes.trim()) },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
private fun LogCustomMetricValueDialog(
    metric: CustomBodyMetricEntity,
    onDismiss: () -> Unit,
    onConfirm: (dateIso: String, value: Double, notes: String) -> Unit,
) {
    var dateIso by remember { mutableStateOf(LocalDate.now().toString()) }
    var valueText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val parsedValue = valueText.replace(',', '.').trim().toDoubleOrNull()
    val dateValid = remember(dateIso) {
        try {
            LocalDate.parse(dateIso.trim())
            true
        } catch (_: Exception) {
            false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar ${metric.name}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = "Data (AAAA-MM-DD)",
                )
                BiofitTextField(
                    value = valueText,
                    onValueChange = { raw -> valueText = raw.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = "Valor (${metric.unit})",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Observação (opcional)",
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = dateValid && parsedValue != null && parsedValue > 0.0,
                onClick = { onConfirm(dateIso.trim(), parsedValue!!, notes.trim()) },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}
