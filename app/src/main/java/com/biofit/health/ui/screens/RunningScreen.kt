package com.biofit.health.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.RunTrainingType
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutLapEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.interval.IntervalWorkoutPlan
import com.biofit.health.running.CompletedRunDraft
import com.biofit.health.running.GpsSignalStatus
import com.biofit.health.running.RunMetricsCalculator
import com.biofit.health.running.RunTrackingService
import com.biofit.health.running.RunTrackingState
import com.biofit.health.running.StepCounterHelper
import com.biofit.health.running.StepSensorStatus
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val weekDaysShort = listOf(
    1 to "Seg",
    2 to "Ter",
    3 to "Qua",
    4 to "Qui",
    5 to "Sex",
    6 to "Sáb",
    7 to "Dom",
)

private val weekDaysFull = mapOf(
    1 to "Segunda-feira",
    2 to "Terça-feira",
    3 to "Quarta-feira",
    4 to "Quinta-feira",
    5 to "Sexta-feira",
    6 to "Sábado",
    7 to "Domingo",
)

@Composable
fun RunningScreen(
    repository: BiofitRepository,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val trackingState by RunTrackingService.state.collectAsStateWithLifecycle()
    val dailyStepGoal by repository.observeDailyStepGoal()
        .collectAsStateWithLifecycle(initialValue = BiofitRepository.DEFAULT_DAILY_STEP_GOAL)
    val runSessions by repository.observeRunSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allPlanEntries by repository.observeAllRunPlanEntries()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val structuredRunWorkouts by repository.observeStructuredWorkouts(StructuredModality.CORRIDA)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allRunLaps by repository.observeLapsByModality(StructuredModality.CORRIDA)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val lapsBySessionId = remember(allRunLaps) {
        allRunLaps.filter { it.runSessionId != null }.groupBy { it.runSessionId!! }
    }

    // 0 = Registrar, 1 = Tiros, 2 = Planner, 3 = Histórico
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val todayDayOfWeek = remember { LocalDate.now().dayOfWeek.value }
    var selectedPlanDay by rememberSaveable { mutableIntStateOf(todayDayOfWeek) }
    var voiceAlertsEnabled by rememberSaveable { mutableStateOf(true) }
    var pendingPlanToStart by remember { mutableStateOf<IntervalWorkoutPlan?>(null) }

    var showStructuredEditor by remember { mutableStateOf(false) }
    var editingStructuredWorkout by remember { mutableStateOf<StructuredWorkoutEntity?>(null) }
    var editingStructuredSteps by remember { mutableStateOf<List<StructuredWorkoutStepEntity>>(emptyList()) }
    var deletingStructuredWorkout by remember { mutableStateOf<StructuredWorkoutEntity?>(null) }

    var todaySteps by remember { mutableIntStateOf(0) }
    var stepPermissionDenied by remember { mutableStateOf(false) }
    var locationPermissionDenied by remember { mutableStateOf(false) }

    var showStepGoalDialog by remember { mutableStateOf(false) }
    var showAddPlanDialog by remember { mutableStateOf(false) }
    var editingPlanEntry by remember { mutableStateOf<RunPlanEntryEntity?>(null) }
    var deletingPlanEntry by remember { mutableStateOf<RunPlanEntryEntity?>(null) }
    var editingSessionNotes by remember { mutableStateOf<RunSessionEntity?>(null) }
    var deletingSession by remember { mutableStateOf<RunSessionEntity?>(null) }

    val stepHelper = remember(context, repository) {
        StepCounterHelper(
            context = context,
            repository = repository,
            scope = scope,
            onStepsUpdated = { steps -> todaySteps = steps },
        )
    }
    var stepSensorStatus by remember { mutableStateOf(stepHelper.getStatus()) }

    DisposableEffect(stepHelper, stepSensorStatus) {
        if (stepSensorStatus == StepSensorStatus.AVAILABLE) {
            stepHelper.startListening()
        }
        onDispose {
            stepHelper.stopListening()
        }
    }

    // Carrega passos salvos hoje mesmo antes do próximo passo físico
    LaunchedEffect(Unit) {
        val snap = repository.getStepSnapshot()
        if (snap.dateIso == LocalDate.now().toString()) {
            todaySteps = snap.savedTodaySteps
        }
    }

    val stepPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        stepSensorStatus = stepHelper.getStatus()
        stepPermissionDenied = !granted
        if (granted) {
            stepHelper.startListening()
        }
    }

    val runPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) {
            locationPermissionDenied = false
            val plan = pendingPlanToStart
            pendingPlanToStart = null
            if (plan != null) {
                RunTrackingService.startStructuredRun(context, plan, voiceEnabled = voiceAlertsEnabled)
                selectedTab = 0
            } else {
                RunTrackingService.startRun(context)
            }
        } else {
            pendingPlanToStart = null
            locationPermissionDenied = true
        }
    }

    val startRunWithPermissions: (IntervalWorkoutPlan?) -> Unit = { plan ->
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (fineGranted && notifGranted) {
            locationPermissionDenied = false
            if (plan != null) {
                RunTrackingService.startStructuredRun(context, plan, voiceEnabled = voiceAlertsEnabled)
                selectedTab = 0
            } else {
                RunTrackingService.startRun(context)
            }
        } else {
            pendingPlanToStart = plan
            val needed = buildList {
                if (!fineGranted) add(Manifest.permission.ACCESS_FINE_LOCATION)
                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            runPermissionsLauncher.launch(needed.toTypedArray())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm),
    ) {
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        // Abas principais da tela Corrida
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitTabPill(
                label = "Registrar",
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
            )
            BiofitTabPill(
                label = "Tiros (${structuredRunWorkouts.size})",
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
            )
            BiofitTabPill(
                label = "Planner",
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
            )
            BiofitTabPill(
                label = "Histórico",
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        when (selectedTab) {
            0 -> {
                val todayPlans = remember(allPlanEntries, todayDayOfWeek) {
                    allPlanEntries.filter { it.dayOfWeek == todayDayOfWeek }
                }
                RunTrackerTab(
                    trackingState = trackingState,
                    todaySteps = todaySteps,
                    dailyStepGoal = dailyStepGoal,
                    stepSensorStatus = stepSensorStatus,
                    stepPermissionDenied = stepPermissionDenied,
                    locationPermissionDenied = locationPermissionDenied,
                    todayPlans = todayPlans,
                    onRequestStepPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            stepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                    },
                    onEditStepGoal = { showStepGoalDialog = true },
                    onStartRun = { startRunWithPermissions(null) },
                    onOpenIntervalsTab = { selectedTab = 1 },
                    onSkipPhase = { RunTrackingService.skipCurrentPhase(context) },
                    onPauseResumeRun = { RunTrackingService.togglePauseResume(context) },
                    onFinishRun = { RunTrackingService.finishRun(context) },
                    onToggleTodayPlan = { entry, checked ->
                        scope.launch { repository.toggleRunPlanCompleted(entry.id, checked) }
                    },
                )
            }
            1 -> {
                RunIntervalsTab(
                    repository = repository,
                    workouts = structuredRunWorkouts,
                    voiceEnabled = voiceAlertsEnabled,
                    isTrackingActive = trackingState.isActive,
                    onToggleVoice = { voiceAlertsEnabled = it },
                    onStartWorkout = { plan -> startRunWithPermissions(plan) },
                    onCreateNew = {
                        editingStructuredWorkout = null
                        editingStructuredSteps = emptyList()
                        showStructuredEditor = true
                    },
                    onEditWorkout = { workout, steps ->
                        editingStructuredWorkout = workout
                        editingStructuredSteps = steps
                        showStructuredEditor = true
                    },
                    onDeleteWorkout = { deletingStructuredWorkout = it },
                    onCreatePreset = { presetName, presetSteps ->
                        scope.launch {
                            repository.saveStructuredWorkout(
                                workout = StructuredWorkoutEntity(
                                    name = presetName,
                                    modality = StructuredModality.CORRIDA.name,
                                ),
                                steps = presetSteps,
                            )
                        }
                    },
                )
            }
            2 -> {
                RunPlannerTab(
                    selectedDay = selectedPlanDay,
                    onSelectDay = { selectedPlanDay = it },
                    allEntries = allPlanEntries,
                    onAddPlan = { showAddPlanDialog = true },
                    onEditPlan = { editingPlanEntry = it },
                    onDeletePlan = { deletingPlanEntry = it },
                    onToggleCompleted = { entry, checked ->
                        scope.launch { repository.toggleRunPlanCompleted(entry.id, checked) }
                    },
                )
            }
            3 -> {
                RunHistoryTab(
                    sessions = runSessions,
                    lapsBySessionId = lapsBySessionId,
                    onEditNotes = { editingSessionNotes = it },
                    onDeleteSession = { deletingSession = it },
                    onGoToTracker = { selectedTab = 0 },
                    onOpenIntervalsTab = { selectedTab = 1 },
                )
            }
        }
    }

    // Diálogo de salvar corrida recém-concluída
    trackingState.pendingCompletedRun?.let { draft ->
        SaveCompletedRunDialog(
            draft = draft,
            onSave = { notes ->
                scope.launch {
                    val combinedNotes = buildString {
                        if (!draft.structuredWorkoutName.isNullOrBlank()) {
                            append(draft.structuredWorkoutName)
                            if (notes.isNotBlank()) append(" • ")
                        }
                        append(notes.trim())
                    }
                    repository.saveRunSessionWithLaps(
                        startedAt = draft.startedAt,
                        finishedAt = draft.finishedAt,
                        durationSeconds = draft.durationSeconds,
                        distanceMeters = draft.distanceMeters,
                        avgPaceSecondsPerKm = draft.avgPaceSecondsPerKm,
                        notes = combinedNotes,
                        workoutId = draft.structuredWorkoutId,
                        splits = draft.completedSplits,
                    )
                    RunTrackingService.consumeCompletedRunDraft()
                    selectedTab = 3
                }
            },
            onDiscard = {
                RunTrackingService.consumeCompletedRunDraft()
            },
        )
    }

    // Diálogo criar/editar treino estruturado de tiros
    if (showStructuredEditor) {
        StructuredRunWorkoutDialog(
            existingWorkout = editingStructuredWorkout,
            existingSteps = editingStructuredSteps,
            onDismiss = {
                showStructuredEditor = false
                editingStructuredWorkout = null
                editingStructuredSteps = emptyList()
            },
            onSave = { workout, steps ->
                scope.launch {
                    repository.saveStructuredWorkout(workout, steps)
                    showStructuredEditor = false
                    editingStructuredWorkout = null
                    editingStructuredSteps = emptyList()
                }
            },
        )
    }

    // Confirmação de exclusão de treino estruturado
    deletingStructuredWorkout?.let { workout ->
        AlertDialog(
            onDismissRequest = { deletingStructuredWorkout = null },
            title = { Text("Excluir treino de tiros?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Remover \"${workout.name}\"? O histórico de corridas já realizadas será mantido.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        scope.launch {
                            repository.deleteStructuredWorkout(workout.id)
                            deletingStructuredWorkout = null
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingStructuredWorkout = null })
            },
        )
    }

    // Diálogo de meta diária de passos
    if (showStepGoalDialog) {
        EditStepGoalDialog(
            currentGoal = dailyStepGoal,
            onDismiss = { showStepGoalDialog = false },
            onSave = { newGoal ->
                scope.launch {
                    repository.setDailyStepGoal(newGoal)
                    showStepGoalDialog = false
                }
            },
        )
    }

    // Diálogo de adicionar/editar treino planejado
    if (showAddPlanDialog || editingPlanEntry != null) {
        RunPlanEntryDialog(
            initialDayOfWeek = editingPlanEntry?.dayOfWeek ?: selectedPlanDay,
            existing = editingPlanEntry,
            onDismiss = {
                showAddPlanDialog = false
                editingPlanEntry = null
            },
            onSave = { day, type, title, distKm, durMin, notes ->
                scope.launch {
                    val current = editingPlanEntry
                    if (current == null) {
                        repository.addRunPlanEntry(
                            dayOfWeek = day,
                            runType = type,
                            title = title,
                            targetDistanceKm = distKm,
                            targetDurationMinutes = durMin,
                            notes = notes,
                        )
                    } else {
                        repository.updateRunPlanEntry(
                            current.copy(
                                dayOfWeek = day,
                                runType = type.name,
                                title = title,
                                targetDistanceKm = distKm,
                                targetDurationMinutes = durMin,
                                notes = notes,
                            )
                        )
                    }
                    selectedPlanDay = day
                    showAddPlanDialog = false
                    editingPlanEntry = null
                }
            },
        )
    }

    // Confirmação de exclusão do planner
    deletingPlanEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingPlanEntry = null },
            title = { Text("Excluir corrida planejada?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Remover \"${entry.title}\" do planner semanal?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        scope.launch {
                            repository.deleteRunPlanEntry(entry.id)
                            deletingPlanEntry = null
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(
                    text = "Cancelar",
                    onClick = { deletingPlanEntry = null },
                )
            },
        )
    }

    // Edição de notas de sessão do histórico
    editingSessionNotes?.let { session ->
        EditRunNotesDialog(
            initialNotes = session.notes,
            onDismiss = { editingSessionNotes = null },
            onSave = { newNotes ->
                scope.launch {
                    repository.updateRunSessionNotes(session.id, newNotes)
                    editingSessionNotes = null
                }
            },
        )
    }

    // Confirmação de exclusão de sessão do histórico
    deletingSession?.let { session ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            title = { Text("Excluir corrida do histórico?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Esta ação apaga permanentemente o registro de ${RunMetricsCalculator.formatDistanceKm(session.distanceMeters)} km (${RunMetricsCalculator.formatDuration(session.durationSeconds)}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        scope.launch {
                            repository.deleteRunSession(session.id)
                            deletingSession = null
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(
                    text = "Cancelar",
                    onClick = { deletingSession = null },
                )
            },
        )
    }
}

