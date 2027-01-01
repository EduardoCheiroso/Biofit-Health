package com.biofit.health.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.AppSettingsState
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.MuscleVolumeEntry
import com.biofit.health.data.PersonalRecordHit
import com.biofit.health.data.ProgressionSuggestion
import com.biofit.health.data.ProgressionSuggestionEngine
import com.biofit.health.data.ProgressionSuggestionType
import com.biofit.health.data.WorkoutAnalyticsCalculator
import com.biofit.health.data.WorkoutChangeScope
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.PreviousSetSummary
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSessionEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import com.biofit.health.data.formatSetMetric
import com.biofit.health.timer.RestTimerService
import com.biofit.health.timer.RestTimerState
import com.biofit.health.timer.WorkoutTimerMode
import com.biofit.health.timer.WorkoutTimerService
import com.biofit.health.timer.WorkoutTimerState
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class PostWorkoutSummary(
    val workoutName: String,
    val totalCompletedWorkingSets: Int,
    val muscleVolume: List<MuscleVolumeEntry>,
)

private sealed interface PendingStructureAction {
    data class AddExercise(val exerciseId: Long) : PendingStructureAction
    data class ReplaceExercise(val workoutExerciseId: Long, val newExerciseId: Long) : PendingStructureAction
    data class MoveExercise(val workoutExerciseId: Long, val moveUp: Boolean) : PendingStructureAction
    data class RemoveExercise(val workoutExerciseId: Long) : PendingStructureAction
}

