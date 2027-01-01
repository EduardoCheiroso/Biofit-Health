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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.IntervalTargetType
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.interval.AndroidIntervalVoiceCoach
import com.biofit.health.interval.IntervalChartsAnalytics
import com.biofit.health.interval.IntervalEngineState
import com.biofit.health.interval.IntervalWorkoutPlan
import com.biofit.health.interval.PaceZoneStatus
import com.biofit.health.interval.StructuredWorkoutBuilders
import com.biofit.health.interval.StructuredWorkoutFormatters
import com.biofit.health.running.RunMetricsCalculator
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.components.RunIntervalPaceChartContent
import com.biofit.health.ui.theme.BiofitSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ActiveIntervalRunPanel(
    planName: String?,
    intervalState: IntervalEngineState,
    voiceEnabled: Boolean,
    onSkipPhase: () -> Unit,
) {
    val seg = intervalState.currentSegment
    val phaseLabel = if (seg != null) {
        val repSuffix = if (seg.repetitionTotal > 1) {
            " ${seg.repetitionIndex}/${seg.repetitionTotal}"
        } else {
            ""
        }
        "${seg.phaseType.labelPt}$repSuffix"
    } else {
        "Concluído"
    }

    val progress = if (intervalState.totalSegments > 0) {
        ((intervalState.currentSegmentIndex + 1).toFloat() / intervalState.totalSegments.toFloat())
            .coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(BiofitSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!planName.isNullOrBlank()) {
                        Text(
                            text = planName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = if (voiceEnabled) "Voz ativa" else "Voz muda",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val targetInfo = when {
                    intervalState.phaseRemainingSeconds != null -> {
                        "Restante: ${RunMetricsCalculator.formatDuration(intervalState.phaseRemainingSeconds)}"
                    }
                    intervalState.phaseRemainingDistanceMeters != null -> {
                        "Faltam: ${intervalState.phaseRemainingDistanceMeters.toInt()} m"
                    }
                    else -> {
                        "Fase: ${RunMetricsCalculator.formatDuration(intervalState.phaseElapsedSeconds)}"
                    }
                }
                Text(
                    text = targetInfo,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Ritmo fase: ${StructuredWorkoutFormatters.formatRunPace(intervalState.currentPhasePaceSecondsPerUnit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            if (intervalState.paceZoneStatus != PaceZoneStatus.NO_TARGET) {
                val zoneColor = when (intervalState.paceZoneStatus) {
                    PaceZoneStatus.ON_TARGET -> MaterialTheme.colorScheme.primary
                    PaceZoneStatus.TOO_FAST -> MaterialTheme.colorScheme.tertiary
                    PaceZoneStatus.TOO_SLOW -> MaterialTheme.colorScheme.error
                    PaceZoneStatus.NO_TARGET -> MaterialTheme.colorScheme.surfaceVariant
                }
                val zoneTextColor = when (intervalState.paceZoneStatus) {
                    PaceZoneStatus.ON_TARGET -> MaterialTheme.colorScheme.onPrimary
                    PaceZoneStatus.TOO_FAST -> MaterialTheme.colorScheme.onTertiary
                    PaceZoneStatus.TOO_SLOW -> MaterialTheme.colorScheme.onError
                    PaceZoneStatus.NO_TARGET -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = zoneColor,
                ) {
                    Text(
                        text = "Pace alvo: ${intervalState.paceZoneStatus.labelPt}",
                        style = MaterialTheme.typography.labelMedium,
                        color = zoneTextColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Voltas gravadas: ${intervalState.completedSplits.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                BiofitSecondaryButton(
                    text = "Pular fase",
                    onClick = onSkipPhase,
                    tonal = false,
                )
            }
        }
    }
}

@Composable
fun RunIntervalsTab(
    repository: BiofitRepository,
    workouts: List<StructuredWorkoutEntity>,
    voiceEnabled: Boolean,
    isTrackingActive: Boolean,
    onToggleVoice: (Boolean) -> Unit,
    onStartWorkout: (IntervalWorkoutPlan) -> Unit,
    onCreateNew: () -> Unit,
    onEditWorkout: (StructuredWorkoutEntity, List<StructuredWorkoutStepEntity>) -> Unit,
    onDeleteWorkout: (StructuredWorkoutEntity) -> Unit,
    onCreatePreset: (name: String, steps: List<StructuredWorkoutStepEntity>) -> Unit,
) {
    val context = LocalContext.current
    val previewCoach = remember(context) { AndroidIntervalVoiceCoach(context) }
    DisposableEffect(previewCoach) {
        onDispose { previewCoach.shutdown() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = BiofitSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        item(key = "run_voice_settings_card") {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Alertas por voz (PT-BR)",
                    subtitle = "Avisos offline na troca de fase e feedback de ritmo alvo (\"Acelere\" / \"Segure o ritmo\") com cooldown inteligente.",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (voiceEnabled) "Alertas por voz ativados" else "Alertas por voz silenciados",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = BiofitSpacing.xs),
                    )
                    Switch(
                        checked = voiceEnabled,
                        onCheckedChange = onToggleVoice,
                    )
                }
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                BiofitSecondaryButton(
                    text = "Testar alerta de voz",
                    onClick = { previewCoach.testCue() },
                    tonal = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "run_intervals_header_card") {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Treinos de tiros (GPS)",
                    subtitle = "Cada tiro e descanso é gravado como volta separada.",
                    trailing = {
                        BiofitPrimaryButton(
                            text = "Novo",
                            onClick = onCreateNew,
                            leadingIconRes = R.drawable.ic_add,
                        )
                    },
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Text(
                    text = "Modelos rápidos:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "+ 8x 400m Pista",
                        tonal = true,
                        onClick = {
                            onCreatePreset(
                                "8x 400m Pista",
                                StructuredWorkoutBuilders.buildRunningSteps(
                                    warmupMinutes = 5,
                                    repetitions = 8,
                                    workTargetType = IntervalTargetType.DISTANCE,
                                    workTargetValue = 400,
                                    targetPaceSecondsPerKm = 255, // 4:15 /km
                                    paceToleranceSeconds = 5,
                                    restSeconds = 60,
                                    cooldownMinutes = 5,
                                ),
                            )
                        },
                    )
                    BiofitSecondaryButton(
                        text = "+ 5x 1km Limiar",
                        tonal = true,
                        onClick = {
                            onCreatePreset(
                                "5x 1km Limiar",
                                StructuredWorkoutBuilders.buildRunningSteps(
                                    warmupMinutes = 8,
                                    repetitions = 5,
                                    workTargetType = IntervalTargetType.DISTANCE,
                                    workTargetValue = 1000,
                                    targetPaceSecondsPerKm = 270, // 4:30 /km
                                    paceToleranceSeconds = 6,
                                    restSeconds = 90,
                                    cooldownMinutes = 5,
                                ),
                            )
                        },
                    )
                    BiofitSecondaryButton(
                        text = "+ 10x 1min Forte",
                        tonal = true,
                        onClick = {
                            onCreatePreset(
                                "10x 1min Forte / 1min Leve",
                                StructuredWorkoutBuilders.buildRunningSteps(
                                    warmupMinutes = 5,
                                    repetitions = 10,
                                    workTargetType = IntervalTargetType.TIME,
                                    workTargetValue = 60,
                                    targetPaceSecondsPerKm = 260,
                                    paceToleranceSeconds = 8,
                                    restSeconds = 60,
                                    cooldownMinutes = 5,
                                ),
                            )
                        },
                    )
                }
            }
        }

        if (workouts.isEmpty()) {
            item(key = "run_intervals_empty") {
                BiofitEmptyState(
                    title = "Nenhum treino de tiros criado",
                    description = "Crie um treino personalizado ou use um modelo rápido acima para iniciar tiros com GPS e alertas por voz.",
                    iconRes = R.drawable.ic_run,
                    actionLabel = "Criar treino de tiros",
                    onActionClick = onCreateNew,
                )
            }
        } else {
            items(workouts, key = { it.id }) { workout ->
                val stepsFlow = remember(workout.id) {
                    repository.observeStructuredWorkoutSteps(workout.id)
                }
                val steps by stepsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val summary = remember(steps) {
                    StructuredWorkoutBuilders.summarizeSteps(steps, StructuredModality.CORRIDA)
                }

                BiofitCard(contentPadding = BiofitSpacing.md) {
                    Text(
                        text = workout.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BiofitPrimaryButton(
                            text = if (isTrackingActive) "Corrida ativa" else "Iniciar tiros",
                            enabled = !isTrackingActive && steps.isNotEmpty(),
                            onClick = {
                                val plan = IntervalWorkoutPlan.fromEntities(workout, steps)
                                onStartWorkout(plan)
                            },
                            leadingIconRes = R.drawable.ic_run,
                            modifier = Modifier.weight(1f),
                        )
                        BiofitTextButton(
                            text = "Editar",
                            onClick = { onEditWorkout(workout, steps) },
                        )
                        BiofitTextButton(
                            text = "Excluir",
                            onClick = { onDeleteWorkout(workout) },
                            contentColor = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StructuredRunWorkoutDialog(
    existingWorkout: StructuredWorkoutEntity?,
    existingSteps: List<StructuredWorkoutStepEntity>,
    onDismiss: () -> Unit,
    onSave: (StructuredWorkoutEntity, List<StructuredWorkoutStepEntity>) -> Unit,
) {
    val initialWarmup = existingSteps.firstOrNull {
        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.AQUECIMENTO
    }?.targetDurationSeconds?.div(60) ?: 5
    val initialWork = existingSteps.firstOrNull {
        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.TIRO
    }
    val initialRest = existingSteps.firstOrNull {
        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.DESCANSO
    }?.targetDurationSeconds ?: 60
    val initialCooldown = existingSteps.firstOrNull {
        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.DESAQUECIMENTO
    }?.targetDurationSeconds?.div(60) ?: 5

    var name by remember(existingWorkout) { mutableStateOf(existingWorkout?.name ?: "Tiros 8x 400m") }
    var warmupMinText by remember(existingWorkout) { mutableStateOf(initialWarmup.toString()) }
    var repsText by remember(existingWorkout) { mutableStateOf((initialWork?.repetitions ?: 8).toString()) }
    var targetType by remember(existingWorkout) {
        mutableStateOf(
            if (initialWork?.targetType == IntervalTargetType.TIME.name) {
                IntervalTargetType.TIME
            } else {
                IntervalTargetType.DISTANCE
            }
        )
    }
    var workValueText by remember(existingWorkout) {
        val defaultVal = if (targetType == IntervalTargetType.TIME) {
            initialWork?.targetDurationSeconds ?: 60
        } else {
            initialWork?.targetDistanceMeters ?: 400
        }
        mutableStateOf(defaultVal.toString())
    }
    val initPace = initialWork?.targetPaceSecondsPerUnit
    var paceMinText by remember(existingWorkout) { mutableStateOf(initPace?.div(60)?.toString() ?: "4") }
    var paceSecText by remember(existingWorkout) {
        mutableStateOf(initPace?.rem(60)?.let { String.format(Locale.US, "%02d", it) } ?: "15")
    }
    var toleranceText by remember(existingWorkout) {
        mutableStateOf((initialWork?.paceToleranceSeconds ?: existingWorkout?.defaultPaceToleranceSeconds ?: 5).toString())
    }
    var restSecText by remember(existingWorkout) { mutableStateOf(initialRest.toString()) }
    var cooldownMinText by remember(existingWorkout) { mutableStateOf(initialCooldown.toString()) }

    val parsedReps = repsText.trim().toIntOrNull()?.coerceIn(1, 50)
    val parsedWork = workValueText.trim().toIntOrNull()?.takeIf { it > 0 }
    val canSave = name.isNotBlank() && parsedReps != null && parsedWork != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingWorkout == null) "Novo treino de tiros" else "Editar treino de tiros",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Nome do treino",
                    placeholder = "Ex.: 8x 400m Pista",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = warmupMinText,
                        onValueChange = { warmupMinText = it.filter(Char::isDigit) },
                        label = "Aquec. (min)",
                        placeholder = "5",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = cooldownMinText,
                        onValueChange = { cooldownMinText = it.filter(Char::isDigit) },
                        label = "Desaq. (min)",
                        placeholder = "5",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = "Tipo do tiro",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    FilterChip(
                        selected = targetType == IntervalTargetType.DISTANCE,
                        onClick = {
                            if (targetType != IntervalTargetType.DISTANCE) {
                                targetType = IntervalTargetType.DISTANCE
                                workValueText = "400"
                            }
                        },
                        label = { Text("Distância (m)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                    FilterChip(
                        selected = targetType == IntervalTargetType.TIME,
                        onClick = {
                            if (targetType != IntervalTargetType.TIME) {
                                targetType = IntervalTargetType.TIME
                                workValueText = "60"
                            }
                        },
                        label = { Text("Tempo (s)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = repsText,
                        onValueChange = { repsText = it.filter(Char::isDigit) },
                        label = "Tiros (reps)",
                        placeholder = "8",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = workValueText,
                        onValueChange = { workValueText = it.filter(Char::isDigit) },
                        label = if (targetType == IntervalTargetType.DISTANCE) "Distância (m)" else "Tempo (s)",
                        placeholder = if (targetType == IntervalTargetType.DISTANCE) "400" else "60",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                BiofitTextField(
                    value = restSecText,
                    onValueChange = { restSecText = it.filter(Char::isDigit) },
                    label = "Descanso entre tiros (segundos)",
                    placeholder = "60",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )

                Text(
                    text = "Pace alvo por km (opcional — ativa alertas de voz)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = paceMinText,
                        onValueChange = { paceMinText = it.filter(Char::isDigit) },
                        label = "Min",
                        placeholder = "4",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = paceSecText,
                        onValueChange = { paceSecText = it.filter(Char::isDigit) },
                        label = "Seg",
                        placeholder = "15",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = toleranceText,
                        onValueChange = { toleranceText = it.filter(Char::isDigit) },
                        label = "± seg",
                        placeholder = "5",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = canSave,
                onClick = {
                    val tol = toleranceText.trim().toIntOrNull()?.coerceIn(0, 60) ?: 5
                    val targetPace = StructuredWorkoutFormatters.parseMinutesSeconds(paceMinText, paceSecText)
                    val workoutEntity = (existingWorkout ?: StructuredWorkoutEntity(
                        name = name.trim(),
                        modality = StructuredModality.CORRIDA.name,
                        restMode = IntervalRestMode.FIXED_REST.name,
                        defaultPaceToleranceSeconds = tol,
                    )).copy(
                        name = name.trim(),
                        defaultPaceToleranceSeconds = tol,
                    )
                    val steps = StructuredWorkoutBuilders.buildRunningSteps(
                        workoutId = workoutEntity.id,
                        warmupMinutes = warmupMinText.trim().toIntOrNull() ?: 0,
                        repetitions = parsedReps ?: 8,
                        workTargetType = targetType,
                        workTargetValue = parsedWork ?: 400,
                        targetPaceSecondsPerKm = targetPace,
                        paceToleranceSeconds = tol,
                        restSeconds = restSecText.trim().toIntOrNull() ?: 60,
                        cooldownMinutes = cooldownMinText.trim().toIntOrNull() ?: 0,
                    )
                    onSave(workoutEntity, steps)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun RunIntervalsAnalyticsOverviewCard(
    sessions: List<RunSessionEntity>,
    lapsBySessionId: Map<Long, List<StructuredWorkoutLapEntity>>,
    onOpenIntervalsTab: () -> Unit,
) {
    val sessionsWithLaps = remember(sessions, lapsBySessionId) {
        sessions.filter { !lapsBySessionId[it.id].isNullOrEmpty() }.take(6)
    }
    var selectedSessionId by remember(sessionsWithLaps) {
        mutableStateOf(sessionsWithLaps.firstOrNull()?.id)
    }
    val activeSession = remember(sessionsWithLaps, selectedSessionId) {
        sessionsWithLaps.firstOrNull { it.id == selectedSessionId } ?: sessionsWithLaps.firstOrNull()
    }
    val activeSummary = remember(activeSession, lapsBySessionId) {
        val laps = activeSession?.let { lapsBySessionId[it.id] }.orEmpty()
        IntervalChartsAnalytics.buildRunIntervalChartSummary(laps)
    }
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("dd/MM", Locale("pt", "BR")) }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Análise de tiros (Pace & Parciais)",
            subtitle = if (activeSession != null) {
                "Comparativo por intervalo com linha de pace alvo e splits da sessão."
            } else {
                "Execute um treino na aba Tiros para comparar pace alvo vs. realizado."
            },
            trailing = if (sessionsWithLaps.isEmpty()) {
                {
                    BiofitTextButton(
                        text = "Ver tiros",
                        onClick = onOpenIntervalsTab,
                    )
                }
            } else {
                null
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        if (activeSession == null || !activeSummary.hasChartData) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Ainda não há sessões de tiros com voltas gravadas. Inicie um treino intervalado na aba Tiros para ver o gráfico comparativo de pace e parciais aqui.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(BiofitSpacing.sm),
                )
            }
            return@BiofitCard
        }

        if (sessionsWithLaps.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sessionsWithLaps.forEach { session ->
                    val labelDate = Instant.ofEpochMilli(session.startedAt)
                        .atZone(ZoneId.systemDefault())
                        .format(shortDateFmt)
                    val titlePrefix = session.notes.substringBefore(" • ").trim().take(16)
                    val chipText = if (titlePrefix.isNotBlank()) "$labelDate • $titlePrefix" else labelDate
                    FilterChip(
                        selected = session.id == activeSession.id,
                        onClick = { selectedSessionId = session.id },
                        label = { Text(chipText, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        }

        RunIntervalPaceChartContent(
            summary = activeSummary,
            showSplitsTable = true,
        )
    }
}

@Composable
fun RunSessionLapsExpandableBlock(
    laps: List<StructuredWorkoutLapEntity>,
) {
    if (laps.isEmpty()) return
    var expanded by remember(laps) { mutableStateOf(false) }
    val summary = remember(laps) {
        IntervalChartsAnalytics.buildRunIntervalChartSummary(laps)
    }
    val workCount = remember(laps) {
        laps.count { IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.TIRO }
    }

    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = if (workCount > 0) "$workCount tiro(s) • ${laps.size} voltas" else "${laps.size} voltas",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        BiofitTextButton(
            text = if (expanded) "Ocultar gráfico e voltas" else "Gráfico e voltas",
            onClick = { expanded = !expanded },
        )
    }

    if (expanded) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        )
        RunIntervalPaceChartContent(
            summary = summary,
            showSplitsTable = true,
        )
    }
}
