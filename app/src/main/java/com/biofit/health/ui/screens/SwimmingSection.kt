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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.ExerciseCatalogSearchEngine
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.SwimmingRecordRow
import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import com.biofit.health.interval.IntervalChartsAnalytics
import com.biofit.health.interval.IntervalWorkoutPlan
import com.biofit.health.interval.StructuredWorkoutBuilders
import com.biofit.health.interval.StructuredWorkoutFormatters
import com.biofit.health.interval.SwimBlockDraft
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.components.SwimPaceEvolutionChartCard
import com.biofit.health.ui.components.SwimWeeklyVolumeStackedChartCard
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class QuickSwimTarget(
    val exerciseId: Long?,
    val exerciseName: String,
    val defaultDistanceMeters: Int? = null,
)

private val SWIM_ORDER_BY_EXTERNAL_ID = mapOf(
    "biofit_swim_freestyle" to 0,
    "biofit_swim_backstroke" to 1,
    "biofit_swim_breaststroke" to 2,
    "biofit_swim_butterfly" to 3,
    "biofit_swim_medley" to 4,
    "biofit_swim_kickboard_drill" to 5,
    "biofit_swim_pullbuoy_drill" to 6,
    "biofit_swim_sprint_50m" to 7,
    "biofit_swim_sprint_100m" to 8,
    "biofit_taf_swim_50m" to 9,
    "biofit_taf_swim_100m" to 10,
    "biofit_taf_water_treading" to 11,
)