@Composable
fun ActiveWorkoutScreen(
    session: WorkoutSessionEntity,
    repository: BiofitRepository,
    allExercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    onOpenTimer: () -> Unit = {},
    onWorkoutFinished: (PostWorkoutSummary) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exercises by repository.observeSessionExercises(session.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allSets by repository.observeSessionSets(session.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)
    val appSettings by repository.observeAppSettings()
        .collectAsStateWithLifecycle(initialValue = AppSettingsState())
    val timerState by RestTimerService.state.collectAsStateWithLifecycle()
    val workoutTimerState by WorkoutTimerService.state.collectAsStateWithLifecycle()

    // Estação 7B: mantém a tela acesa durante o treino quando ativado nas Configurações
    DisposableEffect(context, appSettings.keepScreenOnDuringWorkout) {
        val window = (context as? Activity)?.window
        if (appSettings.keepScreenOnDuringWorkout) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val setsByExercise = remember(allSets) { allSets.groupBy { it.workoutExerciseId } }
    val completedSetsCount = remember(allSets) { allSets.count { it.isCompleted } }

    var showAddExercisePicker by remember { mutableStateOf(false) }
    var showCreateCustomForSession by remember { mutableStateOf(false) }
    var replacingWorkoutExerciseId by remember { mutableStateOf<Long?>(null) }
    var pendingScopeAction by remember { mutableStateOf<PendingStructureAction?>(null) }

    var showDiscardDialog by remember { mutableStateOf(false) }
    var showEmptyFinishDialog by remember { mutableStateOf(false) }
    var showFinishRecoveryDialog by remember { mutableStateOf(false) }
    var activePrBanner by remember { mutableStateOf<PersonalRecordHit?>(null) }

    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        pendingPermissionAction?.invoke()
        pendingPermissionAction = null
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingPermissionAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        action()
    }

    fun startRestTimerSafely(seconds: Int, exerciseName: String) {
        if (seconds <= 0) return
        runWithNotificationPermission {
            RestTimerService.start(context, seconds, exerciseName)
        }
    }

    fun startIsometricTimerSafely(
        setId: Long,
        workoutExerciseId: Long,
        exerciseName: String,
        setNumber: Int,
    ) {
        runWithNotificationPermission {
            WorkoutTimerService.startIsometric(
                context = context,
                setId = setId,
                workoutExerciseId = workoutExerciseId,
                exerciseName = exerciseName,
                setNumber = setNumber,
            )
        }
    }

    // Consome o resultado do cronômetro de isometria ao concluir/parar
    LaunchedEffect(workoutTimerState.completedIsometric?.completedAtMs) {
        val result = workoutTimerState.completedIsometric ?: return@LaunchedEffect
        WorkoutTimerService.consumeCompletedIsometric()
        val prHit = repository.setWorkoutSetCompleted(
            setId = result.target.setId,
            completed = true,
            weightKg = null,
            assistanceKg = null,
            reps = null,
            durationSeconds = result.durationSeconds,
            displayUnit = weightUnit,
        )
        if (prHit != null) {
            activePrBanner = prHit
        }
        val targetExercise = exercises.firstOrNull { it.id == result.target.workoutExerciseId }
        if (targetExercise != null && targetExercise.restSeconds > 0) {
            startRestTimerSafely(targetExercise.restSeconds, targetExercise.exerciseNameSnapshot)
        }
    }

    fun executeStructureAction(action: PendingStructureAction, changeScope: WorkoutChangeScope) {
        scope.launch {
            when (action) {
                is PendingStructureAction.AddExercise -> {
                    repository.addExerciseToActiveSession(session.id, action.exerciseId, changeScope)
                }
                is PendingStructureAction.ReplaceExercise -> {
                    repository.replaceExerciseInActiveSession(
                        sessionId = session.id,
                        workoutExerciseId = action.workoutExerciseId,
                        newExerciseId = action.newExerciseId,
                        scope = changeScope,
                    )
                }
                is PendingStructureAction.MoveExercise -> {
                    repository.moveWorkoutExercise(
                        sessionId = session.id,
                        workoutExerciseId = action.workoutExerciseId,
                        moveUp = action.moveUp,
                        scope = changeScope,
                    )
                }
                is PendingStructureAction.RemoveExercise -> {
                    repository.removeWorkoutExercise(
                        sessionId = session.id,
                        workoutExerciseId = action.workoutExerciseId,
                        scope = changeScope,
                    )
                }
            }
        }
    }

    fun requestStructureAction(action: PendingStructureAction) {
        if (session.routineId != null) {
            pendingScopeAction = action
        } else {
            executeStructureAction(action, WorkoutChangeScope.ONLY_TODAY)
        }
    }

    LaunchedEffect(activePrBanner) {
        if (activePrBanner != null) {
            delay(4200L)
            activePrBanner = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = BiofitSpacing.sm),
        ) {
            // Cabeçalho do treino ativo
            BiofitCard(contentPadding = BiofitSpacing.sm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.routineNameSnapshot,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$completedSetsCount/${allSets.size} séries concluídas • Salvo automaticamente",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                        FilterChip(
                            selected = weightUnit == WeightUnit.KG,
                            onClick = { scope.launch { repository.setWeightUnit(WeightUnit.KG) } },
                            label = { Text("kg") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                        FilterChip(
                            selected = weightUnit == WeightUnit.LB,
                            onClick = { scope.launch { repository.setWeightUnit(WeightUnit.LB) } },
                            label = { Text("lb") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitPrimaryButton(
                        text = "Concluir treino",
                        onClick = {
                            if (completedSetsCount == 0) {
                                showEmptyFinishDialog = true
                            } else {
                                showFinishRecoveryDialog = true
                            }
                        },
                        leadingIconRes = R.drawable.ic_check,
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = "Descartar",
                        onClick = { showDiscardDialog = true },
                    )
                }
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.xs))

            // Barra do cronômetro de descanso + atalho para o Cronômetro completo
            RestTimerBar(
                state = timerState,
                onStartPreset = { sec -> startRestTimerSafely(sec, session.routineNameSnapshot) },
                onAdjust = { delta -> RestTimerService.adjust(context, delta) },
                onStop = { RestTimerService.stop(context) },
                onOpenTimer = onOpenTimer,
            )

            // Painel ativo de cronômetro de isometria (para exercícios TIME_SECONDS)
            if (workoutTimerState.mode == WorkoutTimerMode.ISOMETRIC && workoutTimerState.isometricTarget != null) {
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                IsometricTimerBanner(
                    state = workoutTimerState,
                    onPauseResume = { WorkoutTimerService.togglePauseResume(context) },
                    onFinishAndSave = { WorkoutTimerService.finishIsometric(context) },
                    onCancel = { WorkoutTimerService.stop(context) },
                )
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.xs))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                if (exercises.isEmpty()) {
                    item(key = "empty_workout") {
                        BiofitEmptyState(
                            title = "Nenhum exercício no treino ainda",
                            description = "Toque no botão abaixo para adicionar exercícios do catálogo (musculação ou calistenia) ou criar um próprio.",
                            iconRes = R.drawable.ic_workout,
                            actionLabel = "Adicionar exercício",
                            onActionClick = { showAddExercisePicker = true },
                        )
                    }
                } else {
                    itemsIndexed(exercises, key = { _, ex -> ex.id }) { index, workoutEx ->
                        val exSets = setsByExercise[workoutEx.id].orEmpty()
                        ActiveExerciseCard(
                            index = index,
                            totalCount = exercises.size,
                            sessionId = session.id,
                            workoutExercise = workoutEx,
                            sets = exSets,
                            weightUnit = weightUnit,
                            repository = repository,
                            onStartRest = { sec -> startRestTimerSafely(sec, workoutEx.exerciseNameSnapshot) },
                            activeIsometricSetId = if (workoutTimerState.mode == WorkoutTimerMode.ISOMETRIC) {
                                workoutTimerState.isometricTarget?.setId
                            } else {
                                null
                            },
                            onStartIsometric = { setItem ->
                                startIsometricTimerSafely(
                                    setId = setItem.id,
                                    workoutExerciseId = workoutEx.id,
                                    exerciseName = workoutEx.exerciseNameSnapshot,
                                    setNumber = setItem.setNumber,
                                )
                            },
                            onRecordHit = { hit -> activePrBanner = hit },
                            onMoveUp = {
                                requestStructureAction(
                                    PendingStructureAction.MoveExercise(workoutEx.id, moveUp = true)
                                )
                            },
                            onMoveDown = {
                                requestStructureAction(
                                    PendingStructureAction.MoveExercise(workoutEx.id, moveUp = false)
                                )
                            },
                            onReplace = { replacingWorkoutExerciseId = workoutEx.id },
                            onRemove = {
                                requestStructureAction(
                                    PendingStructureAction.RemoveExercise(workoutEx.id)
                                )
                            },
                        )
                    }
                }

                item(key = "add_exercise_btn") {
                    BiofitSecondaryButton(
                        text = "Adicionar exercício ao treino",
                        onClick = { showAddExercisePicker = true },
                        leadingIconRes = R.drawable.ic_add,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Microanimação de celebração no canto superior direito: "Novo recorde!"
        AnimatedVisibility(
            visible = activePrBanner != null,
            enter = slideInVertically(
                initialOffsetY = { -it / 2 },
                animationSpec = tween(durationMillis = 220),
            ) + scaleIn(
                initialScale = 0.9f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = slideOutVertically(
                targetOffsetY = { -it / 2 },
                animationSpec = tween(durationMillis = 180),
            ) + scaleOut(targetScale = 0.94f, animationSpec = tween(durationMillis = 180)) +
                fadeOut(animationSpec = tween(durationMillis = 160)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = BiofitSpacing.xs, end = BiofitSpacing.sm),
        ) {
            activePrBanner?.let { hit ->
                NewRecordToastBanner(
                    hit = hit,
                    onDismiss = { activePrBanner = null },
                )
            }
        }
    }

    if (showAddExercisePicker) {
        ExercisePickerDialog(
            exercises = allExercises,
            muscleGroups = muscleGroups,
            onDismiss = { showAddExercisePicker = false },
            onSelectExercise = { ex ->
                showAddExercisePicker = false
                requestStructureAction(PendingStructureAction.AddExercise(ex.id))
            },
            onCreateCustomExercise = {
                showAddExercisePicker = false
                showCreateCustomForSession = true
            },
        )
    }

    if (showCreateCustomForSession) {
        ExerciseFormDialog(
            title = "Novo exercício próprio",
            muscleGroups = muscleGroups,
            onDismiss = { showCreateCustomForSession = false },
            onConfirm = { form ->
                showCreateCustomForSession = false
                scope.launch {
                    val newId = repository.createCustomExercise(
                        namePt = form.namePt,
                        nameEn = form.nameEn,
                        primaryMuscleGroupId = form.primaryMuscleGroupId,
                        equipmentPt = form.equipmentPt,
                        trackingType = form.trackingType,
                        minIncrementKg = form.minIncrementKg,
                        instructions = form.instructions,
                        secondaryMusclesPt = form.secondaryMusclesPt,
                        technicalNotes = form.technicalNotes,
                        tags = form.tags,
                        isFavorite = form.isFavorite,
                    )
                    requestStructureAction(PendingStructureAction.AddExercise(newId))
                }
            },
        )
    }

    replacingWorkoutExerciseId?.let { targetWeId ->
        ExercisePickerDialog(
            exercises = allExercises,
            muscleGroups = muscleGroups,
            onDismiss = { replacingWorkoutExerciseId = null },
            onSelectExercise = { ex ->
                replacingWorkoutExerciseId = null
                requestStructureAction(PendingStructureAction.ReplaceExercise(targetWeId, ex.id))
            },
            onCreateCustomExercise = {
                replacingWorkoutExerciseId = null
            },
            showCreateButton = false,
        )
    }

    pendingScopeAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingScopeAction = null },
            title = { Text("Aplicar alteração na rotina?") },
            text = {
                Text(
                    "Você alterou a estrutura de \"${session.routineNameSnapshot}\". Essa mudança vale só para o treino de hoje ou também atualiza a rotina salva?"
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Atualizar rotina",
                    onClick = {
                        pendingScopeAction = null
                        executeStructureAction(action, WorkoutChangeScope.UPDATE_SAVED_ROUTINE)
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(
                    text = "Só hoje",
                    onClick = {
                        pendingScopeAction = null
                        executeStructureAction(action, WorkoutChangeScope.ONLY_TODAY)
                    },
                )
            },
        )
    }

    if (showFinishRecoveryDialog) {
        var updateRoutineOnFinish by remember(session.id) { mutableStateOf(false) }
        val finishScope = if (updateRoutineOnFinish && session.routineId != null) {
            WorkoutChangeScope.UPDATE_SAVED_ROUTINE
        } else {
            WorkoutChangeScope.ONLY_TODAY
        }
        fun buildPostWorkoutSummary(): PostWorkoutSummary {
            val sessionVolume = WorkoutAnalyticsCalculator.calculateSessionMuscleVolume(
                exercises = exercises,
                sets = allSets,
                allExercises = allExercises,
            )
            return PostWorkoutSummary(
                workoutName = session.routineNameSnapshot,
                totalCompletedWorkingSets = sessionVolume.sumOf { it.workingSets },
                muscleVolume = sessionVolume,
            )
        }
        RecoveryCheckInDialog(
            showUpdateRoutineOption = session.routineId != null,
            updateRoutineChecked = updateRoutineOnFinish,
            onUpdateRoutineCheckedChange = { updateRoutineOnFinish = it },
            onSkip = {
                val postSummary = buildPostWorkoutSummary()
                showFinishRecoveryDialog = false
                RestTimerService.stop(context)
                if (workoutTimerState.mode == WorkoutTimerMode.ISOMETRIC) {
                    WorkoutTimerService.stop(context)
                }
                scope.launch {
                    repository.finishSession(
                        sessionId = session.id,
                        routineUpdateScope = finishScope,
                    )
                    onWorkoutFinished(postSummary)
                }
            },
            onSave = { painArea, painIntensity, sleepQuality, fatigueLevel, notes ->
                val postSummary = buildPostWorkoutSummary()
                showFinishRecoveryDialog = false
                RestTimerService.stop(context)
                if (workoutTimerState.mode == WorkoutTimerMode.ISOMETRIC) {
                    WorkoutTimerService.stop(context)
                }
                scope.launch {
                    repository.saveRecoveryLog(
                        sessionId = session.id,
                        painArea = painArea,
                        painIntensity = painIntensity,
                        sleepQuality = sleepQuality,
                        fatigueLevel = fatigueLevel,
                        notes = notes,
                    )
                    repository.finishSession(
                        sessionId = session.id,
                        routineUpdateScope = finishScope,
                    )
                    onWorkoutFinished(postSummary)
                }
            },
        )
    }

    if (showEmptyFinishDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyFinishDialog = false },
            title = { Text("Concluir sem séries marcadas?") },
            text = {
                Text("Você ainda não marcou nenhuma série como concluída. Deseja finalizar mesmo assim ou continuar treinando?")
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Concluir mesmo assim",
                    onClick = {
                        showEmptyFinishDialog = false
                        RestTimerService.stop(context)
                        if (workoutTimerState.mode == WorkoutTimerMode.ISOMETRIC) {
                            WorkoutTimerService.stop(context)
                        }
                        scope.launch { repository.finishSession(session.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Continuar", onClick = { showEmptyFinishDialog = false })
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Descartar treino em andamento?") },
            text = {
                Text("Todas as séries anotadas nesta sessão serão removidas. Rotinas salvas e treinos antigos não serão afetados.")
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Descartar",
                    onClick = {
                        showDiscardDialog = false
                        RestTimerService.stop(context)
                        if (workoutTimerState.mode == WorkoutTimerMode.ISOMETRIC) {
                            WorkoutTimerService.stop(context)
                        }
                        scope.launch { repository.discardSession(session.id) }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { showDiscardDialog = false })
            },
        )
    }
}

@Composable
private fun NewRecordToastBanner(
    hit: PersonalRecordHit,
    onDismiss: () -> Unit,
) {
    val trophyScale = remember(hit) { Animatable(0.82f) }
    LaunchedEffect(hit) {
        trophyScale.animateTo(
            targetValue = 1.18f,
            animationSpec = tween(durationMillis = 150),
        )
        trophyScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    Surface(
        onClick = onDismiss,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(max = 296.dp),
    ) {
        Row(
            modifier = Modifier.padding(BiofitSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_records),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .size(28.dp)
                    .scale(trophyScale.value),
            )
            Column {
                Text(
                    text = "Novo recorde!",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    text = hit.exerciseName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    text = hit.formattedMetric,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun RestTimerBar(
    state: RestTimerState,
    onStartPreset: (Int) -> Unit,
    onAdjust: (Int) -> Unit,
    onStop: () -> Unit,
    onOpenTimer: () -> Unit,
) {
    BiofitCard(contentPadding = BiofitSpacing.sm) {
        if (state.isRunning) {
            val progress = if (state.totalSeconds > 0) {
                state.remainingSeconds.toFloat() / state.totalSeconds.toFloat()
            } else {
                0f
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Descanso: ${RestTimerService.formatTimerSeconds(state.remainingSeconds)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (state.exerciseName.isNotBlank()) {
                        Text(
                            text = state.exerciseName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BiofitTextButton(text = "-15s", onClick = { onAdjust(-15) })
                    BiofitTextButton(text = "+15s", onClick = { onAdjust(15) })
                    BiofitTextButton(text = "Parar", onClick = onStop)
                }
            }
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                BiofitTextButton(
                    text = "Abrir cronômetro",
                    onClick = onOpenTimer,
                    leadingIconRes = R.drawable.ic_timer,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(60, 90, 120).forEach { sec ->
                        FilterChip(
                            selected = false,
                            onClick = { onStartPreset(sec) },
                            label = { Text("${sec}s") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                BiofitSecondaryButton(
                    text = "Cronômetro",
                    onClick = onOpenTimer,
                    leadingIconRes = R.drawable.ic_timer,
                )
            }
        }
    }
}

@Composable
private fun IsometricTimerBanner(
    state: WorkoutTimerState,
    onPauseResume: () -> Unit,
    onFinishAndSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val target = state.isometricTarget ?: return
    val elapsedSec = (state.elapsedMillis / 1000L).toInt()

    BiofitCard(contentPadding = BiofitSpacing.sm) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Isometria • Série ${target.setNumber}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = target.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = WorkoutTimerService.formatSeconds(elapsedSec),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitPrimaryButton(
                text = "Concluir (${elapsedSec.coerceAtLeast(1)}s)",
                onClick = onFinishAndSave,
                modifier = Modifier.weight(1f),
            )
            BiofitSecondaryButton(
                text = if (state.isPaused) "Retomar" else "Pausar",
                onClick = onPauseResume,
            )
            BiofitTextButton(
                text = "Cancelar",
                onClick = onCancel,
            )
        }
    }
}

@Composable
private fun ActiveExerciseCard(
    index: Int,
    totalCount: Int,
    sessionId: Long,
    workoutExercise: WorkoutExerciseEntity,
    sets: List<WorkoutSetEntity>,
    weightUnit: WeightUnit,
    repository: BiofitRepository,
    onStartRest: (Int) -> Unit,
    activeIsometricSetId: Long?,
    onStartIsometric: (WorkoutSetEntity) -> Unit,
    onRecordHit: (PersonalRecordHit) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val trackingType = ExerciseTrackingType.fromName(workoutExercise.trackingTypeSnapshot)

    var previousSets by remember(workoutExercise.id, workoutExercise.exerciseId) {
        mutableStateOf<List<PreviousSetSummary>>(emptyList())
    }
    var minIncrementKg by remember(workoutExercise.id, workoutExercise.exerciseId) {
        mutableStateOf<Double?>(null)
    }
    var progressionSuggestion by remember(workoutExercise.id, workoutExercise.exerciseId) {
        mutableStateOf<ProgressionSuggestion?>(null)
    }
    var suggestionDismissed by remember(workoutExercise.id, workoutExercise.exerciseId) {
        mutableStateOf(false)
    }
    var suggestionAppliedCounter by remember(workoutExercise.id) { mutableStateOf(0) }
    var showIncrementDialog by remember(workoutExercise.id) { mutableStateOf(false) }
    var showWarmupDialog by remember(workoutExercise.id) { mutableStateOf(false) }

    var notesText by remember(workoutExercise.id) { mutableStateOf(workoutExercise.notes) }
    var showNotesField by remember(workoutExercise.id) { mutableStateOf(workoutExercise.notes.isNotBlank()) }

    LaunchedEffect(
        workoutExercise.id,
        workoutExercise.exerciseId,
        workoutExercise.exerciseNameSnapshot,
        workoutExercise.hadPain,
        minIncrementKg,
        weightUnit,
    ) {
        previousSets = repository.getLastSessionSetsForExercise(
            exerciseId = workoutExercise.exerciseId,
            exerciseName = workoutExercise.exerciseNameSnapshot,
            currentSessionId = sessionId,
        )
        if (minIncrementKg == null && workoutExercise.exerciseId != null) {
            minIncrementKg = repository.getExerciseMinIncrementKg(workoutExercise.exerciseId)
        }
        progressionSuggestion = repository.evaluateProgressionForWorkoutExercise(
            workoutExercise = workoutExercise,
            displayUnit = weightUnit,
        )
    }

    val usesLoadIncrement = trackingType == ExerciseTrackingType.WEIGHT_REPS ||
        trackingType == ExerciseTrackingType.EXTRA_WEIGHT ||
        trackingType == ExerciseTrackingType.ASSISTED

    BiofitCard(contentPadding = BiofitSpacing.sm) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${index + 1}. ${workoutExercise.exerciseNameSnapshot}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val targetLabel = if (trackingType == ExerciseTrackingType.TIME_SECONDS) {
                    "alvo ${workoutExercise.targetDurationSeconds ?: 30}s"
                } else {
                    "alvo ${workoutExercise.targetRepsMin}–${workoutExercise.targetRepsMax} reps"
                }
                Text(
                    text = "${trackingType.labelPt} • $targetLabel • descanso ${workoutExercise.restSeconds}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BiofitTextButton(
                text = if (showNotesField) "Ocultar nota" else "Nota",
                onClick = { showNotesField = !showNotesField },
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        // Ações rápidas de segurança: Dor/desconforto e Menor incremento do aparelho
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = workoutExercise.hadPain,
                onClick = {
                    val nextPain = !workoutExercise.hadPain
                    if (nextPain) suggestionDismissed = false
                    scope.launch {
                        repository.updateWorkoutExercisePain(workoutExercise.id, nextPain)
                    }
                },
                label = {
                    Text(
                        text = if (workoutExercise.hadPain) "Dor marcada" else "Senti dor",
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            )

            if (usesLoadIncrement && workoutExercise.exerciseId != null) {
                val effectiveInc = minIncrementKg ?: ProgressionSuggestionEngine.DEFAULT_INCREMENT_KG
                FilterChip(
                    selected = minIncrementKg != null,
                    onClick = { showIncrementDialog = true },
                    label = {
                        Text(
                            text = "Incr.: ${weightUnit.formatWithUnit(effectiveInc)}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }

            if (trackingType == ExerciseTrackingType.WEIGHT_REPS ||
                trackingType == ExerciseTrackingType.EXTRA_WEIGHT
            ) {
                FilterChip(
                    selected = false,
                    onClick = { showWarmupDialog = true },
                    label = {
                        Text(
                            text = "Aquecimento",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        // Cartão discreto de sugestão de progressão (ACSM / Fisioterapia)
        val activeSuggestion = progressionSuggestion
        if (activeSuggestion != null && activeSuggestion.shouldShowCard && !suggestionDismissed) {
            ProgressionSuggestionBanner(
                suggestion = activeSuggestion,
                weightUnit = weightUnit,
                onApply = {
                    scope.launch {
                        repository.applyProgressionSuggestion(workoutExercise, activeSuggestion)
                        suggestionAppliedCounter++
                        suggestionDismissed = true
                    }
                },
                onDismiss = { suggestionDismissed = true },
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        }

        // Referência da última vez
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val prevText = if (previousSets.isEmpty()) {
                "Última vez: sem registro anterior"
            } else {
                val formatted = previousSets.joinToString("  •  ") { prev ->
                    val prefix = when {
                        prev.isWarmup -> "(Aq) "
                        prev.isDropSet -> "(Drop) "
                        else -> ""
                    }
                    prefix + formatSetMetric(
                        trackingType = ExerciseTrackingType.fromName(prev.trackingTypeSnapshot),
                        weightKg = prev.weightKg,
                        assistanceKg = prev.assistanceKg,
                        reps = prev.reps,
                        durationSeconds = prev.durationSeconds,
                        unit = weightUnit,
                    )
                }
                "Última vez: $formatted"
            }
            Text(
                text = prevText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = BiofitSpacing.xs),
            )
        }

        if (showNotesField) {
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            BiofitTextField(
                value = notesText,
                onValueChange = { updated ->
                    notesText = updated
                    scope.launch {
                        repository.updateWorkoutExerciseNotes(workoutExercise.id, updated)
                    }
                },
                label = "Nota deste exercício",
                singleLine = false,
                minLines = 1,
                maxLines = 3,
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        // Lista de séries
        Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
            sets.forEach { setItem ->
                WorkoutSetRow(
                    set = setItem,
                    trackingType = trackingType,
                    weightUnit = weightUnit,
                    syncToken = suggestionAppliedCounter,
                    isIsometricActive = activeIsometricSetId == setItem.id,
                    onStartIsometric = { onStartIsometric(setItem) },
                    onValuesChanged = { weightKg, assistanceKg, reps, durationSec ->
                        scope.launch {
                            repository.updateWorkoutSetValues(
                                setId = setItem.id,
                                weightKg = weightKg,
                                assistanceKg = assistanceKg,
                                reps = reps,
                                durationSeconds = durationSec,
                            )
                        }
                    },
                    onCycleTag = {
                        val (nextWarmup, nextDrop) = when {
                            !setItem.isWarmup && !setItem.isDropSet -> true to false
                            setItem.isWarmup -> false to true
                            else -> false to false
                        }
                        scope.launch {
                            repository.updateWorkoutSetFlags(setItem.id, nextWarmup, nextDrop)
                        }
                    },
                    onToggleFailure = {
                        scope.launch {
                            repository.updateWorkoutSetFailure(setItem.id, !setItem.reachedFailure)
                        }
                    },
                    onToggleComplete = { nextCompleted, weightKg, assistanceKg, reps, durationSec ->
                        scope.launch {
                            val prHit = repository.setWorkoutSetCompleted(
                                setId = setItem.id,
                                completed = nextCompleted,
                                weightKg = weightKg,
                                assistanceKg = assistanceKg,
                                reps = reps,
                                durationSeconds = durationSec,
                                displayUnit = weightUnit,
                            )
                            if (prHit != null) {
                                onRecordHit(prHit)
                            }
                            if (nextCompleted && workoutExercise.restSeconds > 0) {
                                onStartRest(workoutExercise.restSeconds)
                            }
                        }
                    },
                    onDelete = {
                        scope.launch {
                            repository.deleteWorkoutSet(workoutExercise.id, setItem.id)
                        }
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BiofitSecondaryButton(
                text = "Série",
                onClick = {
                    scope.launch { repository.addSetToWorkoutExercise(workoutExercise.id) }
                },
                leadingIconRes = R.drawable.ic_add,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BiofitTextButton(
                    text = "-15s",
                    onClick = {
                        val next = (workoutExercise.restSeconds - 15).coerceAtLeast(0)
                        scope.launch { repository.updateWorkoutExerciseRest(workoutExercise.id, next) }
                    },
                )
                Text(
                    text = "${workoutExercise.restSeconds}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BiofitTextButton(
                    text = "+15s",
                    onClick = {
                        val next = (workoutExercise.restSeconds + 15).coerceAtMost(600)
                        scope.launch { repository.updateWorkoutExerciseRest(workoutExercise.id, next) }
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitTextButton(text = "Subir", onClick = onMoveUp, enabled = index > 0)
            BiofitTextButton(text = "Descer", onClick = onMoveDown, enabled = index < totalCount - 1)
            BiofitTextButton(text = "Trocar", onClick = onReplace)
            BiofitTextButton(
                text = "Remover",
                onClick = onRemove,
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (showIncrementDialog && workoutExercise.exerciseId != null) {
        MinIncrementDialog(
            exerciseName = workoutExercise.exerciseNameSnapshot,
            currentIncrementKg = minIncrementKg,
            onDismiss = { showIncrementDialog = false },
            onConfirm = { newIncKg ->
                showIncrementDialog = false
                minIncrementKg = newIncKg
                suggestionDismissed = false
                scope.launch {
                    repository.updateExerciseMinIncrement(workoutExercise.exerciseId, newIncKg)
                }
            },
        )
    }

    if (showWarmupDialog) {
        val firstWorkingWeightKg = sets
            .sortedBy { it.setNumber }
            .firstOrNull { !it.isWarmup && (it.weightKg ?: 0.0) > 0.0 }
            ?.weightKg
        WarmupCalculatorDialog(
            exerciseName = workoutExercise.exerciseNameSnapshot,
            initialWorkingWeightKg = firstWorkingWeightKg,
            minIncrementKg = minIncrementKg,
            weightUnit = weightUnit,
            onDismiss = { showWarmupDialog = false },
            onInsertWarmups = { warmupSets ->
                showWarmupDialog = false
                scope.launch {
                    repository.insertWarmupSetsAtTop(workoutExercise.id, warmupSets)
                }
            },
        )
    }
}

@Composable
private fun ProgressionSuggestionBanner(
    suggestion: ProgressionSuggestion,
    weightUnit: WeightUnit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isHoldWarning = suggestion.type == ProgressionSuggestionType.HOLD_PAIN ||
        suggestion.type == ProgressionSuggestionType.HOLD_FAILURE ||
        suggestion.type == ProgressionSuggestionType.HOLD_BELOW_TARGET

    val containerColor = when (suggestion.type) {
        ProgressionSuggestionType.HOLD_PAIN -> MaterialTheme.colorScheme.errorContainer
        ProgressionSuggestionType.HOLD_FAILURE,
        ProgressionSuggestionType.HOLD_BELOW_TARGET -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when (suggestion.type) {
        ProgressionSuggestionType.HOLD_PAIN -> MaterialTheme.colorScheme.onErrorContainer
        ProgressionSuggestionType.HOLD_FAILURE,
        ProgressionSuggestionType.HOLD_BELOW_TARGET -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
            Text(
                text = suggestion.title,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = suggestion.reason,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (suggestion.canApply && !isHoldWarning) {
                    BiofitTextButton(
                        text = "Ignorar",
                        onClick = onDismiss,
                        contentColor = contentColor,
                    )
                    Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                    BiofitPrimaryButton(
                        text = suggestion.formattedActionLabel(weightUnit),
                        onClick = onApply,
                    )
                } else {
                    BiofitTextButton(
                        text = "Ok",
                        onClick = onDismiss,
                        contentColor = contentColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun MinIncrementDialog(
    exerciseName: String,
    currentIncrementKg: Double?,
    onDismiss: () -> Unit,
    onConfirm: (Double?) -> Unit,
) {
    var text by remember {
        mutableStateOf(
            currentIncrementKg?.let { inc ->
                if (inc % 1.0 == 0.0) inc.toInt().toString() else inc.toString()
            }.orEmpty()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Menor incremento do aparelho", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Informe o menor salto de carga disponível para \"$exerciseName\" (em kg). Se ultrapassar 10% da carga atual, sugeriremos mais repetições primeiro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    listOf("1", "1.25", "2", "2.5", "5").forEach { preset ->
                        FilterChip(
                            selected = text.replace(',', '.') == preset,
                            onClick = { text = preset },
                            label = { Text("${preset.replace('.', ',')} kg") },
                        )
                    }
                }
                BiofitTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = raw.filter { c -> c.isDigit() || c == '.' || c == ',' }
                    },
                    label = "Incremento em kg (vazio = padrão 2 kg)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = {
                    val parsed = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                    onConfirm(parsed)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
private fun WorkoutSetRow(
    set: WorkoutSetEntity,
    trackingType: ExerciseTrackingType,
    weightUnit: WeightUnit,
    syncToken: Int,
    isIsometricActive: Boolean,
    onStartIsometric: () -> Unit,
    onValuesChanged: (weightKg: Double?, assistanceKg: Double?, reps: Int?, durationSec: Int?) -> Unit,
    onCycleTag: () -> Unit,
    onToggleFailure: () -> Unit,
    onToggleComplete: (
        completed: Boolean,
        weightKg: Double?,
        assistanceKg: Double?,
        reps: Int?,
        durationSec: Int?,
    ) -> Unit,
    onDelete: () -> Unit,
) {
    var weightText by remember(set.id, weightUnit) {
        mutableStateOf(weightUnit.formatForInput(set.weightKg))
    }
    var assistanceText by remember(set.id, weightUnit) {
        mutableStateOf(weightUnit.formatForInput(set.assistanceKg))
    }
    var repsText by remember(set.id) {
        mutableStateOf(set.reps?.toString().orEmpty())
    }
    var durationText by remember(set.id) {
        mutableStateOf(set.durationSeconds?.toString().orEmpty())
    }

    // Microanimação curta ao concluir uma série: pulso leve no botão de check + destaque suave da linha
    val checkScale = remember(set.id) { Animatable(1f) }
    var previousCompleted by remember(set.id) { mutableStateOf(set.isCompleted) }
    LaunchedEffect(set.isCompleted) {
        if (set.isCompleted && !previousCompleted) {
            checkScale.animateTo(1.16f, animationSpec = tween(durationMillis = 110))
            checkScale.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        previousCompleted = set.isCompleted
    }

    val rowHighlightColor by animateColorAsState(
        targetValue = if (set.isCompleted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 200),
        label = "set_row_bg_${set.id}",
    )
    val checkBgColor by animateColorAsState(
        targetValue = if (set.isCompleted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(durationMillis = 180),
        label = "set_check_bg_${set.id}",
    )
    val checkIconColor by animateColorAsState(
        targetValue = if (set.isCompleted) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 180),
        label = "set_check_tint_${set.id}",
    )

    LaunchedEffect(syncToken, set.weightKg, set.assistanceKg, set.reps, set.durationSeconds) {
        if (syncToken > 0) {
            weightText = weightUnit.formatForInput(set.weightKg)
            assistanceText = weightUnit.formatForInput(set.assistanceKg)
            repsText = set.reps?.toString().orEmpty()
            durationText = set.durationSeconds?.toString().orEmpty()
        }
    }

    LaunchedEffect(set.durationSeconds) {
        val dbVal = set.durationSeconds?.toString().orEmpty()
        if (dbVal != durationText && set.durationSeconds != null) {
            durationText = dbVal
        }
    }

    fun currentParsed(): Quadruple<Double?, Double?, Int?, Int?> {
        val wDisplay = weightText.replace(',', '.').toDoubleOrNull()
        val aDisplay = assistanceText.replace(',', '.').toDoubleOrNull()
        val wKg = wDisplay?.let { weightUnit.toKg(it) }
        val aKg = aDisplay?.let { weightUnit.toKg(it) }
        val r = repsText.toIntOrNull()
        val d = durationText.toIntOrNull()
        return Quadruple(wKg, aKg, r, d)
    }

    val tagLabel = when {
        set.isWarmup -> "Aq"
        set.isDropSet -> "Drop"
        else -> "${set.setNumber}"
    }
    val tagContainerColor = when {
        set.isWarmup -> MaterialTheme.colorScheme.surfaceVariant
        set.isDropSet -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.background
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(rowHighlightColor)
            .padding(vertical = 4.dp, horizontal = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            // Botão de tipo de série (Normal / Aquecimento / Drop set) >= 48dp
            Surface(
                onClick = onCycleTag,
                shape = RoundedCornerShape(12.dp),
                color = tagContainerColor,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = BiofitSpacing.xs),
                ) {
                    Text(
                        text = tagLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            when (trackingType) {
                ExerciseTrackingType.WEIGHT_REPS -> {
                    BiofitTextField(
                        value = weightText,
                        onValueChange = { raw ->
                            weightText = raw.filter { c -> c.isDigit() || c == '.' || c == ',' }
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = weightUnit.symbol,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = repsText,
                        onValueChange = { raw ->
                            repsText = raw.filter(Char::isDigit)
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "Reps",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                ExerciseTrackingType.REPS_ONLY -> {
                    BiofitTextField(
                        value = repsText,
                        onValueChange = { raw ->
                            repsText = raw.filter(Char::isDigit)
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "Repetições",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                ExerciseTrackingType.TIME_SECONDS -> {
                    BiofitTextField(
                        value = durationText,
                        onValueChange = { raw ->
                            durationText = raw.filter(Char::isDigit)
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "Segundos",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        onClick = onStartIsometric,
                        shape = RoundedCornerShape(16.dp),
                        color = if (isIsometricActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_timer),
                                contentDescription = "Cronômetro de isometria",
                                tint = if (isIsometricActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                            )
                        }
                    }
                }

                ExerciseTrackingType.EXTRA_WEIGHT -> {
                    BiofitTextField(
                        value = weightText,
                        onValueChange = { raw ->
                            weightText = raw.filter { c -> c.isDigit() || c == '.' || c == ',' }
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "+${weightUnit.symbol}",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = repsText,
                        onValueChange = { raw ->
                            repsText = raw.filter(Char::isDigit)
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "Reps",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                ExerciseTrackingType.ASSISTED -> {
                    BiofitTextField(
                        value = assistanceText,
                        onValueChange = { raw ->
                            assistanceText = raw.filter { c -> c.isDigit() || c == '.' || c == ',' }
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "-${weightUnit.symbol}",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = repsText,
                        onValueChange = { raw ->
                            repsText = raw.filter(Char::isDigit)
                            val (wKg, aKg, r, d) = currentParsed()
                            onValuesChanged(wKg, aKg, r, d)
                        },
                        label = "Reps",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Botão Concluir série (>= 48dp) com microanimação de escala e cor
            Surface(
                onClick = {
                    val (wKg, aKg, r, d) = currentParsed()
                    onToggleComplete(!set.isCompleted, wKg, aKg, r, d)
                },
                shape = RoundedCornerShape(16.dp),
                color = checkBgColor,
                modifier = Modifier
                    .size(48.dp)
                    .scale(checkScale.value),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_check),
                        contentDescription = if (set.isCompleted) "Série concluída" else "Concluir série",
                        tint = checkIconColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Botão Remover série (>= 48dp)
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_close),
                    contentDescription = "Remover série",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (!set.isWarmup) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 56.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = set.reachedFailure,
                    onClick = onToggleFailure,
                    label = {
                        Text(
                            text = if (set.reachedFailure) "Foi até a falha" else "Marcar falha",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                )
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