@Composable
private fun RunTrackerTab(
    trackingState: RunTrackingState,
    todaySteps: Int,
    dailyStepGoal: Int,
    stepSensorStatus: StepSensorStatus,
    stepPermissionDenied: Boolean,
    locationPermissionDenied: Boolean,
    todayPlans: List<RunPlanEntryEntity>,
    onRequestStepPermission: () -> Unit,
    onEditStepGoal: () -> Unit,
    onStartRun: () -> Unit,
    onOpenIntervalsTab: () -> Unit,
    onSkipPhase: () -> Unit,
    onPauseResumeRun: () -> Unit,
    onFinishRun: () -> Unit,
    onToggleTodayPlan: (RunPlanEntryEntity, Boolean) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = BiofitSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        // 1. Cartão de Passos do dia
        item {
            DailyStepsCard(
                steps = todaySteps,
                goal = dailyStepGoal,
                sensorStatus = stepSensorStatus,
                permissionDenied = stepPermissionDenied,
                onRequestPermission = onRequestStepPermission,
                onEditGoal = onEditStepGoal,
            )
        }

        // 2. Cartão de Corrida por GPS (offline, com tela apagada)
        item {
            GpsRunTrackerCard(
                state = trackingState,
                locationPermissionDenied = locationPermissionDenied,
                onStart = onStartRun,
                onOpenIntervalsTab = onOpenIntervalsTab,
                onSkipPhase = onSkipPhase,
                onPauseResume = onPauseResumeRun,
                onFinish = onFinishRun,
            )
        }

        // 3. Corridas planejadas para hoje (se houver)
        if (todayPlans.isNotEmpty()) {
            item {
                BiofitCard(contentPadding = BiofitSpacing.md) {
                    BiofitSectionHeader(
                        title = "Planejado para hoje",
                        subtitle = weekDaysFull[LocalDate.now().dayOfWeek.value].orEmpty(),
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    todayPlans.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = entry.isCompleted,
                                onCheckedChange = { onToggleTodayPlan(entry, it) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.primary,
                                    checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                            Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (entry.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                )
                                val targetSummary = formatPlanTargetSummary(entry)
                                if (targetSummary.isNotBlank()) {
                                    Text(
                                        text = targetSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (idx < todayPlans.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyStepsCard(
    steps: Int,
    goal: Int,
    sensorStatus: StepSensorStatus,
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
    onEditGoal: () -> Unit,
) {
    val progress = remember(steps, goal) {
        RunMetricsCalculator.calculateStepProgress(steps, goal)
    }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Passos do dia",
            subtitle = when (sensorStatus) {
                StepSensorStatus.AVAILABLE -> "Sensor nativo do aparelho"
                StepSensorStatus.PERMISSION_REQUIRED -> "Permissão de atividade física pendente"
                StepSensorStatus.UNAVAILABLE -> "Sensor de passos indisponível neste aparelho"
            },
            trailing = {
                BiofitTextButton(
                    text = "Meta",
                    onClick = onEditGoal,
                )
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        when (sensorStatus) {
            StepSensorStatus.AVAILABLE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = String.format(Locale("pt", "BR"), "%,d", progress.steps),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "de ${String.format(Locale("pt", "BR"), "%,d", progress.goal)} (${progress.percentage}%)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                Text(
                    text = if (progress.isGoalReached) {
                        "Meta diária atingida!"
                    } else {
                        "Faltam ${String.format(Locale("pt", "BR"), "%,d", progress.remainingSteps)} passos para sua meta."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            StepSensorStatus.PERMISSION_REQUIRED -> {
                Text(
                    text = if (permissionDenied) {
                        "A permissão de atividade física foi negada. O app precisa dela apenas para ler o contador nativo de passos do celular, 100% offline."
                    } else {
                        "Ative a permissão de atividade física para acompanhar seus passos do dia usando o sensor nativo do aparelho."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                BiofitSecondaryButton(
                    text = "Ativar contagem de passos",
                    onClick = onRequestPermission,
                    tonal = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            StepSensorStatus.UNAVAILABLE -> {
                Text(
                    text = "Este aparelho não possui sensor físico de contagem de passos (TYPE_STEP_COUNTER). Você ainda pode registrar suas corridas e caminhadas pelo GPS abaixo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GpsRunTrackerCard(
    state: RunTrackingState,
    locationPermissionDenied: Boolean,
    onStart: () -> Unit,
    onOpenIntervalsTab: () -> Unit,
    onSkipPhase: () -> Unit,
    onPauseResume: () -> Unit,
    onFinish: () -> Unit,
) {
    BiofitCard(contentPadding = BiofitSpacing.md) {
        val statusText = when {
            state.gpsStatus == GpsSignalStatus.LOCKED && state.lastAccuracyMeters != null -> {
                "GPS ativo (±${state.lastAccuracyMeters.toInt()} m)"
            }
            else -> state.gpsStatus.labelPt
        }

        BiofitSectionHeader(
            title = "Corrida por GPS",
            subtitle = "Offline • continua com a tela apagada",
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (state.gpsStatus == GpsSignalStatus.LOCKED) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = if (state.gpsStatus == GpsSignalStatus.LOCKED) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        // Painel ativo de treino estruturado de tiros (se houver)
        state.intervalState?.let { intervalSt ->
            ActiveIntervalRunPanel(
                planName = state.activePlanName,
                intervalState = intervalSt,
                voiceEnabled = state.voiceEnabled,
                onSkipPhase = onSkipPhase,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.md))
        }

        // Tempo em destaque grande
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "TEMPO",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = RunMetricsCalculator.formatDuration(state.elapsedSeconds),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        // Distância (km) e Ritmo (min/km) lado a lado em números grandes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
        ) {
            MetricBigBlock(
                label = "Distância",
                value = RunMetricsCalculator.formatDistanceKm(state.distanceMeters),
                unit = "km",
                highlight = state.isActive,
                modifier = Modifier.weight(1f),
            )
            MetricBigBlock(
                label = "Ritmo",
                value = RunMetricsCalculator.formatPace(state.paceSecondsPerKm).removeSuffix(" /km"),
                unit = "min/km",
                highlight = false,
                modifier = Modifier.weight(1f),
            )
        }

        if (locationPermissionDenied || state.gpsStatus == GpsSignalStatus.NO_PERMISSION) {
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "A permissão de localização precisa (GPS) é necessária apenas para calcular sua distância e ritmo durante a corrida. Nenhum dado sai do aparelho.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(BiofitSpacing.sm),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        // Controles: Iniciar, Pausar/Retomar e Terminar
        if (!state.isActive) {
            BiofitPrimaryButton(
                text = "Iniciar corrida livre",
                onClick = onStart,
                leadingIconRes = R.drawable.ic_run,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            BiofitSecondaryButton(
                text = "Treino de tiros (GPS + Voz)",
                onClick = onOpenIntervalsTab,
                tonal = true,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
            ) {
                BiofitSecondaryButton(
                    text = if (state.isPaused) "Retomar" else "Pausar",
                    onClick = onPauseResume,
                    tonal = state.isPaused,
                    modifier = Modifier.weight(1f),
                )
                BiofitPrimaryButton(
                    text = "Terminar",
                    onClick = onFinish,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MetricBigBlock(
    label: String,
    value: String,
    unit: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (highlight) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(BiofitSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlight) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = if (highlight) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlight) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun RunPlannerTab(
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    allEntries: List<RunPlanEntryEntity>,
    onAddPlan: () -> Unit,
    onEditPlan: (RunPlanEntryEntity) -> Unit,
    onDeletePlan: (RunPlanEntryEntity) -> Unit,
    onToggleCompleted: (RunPlanEntryEntity, Boolean) -> Unit,
) {
    val dayEntries = remember(allEntries, selectedDay) {
        allEntries.filter { it.dayOfWeek == selectedDay }
    }
    val completedCount = remember(allEntries) { allEntries.count { it.isCompleted } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = BiofitSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Planner semanal",
                    subtitle = "$completedCount de ${allEntries.size} corridas concluídas na semana",
                    trailing = {
                        BiofitPrimaryButton(
                            text = "Planejar",
                            onClick = onAddPlan,
                            leadingIconRes = R.drawable.ic_add,
                        )
                    },
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    weekDaysShort.forEach { (dayNum, label) ->
                        val countForDay = allEntries.count { it.dayOfWeek == dayNum }
                        val chipLabel = if (countForDay > 0) "$label ($countForDay)" else label
                        FilterChip(
                            selected = selectedDay == dayNum,
                            onClick = { onSelectDay(dayNum) },
                            label = {
                                Text(
                                    text = chipLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }
        }

        if (dayEntries.isEmpty()) {
            item {
                BiofitEmptyState(
                    title = "Nenhuma corrida planejada para ${weekDaysFull[selectedDay]}",
                    description = "Monte sua semana com rodagens, tiros, longões ou caminhadas leves.",
                    iconRes = R.drawable.ic_run,
                    actionLabel = "Adicionar ao planner",
                    onActionClick = onAddPlan,
                )
            }
        } else {
            items(dayEntries, key = { it.id }) { entry ->
                val runType = RunTrainingType.fromName(entry.runType)
                BiofitCard(contentPadding = BiofitSpacing.md) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = entry.isCompleted,
                            onCheckedChange = { onToggleCompleted(entry, it) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                        Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = runType.labelPt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (entry.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            )
                            val target = formatPlanTargetSummary(entry)
                            if (target.isNotBlank()) {
                                Text(
                                    text = target,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        BiofitTextButton(
                            text = "Editar",
                            onClick = { onEditPlan(entry) },
                        )
                        BiofitTextButton(
                            text = "Excluir",
                            onClick = { onDeletePlan(entry) },
                            contentColor = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RunHistoryTab(
    sessions: List<RunSessionEntity>,
    lapsBySessionId: Map<Long, List<StructuredWorkoutLapEntity>>,
    onEditNotes: (RunSessionEntity) -> Unit,
    onDeleteSession: (RunSessionEntity) -> Unit,
    onGoToTracker: () -> Unit,
    onOpenIntervalsTab: () -> Unit,
) {
    val totalKm = remember(sessions) { sessions.sumOf { it.distanceMeters } / 1000.0 }
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("dd/MM/yyyy • HH:mm", Locale("pt", "BR"))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = BiofitSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        if (sessions.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                ) {
                    BiofitStatCard(
                        title = "Corridas",
                        value = sessions.size.toString(),
                        subtitle = "Registradas",
                        modifier = Modifier.weight(1f),
                    )
                    BiofitStatCard(
                        title = "Distância total",
                        value = String.format(Locale("pt", "BR"), "%.1f km", totalKm),
                        subtitle = "Acumulado",
                        highlight = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "run_intervals_analytics_card") {
            RunIntervalsAnalyticsOverviewCard(
                sessions = sessions,
                lapsBySessionId = lapsBySessionId,
                onOpenIntervalsTab = onOpenIntervalsTab,
            )
        }

        if (sessions.isEmpty()) {
            item {
                BiofitEmptyState(
                    title = "Nenhuma corrida registrada ainda",
                    description = "Inicie sua primeira corrida ou caminhada por GPS para acompanhar tempo, distância e ritmo.",
                    iconRes = R.drawable.ic_run,
                    actionLabel = "Ir para o rastreador",
                    onActionClick = onGoToTracker,
                )
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                val dateLabel = remember(session.startedAt) {
                    Instant.ofEpochMilli(session.startedAt)
                        .atZone(ZoneId.systemDefault())
                        .format(dateFormatter)
                }

                BiofitCard(contentPadding = BiofitSpacing.md) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "${RunMetricsCalculator.formatDistanceKm(session.distanceMeters)} km",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Distância",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = RunMetricsCalculator.formatDuration(session.durationSeconds),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Tempo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = RunMetricsCalculator.formatPace(session.avgPaceSecondsPerKm),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Ritmo médio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (session.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Text(
                            text = session.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    RunSessionLapsExpandableBlock(
                        laps = lapsBySessionId[session.id].orEmpty(),
                    )

                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        BiofitTextButton(
                            text = if (session.notes.isBlank()) "Adicionar nota" else "Editar nota",
                            onClick = { onEditNotes(session) },
                        )
                        BiofitTextButton(
                            text = "Excluir",
                            onClick = { onDeleteSession(session) },
                            contentColor = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveCompletedRunDialog(
    draft: CompletedRunDraft,
    onSave: (String) -> Unit,
    onDiscard: () -> Unit,
) {
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Corrida finalizada", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm)) {
                val splitsLine = if (draft.completedSplits.isNotEmpty()) {
                    "\nVoltas gravadas: ${draft.completedSplits.size} (${draft.structuredWorkoutName ?: "Treino de tiros"})"
                } else {
                    ""
                }
                Text(
                    text = "Distância: ${RunMetricsCalculator.formatDistanceKm(draft.distanceMeters)} km\n" +
                        "Tempo: ${RunMetricsCalculator.formatDuration(draft.durationSeconds)}\n" +
                        "Ritmo médio: ${RunMetricsCalculator.formatPace(draft.avgPaceSecondsPerKm)}$splitsLine",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notas (opcional)",
                    placeholder = "Ex.: terreno plano, sensação leve...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = { onSave(notes) },
            )
        },
        dismissButton = {
            BiofitTextButton(
                text = "Descartar",
                onClick = onDiscard,
                contentColor = MaterialTheme.colorScheme.error,
            )
        },
    )
}

@Composable
private fun EditStepGoalDialog(
    currentGoal: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    var goalText by remember { mutableStateOf(currentGoal.toString()) }
    val parsed = goalText.trim().toIntOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Meta diária de passos", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Defina sua meta pessoal de passos por dia (entre 500 e 100.000).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BiofitTextField(
                    value = goalText,
                    onValueChange = { input -> goalText = input.filter { it.isDigit() } },
                    label = "Meta de passos",
                    placeholder = "8000",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = parsed != null && parsed in 500..100_000,
                onClick = { parsed?.let(onSave) },
            )
        },
        dismissButton = {
            BiofitTextButton(
                text = "Cancelar",
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun RunPlanEntryDialog(
    initialDayOfWeek: Int,
    existing: RunPlanEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (Int, RunTrainingType, String, Double?, Int?, String) -> Unit,
) {
    var selectedDay by remember { mutableIntStateOf(initialDayOfWeek) }
    var selectedType by remember {
        mutableStateOf(RunTrainingType.fromName(existing?.runType))
    }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var distanceText by remember {
        mutableStateOf(existing?.targetDistanceKm?.toString().orEmpty())
    }
    var durationText by remember {
        mutableStateOf(existing?.targetDurationMinutes?.toString().orEmpty())
    }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Planejar corrida" else "Editar corrida planejada",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                Text(
                    text = "Dia da semana",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    weekDaysShort.forEach { (dayNum, label) ->
                        FilterChip(
                            selected = selectedDay == dayNum,
                            onClick = { selectedDay = dayNum },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                Text(
                    text = "Tipo de treino",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RunTrainingType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                BiofitTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Título (opcional)",
                    placeholder = selectedType.labelPt,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = distanceText,
                        onValueChange = { distanceText = it },
                        label = "Meta (km)",
                        placeholder = "5.0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = durationText,
                        onValueChange = { input -> durationText = input.filter { it.isDigit() } },
                        label = "Meta (min)",
                        placeholder = "30",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notas (opcional)",
                    placeholder = "Ex.: zona 2, aquecer 5 min...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = {
                    val distKm = distanceText.trim().replace(',', '.').toDoubleOrNull()
                    val durMin = durationText.trim().toIntOrNull()
                    onSave(selectedDay, selectedType, title, distKm, durMin, notes)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(
                text = "Cancelar",
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun EditRunNotesDialog(
    initialNotes: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notas da corrida", style = MaterialTheme.typography.titleLarge) },
        text = {
            BiofitTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Observações",
                placeholder = "Como foi o treino, clima, percurso...",
                singleLine = false,
                minLines = 3,
                maxLines = 5,
            )
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = { onSave(notes) },
            )
        },
        dismissButton = {
            BiofitTextButton(
                text = "Cancelar",
                onClick = onDismiss,
            )
        },
    )
}

private fun formatPlanTargetSummary(entry: RunPlanEntryEntity): String {
    val parts = buildList {
        entry.targetDistanceKm?.let {
            add(String.format(Locale("pt", "BR"), "%.1f km", it))
        }
        entry.targetDurationMinutes?.let {
            add("$it min")
        }
    }
    return parts.joinToString(" • ")
}