@Composable
fun SwimmingTab(
    repository: BiofitRepository,
    allExercises: List<ExerciseWithMuscle>,
    swimmingRecords: List<SwimmingRecordRow>,
    onQuickSwimLog: (QuickSwimTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val structuredSwimWorkouts by repository.observeStructuredWorkouts(StructuredModality.NATACAO)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val swimLaps by repository.observeLapsByModality(StructuredModality.NATACAO)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val savedCssPaceSec by repository.observeSwimCssPaceSecondsPer100m()
        .collectAsStateWithLifecycle(initialValue = null)

    var showSwimEditor by remember { mutableStateOf(false) }
    var editingSwimWorkout by remember { mutableStateOf<StructuredWorkoutEntity?>(null) }
    var editingSwimSteps by remember { mutableStateOf<List<StructuredWorkoutStepEntity>>(emptyList()) }
    var deletingSwimWorkout by remember { mutableStateOf<StructuredWorkoutEntity?>(null) }
    var showCssDialog by remember { mutableStateOf(false) }
    var activePoolPlan by remember { mutableStateOf<IntervalWorkoutPlan?>(null) }
    var lastSavedPoolFeedback by remember { mutableStateOf<String?>(null) }

    val poolSessionsGrouped = remember(swimLaps) {
        swimLaps.groupBy { it.sessionTimestamp }
            .entries
            .sortedByDescending { it.key }
            .take(10)
    }
    var showAllSwimSessionsInChart by remember { mutableStateOf(true) }
    val swimPaceEvolution = remember(swimLaps, poolSessionsGrouped, showAllSwimSessionsInChart) {
        val scopedLaps = if (showAllSwimSessionsInChart || poolSessionsGrouped.isEmpty()) {
            swimLaps
        } else {
            poolSessionsGrouped.first().value
        }
        IntervalChartsAnalytics.buildSwimPaceEvolution(scopedLaps)
    }
    val swimWeeklyVolume = remember(swimLaps) {
        IntervalChartsAnalytics.buildSwimWeeklyVolume(swimLaps, weeksCount = 6)
    }
    val swimmingExercises = remember(allExercises) {
        allExercises
            .filter { ExerciseCatalogSearchEngine.isSwimmingExercise(it) }
            .sortedWith(
                compareBy<ExerciseWithMuscle> { SWIM_ORDER_BY_EXTERNAL_ID[it.externalId] ?: 100 }
                    .thenBy { it.namePt.lowercase(Locale.ROOT) }
            )
    }

    val crawlExercise = remember(swimmingExercises) {
        swimmingExercises.firstOrNull { it.externalId == "biofit_swim_freestyle" }
            ?: swimmingExercises.firstOrNull { it.namePt.contains("Crawl", ignoreCase = true) }
    }
    val drillExercise = remember(swimmingExercises) {
        swimmingExercises.firstOrNull { it.externalId == "biofit_swim_kickboard_drill" }
            ?: swimmingExercises.firstOrNull { it.namePt.contains("Educativo", ignoreCase = true) }
    }

    val totalMeters = remember(swimmingRecords) {
        swimmingRecords.sumOf { it.distanceMeters?.takeIf { m -> m > 0 } ?: 0 }
    }
    var showAllHistory by remember { mutableStateOf(false) }
    val visibleHistory = remember(swimmingRecords, showAllHistory) {
        if (showAllHistory) swimmingRecords.take(30) else swimmingRecords.take(5)
    }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")) }
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
        contentPadding = PaddingValues(bottom = BiofitSpacing.md),
    ) {
        // 0. Modo Piscina + Modo Borda (sem GPS) + Teste CSS
        item(key = "swim_pool_mode_card") {
            BiofitCard(contentPadding = BiofitSpacing.sm) {
                BiofitSectionHeader(
                    title = "Modo Piscina & Modo Borda",
                    subtitle = "100% sem GPS • Send-off, descanso fixo, pace/100m, SWOLF e blocos por estilo/equipamento.",
                    badgeText = savedCssPaceSec?.let { "CSS ${StructuredWorkoutFormatters.formatSwimPace(it)}" },
                    badgeHighlighted = savedCssPaceSec != null,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitPrimaryButton(
                        text = "+ Novo treino",
                        onClick = {
                            editingSwimWorkout = null
                            editingSwimSteps = emptyList()
                            showSwimEditor = true
                        },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = "Teste CSS",
                        tonal = true,
                        onClick = { showCssDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Text(
                    text = "Modelos prontos de piscina:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "+ 8x50m Send-off 1:15",
                        tonal = true,
                        onClick = {
                            scope.launch {
                                repository.saveStructuredWorkout(
                                    workout = StructuredWorkoutEntity(
                                        name = "8x 50m Crawl @ 1:15",
                                        modality = StructuredModality.NATACAO.name,
                                        restMode = IntervalRestMode.SEND_OFF.name,
                                        poolLengthMeters = 25,
                                        cssPaceSecondsPer100m = savedCssPaceSec,
                                    ),
                                    steps = StructuredWorkoutBuilders.buildSwimmingSteps(
                                        restMode = IntervalRestMode.SEND_OFF,
                                        warmupDistanceMeters = 200,
                                        blocks = listOf(
                                            SwimBlockDraft(
                                                repetitions = 8,
                                                distanceMeters = 50,
                                                sendOffSeconds = 75,
                                                strokeStyle = SwimStrokeStyle.CRAWL,
                                                equipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                                            )
                                        ),
                                        cooldownDistanceMeters = 100,
                                    ),
                                )
                            }
                        },
                    )
                    BiofitSecondaryButton(
                        text = "+ 8x50m Desc. 30s",
                        tonal = true,
                        onClick = {
                            scope.launch {
                                repository.saveStructuredWorkout(
                                    workout = StructuredWorkoutEntity(
                                        name = "8x 50m Descanso 30s",
                                        modality = StructuredModality.NATACAO.name,
                                        restMode = IntervalRestMode.FIXED_REST.name,
                                        poolLengthMeters = 25,
                                        cssPaceSecondsPer100m = savedCssPaceSec,
                                    ),
                                    steps = StructuredWorkoutBuilders.buildSwimmingSteps(
                                        restMode = IntervalRestMode.FIXED_REST,
                                        warmupDistanceMeters = 200,
                                        blocks = listOf(
                                            SwimBlockDraft(
                                                repetitions = 8,
                                                distanceMeters = 50,
                                                restSeconds = 30,
                                                strokeStyle = SwimStrokeStyle.CRAWL,
                                                equipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                                            )
                                        ),
                                        cooldownDistanceMeters = 100,
                                    ),
                                )
                            }
                        },
                    )
                    BiofitSecondaryButton(
                        text = "+ Técnico (Prancha+Palmar)",
                        tonal = true,
                        onClick = {
                            scope.launch {
                                repository.saveStructuredWorkout(
                                    workout = StructuredWorkoutEntity(
                                        name = "Técnico: Perna + Palmar + Crawl",
                                        modality = StructuredModality.NATACAO.name,
                                        restMode = IntervalRestMode.FIXED_REST.name,
                                        poolLengthMeters = 25,
                                        cssPaceSecondsPer100m = savedCssPaceSec,
                                    ),
                                    steps = StructuredWorkoutBuilders.buildSwimmingSteps(
                                        restMode = IntervalRestMode.FIXED_REST,
                                        warmupDistanceMeters = 200,
                                        blocks = listOf(
                                            SwimBlockDraft(
                                                repetitions = 4,
                                                distanceMeters = 50,
                                                restSeconds = 20,
                                                strokeStyle = SwimStrokeStyle.CRAWL,
                                                equipmentFocus = SwimEquipmentFocus.PERNA_PRANCHA,
                                            ),
                                            SwimBlockDraft(
                                                repetitions = 4,
                                                distanceMeters = 100,
                                                restSeconds = 25,
                                                strokeStyle = SwimStrokeStyle.CRAWL,
                                                equipmentFocus = SwimEquipmentFocus.BRACO_PALMAR_PULLBUOY,
                                            ),
                                        ),
                                        cooldownDistanceMeters = 100,
                                    ),
                                )
                            }
                        },
                    )
                }

                if (!lastSavedPoolFeedback.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = lastSavedPoolFeedback!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (structuredSwimWorkouts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                    structuredSwimWorkouts.forEachIndexed { idx, workout ->
                        key(workout.id) {
                            val stepsFlow = remember(workout.id) {
                                repository.observeStructuredWorkoutSteps(workout.id)
                            }
                            val steps by stepsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                            val summary = remember(steps) {
                                StructuredWorkoutBuilders.summarizeSteps(steps, StructuredModality.NATACAO)
                            }
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = workout.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "Piscina ${workout.poolLengthMeters ?: 25}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BiofitPrimaryButton(
                                        text = "Modo Borda",
                                        enabled = steps.isNotEmpty(),
                                        onClick = {
                                            lastSavedPoolFeedback = null
                                            activePoolPlan = IntervalWorkoutPlan.fromEntities(workout, steps)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    BiofitTextButton(
                                        text = "Editar",
                                        onClick = {
                                            editingSwimWorkout = workout
                                            editingSwimSteps = steps
                                            showSwimEditor = true
                                        },
                                    )
                                    BiofitTextButton(
                                        text = "Excluir",
                                        contentColor = MaterialTheme.colorScheme.error,
                                        onClick = { deletingSwimWorkout = workout },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 0A. Gráficos de Natação (Etapa R4): evolução de pace/100m e volume semanal empilhado por estilo
        item(key = "swim_pace_evolution_chart") {
            SwimPaceEvolutionChartCard(
                summary = swimPaceEvolution,
                cssPaceSecondsPer100m = savedCssPaceSec,
                showingAllSessions = showAllSwimSessionsInChart,
                onToggleScope = { showAllSwimSessionsInChart = it },
                hasMultipleSessions = poolSessionsGrouped.size > 1,
            )
        }

        item(key = "swim_weekly_volume_chart") {
            SwimWeeklyVolumeStackedChartCard(
                summary = swimWeeklyVolume,
            )
        }

        // 0B. Histórico de parciais de piscina (pace/100m, SWOLF, send-off, CSS)
        if (poolSessionsGrouped.isNotEmpty()) {
            item(key = "swim_pool_laps_history") {
                BiofitCard(contentPadding = BiofitSpacing.sm) {
                    BiofitSectionHeader(
                        title = "Sessões de Piscina (Parciais)",
                        subtitle = "Métricas salvas: pace/100m, SWOLF, estilo, equipamento e send-off.",
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    poolSessionsGrouped.forEachIndexed { idx, (ts, laps) ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        val workLaps = laps.filter { IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.TIRO }
                        val totalDist = laps.sumOf { it.distanceMeters }.toInt()
                        val poolLen = laps.firstOrNull()?.poolLengthMeters ?: 25
                        val avgPace = workLaps.mapNotNull { it.paceSecondsPerUnit }.takeIf { it.isNotEmpty() }?.average()?.toInt()
                        val avgSwolf = workLaps.mapNotNull { it.swolfScore }.takeIf { it.isNotEmpty() }?.average()?.toInt()
                        val overruns = laps.count { it.sendOffOverrunSeconds > 0 }
                        val stylesLabel = workLaps.mapNotNull { SwimStrokeStyle.fromName(it.swimStrokeStyle)?.labelPt }
                            .distinct()
                            .joinToString(", ")

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${dateFmt.format(Date(ts))} • Piscina ${poolLen}m",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${intFmt.format(totalDist)} m",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            val metricsLine = buildList {
                                avgPace?.let { add("Pace ${StructuredWorkoutFormatters.formatSwimPace(it)}") }
                                avgSwolf?.let { add("SWOLF médio $it") }
                                if (stylesLabel.isNotBlank()) add(stylesLabel)
                                if (overruns > 0) add("$overruns estouro(s) send-off")
                            }.joinToString(" • ")
                            if (metricsLine.isNotBlank()) {
                                Text(
                                    text = metricsLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1. Registro rápido aquático
        item(key = "swim_quick_log_card") {
            BiofitCard(contentPadding = BiofitSpacing.sm) {
                BiofitSectionHeader(
                    title = "Registro rápido aquático",
                    subtitle = "Lance distância (m) e tempo (s/min) sem precisar preencher carga — salva no histórico e atualiza recordes automaticamente.",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "Crawl 50m",
                        tonal = true,
                        onClick = {
                            onQuickSwimLog(
                                QuickSwimTarget(
                                    exerciseId = crawlExercise?.id,
                                    exerciseName = crawlExercise?.namePt ?: "Natação Crawl (Livre)",
                                    defaultDistanceMeters = 50,
                                )
                            )
                        },
                    )
                    BiofitSecondaryButton(
                        text = "Crawl 100m",
                        tonal = true,
                        onClick = {
                            onQuickSwimLog(
                                QuickSwimTarget(
                                    exerciseId = crawlExercise?.id,
                                    exerciseName = crawlExercise?.namePt ?: "Natação Crawl (Livre)",
                                    defaultDistanceMeters = 100,
                                )
                            )
                        },
                    )
                    BiofitSecondaryButton(
                        text = "Educativo",
                        tonal = true,
                        onClick = {
                            onQuickSwimLog(
                                QuickSwimTarget(
                                    exerciseId = drillExercise?.id,
                                    exerciseName = drillExercise?.namePt ?: "Educativo de Perna (Prancha — Natação)",
                                    defaultDistanceMeters = 100,
                                )
                            )
                        },
                    )
                }
            }
        }

        // 2. Resumo e Histórico recente de Natação
        item(key = "swim_history_summary_card") {
            BiofitCard(contentPadding = BiofitSpacing.sm) {
                BiofitSectionHeader(
                    title = "Resumo e histórico aquático",
                    badgeText = "${intFmt.format(totalMeters)} m",
                    badgeHighlighted = totalMeters > 0,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(BiofitSpacing.xs)) {
                            Text(
                                text = "Total acumulado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${intFmt.format(totalMeters)} m",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(BiofitSpacing.xs)) {
                            Text(
                                text = "Registros",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${swimmingRecords.size}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (swimmingRecords.isEmpty()) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Text(
                        text = "Nenhum registro aquático ainda. Use os atalhos acima ou escolha um estilo abaixo para lançar seu primeiro treino.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    visibleHistory.forEachIndexed { idx, rec ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.exerciseNameSnapshot,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = dateFmt.format(Date(rec.effectiveTimestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = formatSwimRecordMetric(rec.distanceMeters, rec.durationSeconds),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (swimmingRecords.size > 5) {
                        Spacer(modifier = Modifier.height(4.dp))
                        BiofitTextButton(
                            text = if (showAllHistory) "Mostrar menos" else "Ver mais registros (${swimmingRecords.size})",
                            onClick = { showAllHistory = !showAllHistory },
                        )
                    }
                }
            }
        }

        // 3. Cabeçalho da lista de estilos e educativos
        item(key = "swim_styles_header") {
            BiofitSectionHeader(
                title = "Estilos, Educativos e TAF Aquático",
                subtitle = "${swimmingExercises.size} movimentos de piscina prontos para registro rápido",
                modifier = Modifier.padding(top = BiofitSpacing.xs),
            )
        }

        if (swimmingExercises.isEmpty()) {
            item(key = "swim_empty") {
                BiofitEmptyState(
                    title = "Nenhum exercício de natação encontrado",
                    description = "Os estilos e educativos de piscina aparecem aqui automaticamente após carregar o catálogo.",
                    iconRes = R.drawable.ic_workout,
                )
            }
        } else {
            items(swimmingExercises, key = { it.id }) { ex ->
                val defaultMeters = remember(ex.externalId, ex.namePt) {
                    inferDefaultMetersForSwimExercise(ex)
                }
                BiofitCard(contentPadding = BiofitSpacing.sm) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = BiofitSpacing.xs),
                        ) {
                            Text(
                                text = ex.namePt,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    append(ex.equipmentPt)
                                    val tags = ex.tagList
                                    if (tags.isNotEmpty()) {
                                        append(" • ")
                                        append(tags.joinToString(", "))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (ex.instructions.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = ex.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        BiofitSecondaryButton(
                            text = "Registrar",
                            tonal = true,
                            onClick = {
                                onQuickSwimLog(
                                    QuickSwimTarget(
                                        exerciseId = ex.id,
                                        exerciseName = ex.namePt,
                                        defaultDistanceMeters = defaultMeters,
                                    )
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    // Tela cheia de Modo Borda (alto contraste, sem GPS)
    activePoolPlan?.let { plan ->
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            SwimPoolDeckScreen(
                plan = plan,
                onSaveAndExit = { splits, poolLen ->
                    activePoolPlan = null
                    if (splits.isNotEmpty()) {
                        scope.launch {
                            val savedCount = repository.saveSwimStructuredSessionLaps(
                                workoutId = plan.workoutId,
                                sessionTimestamp = System.currentTimeMillis(),
                                poolLengthMeters = poolLen,
                                splits = splits,
                            )
                            lastSavedPoolFeedback = "Treino de piscina salvo com $savedCount parciais!"
                        }
                    }
                },
                onDiscardAndExit = {
                    activePoolPlan = null
                },
            )
        }
    }

    // Diálogo criar/editar treino estruturado de piscina
    if (showSwimEditor) {
        StructuredSwimWorkoutDialog(
            existingWorkout = editingSwimWorkout,
            existingSteps = editingSwimSteps,
            currentCssPaceSec = savedCssPaceSec,
            onDismiss = {
                showSwimEditor = false
                editingSwimWorkout = null
                editingSwimSteps = emptyList()
            },
            onSave = { workout, steps ->
                scope.launch {
                    repository.saveStructuredWorkout(workout, steps)
                    showSwimEditor = false
                    editingSwimWorkout = null
                    editingSwimSteps = emptyList()
                }
            },
        )
    }

    // Confirmação exclusão de treino de piscina
    deletingSwimWorkout?.let { workout ->
        AlertDialog(
            onDismissRequest = { deletingSwimWorkout = null },
            title = { Text("Excluir treino de piscina?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Remover \"${workout.name}\"? As parciais já registradas no histórico continuam salvas.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        scope.launch {
                            repository.deleteStructuredWorkout(workout.id)
                            deletingSwimWorkout = null
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingSwimWorkout = null })
            },
        )
    }

    // Diálogo Teste CSS (400m + 200m)
    if (showCssDialog) {
        CssTestDialog(
            onDismiss = { showCssDialog = false },
            onSave = { t400, t200, poolLen ->
                scope.launch {
                    val css = repository.saveSwimCssTest(
                        time400mSeconds = t400,
                        time200mSeconds = t200,
                        poolLengthMeters = poolLen,
                    )
                    showCssDialog = false
                    if (css != null) {
                        lastSavedPoolFeedback = "Teste CSS salvo: ${StructuredWorkoutFormatters.formatSwimPace(css)}"
                    }
                }
            },
        )
    }
}

@Composable
fun QuickSwimLogDialog(
    target: QuickSwimTarget,
    onDismiss: () -> Unit,
    onConfirm: (distanceMeters: Int?, durationSeconds: Int?, notes: String) -> Unit,
) {
    var distanceText by remember(target) {
        mutableStateOf(target.defaultDistanceMeters?.toString().orEmpty())
    }
    var minutesText by remember(target) { mutableStateOf("") }
    var secondsText by remember(target) { mutableStateOf("") }
    var notesText by remember(target) { mutableStateOf("") }

    val parsedDistance = distanceText.trim().toIntOrNull()?.takeIf { it > 0 }
    val parsedMinutes = minutesText.trim().toIntOrNull()?.takeIf { it >= 0 } ?: 0
    val parsedSeconds = secondsText.trim().toIntOrNull()?.takeIf { it >= 0 } ?: 0
    val totalSeconds = (parsedMinutes * 60 + parsedSeconds).takeIf { it > 0 }
    val canSave = parsedDistance != null || totalSeconds != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = target.exerciseName,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Sem carga — informe distância (m) e/ou tempo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Atalhos rápidos de distância
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(50, 100, 200, 400).forEach { preset ->
                        FilterChip(
                            selected = distanceText.trim() == preset.toString(),
                            onClick = { distanceText = preset.toString() },
                            label = { Text("${preset}m") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                BiofitTextField(
                    value = distanceText,
                    onValueChange = { distanceText = it.filter { ch -> ch.isDigit() } },
                    label = "Distância (metros)",
                    placeholder = "Ex.: 50, 100, 200",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
                        label = "Minutos",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = secondsText,
                        onValueChange = { secondsText = it.filter { ch -> ch.isDigit() } },
                        label = "Segundos",
                        placeholder = "Ex.: 45",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                BiofitTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = "Observações (opcional)",
                    placeholder = "Ex.: piscina 25m, respiração 3x1",
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = canSave,
                onClick = {
                    onConfirm(parsedDistance, totalSeconds, notesText.trim())
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

private fun inferDefaultMetersForSwimExercise(ex: ExerciseWithMuscle): Int? {
    return when (ex.externalId) {
        "biofit_swim_sprint_50m", "biofit_taf_swim_50m" -> 50
        "biofit_swim_sprint_100m", "biofit_taf_swim_100m" -> 100
        "biofit_taf_water_treading" -> null
        else -> {
            val norm = ex.namePt.lowercase(Locale.ROOT)
            when {
                "50m" in norm -> 50
                "100m" in norm -> 100
                "flutuação" in norm || "flutuacao" in norm -> null
                else -> 100
            }
        }
    }
}

private fun formatSwimRecordMetric(distanceMeters: Int?, durationSeconds: Int?): String {
    val metersPart = distanceMeters?.takeIf { it > 0 }?.let { "${it}m" }
    val timePart = durationSeconds?.takeIf { it > 0 }?.let { sec ->
        if (sec >= 60) {
            val m = sec / 60
            val rem = sec % 60
            if (rem == 0) "${m}min" else "${m}m ${rem}s"
        } else {
            "${sec}s"
        }
    }
    return listOfNotNull(metersPart, timePart).joinToString(" • ").ifBlank { "Concluído" }
}
