package com.biofit.health.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.ExerciseCatalogSearchEngine
import com.biofit.health.data.ExerciseFilterState
import com.biofit.health.data.QuickSetLogResult
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.PreviousSetSummary
import com.biofit.health.data.dao.RoutineExerciseDetail
import com.biofit.health.data.dao.RoutineSummary
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.data.entity.RoutineSetEntity
import com.biofit.health.data.entity.RoutineSetType
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.components.ExerciseCatalogSearchAndFilters
import com.biofit.health.ui.components.ExerciseMetadataBadgeRow
import com.biofit.health.ui.components.MuscleHeatmapCard
import com.biofit.health.ui.components.rememberFilteredExercises
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch

@Composable
fun WorkoutHubScreen(
    repository: BiofitRepository,
    isSeeding: Boolean,
    onOpenTimer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val routines by repository.observeActiveRoutines().collectAsStateWithLifecycle(initialValue = emptyList())
    val exercises by repository.observeActiveExercises().collectAsStateWithLifecycle(initialValue = emptyList())
    val muscleGroups by repository.observeMuscleGroups().collectAsStateWithLifecycle(initialValue = emptyList())
    val ladders by repository.observeProgressionLadders().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSession by repository.observeActiveSession().collectAsStateWithLifecycle(initialValue = null)
    val completedSessions by repository.observeCompletedSessionsSummary().collectAsStateWithLifecycle(initialValue = emptyList())
    val swimmingRecords by repository.observeSwimmingRecords().collectAsStateWithLifecycle(initialValue = emptyList())

    // 0 = Rotinas, 1 = Exercícios, 2 = Calistenia, 3 = Natação
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var openedRoutineId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openedLadderId by rememberSaveable { mutableStateOf<Long?>(null) }

    var quickLogTarget by remember { mutableStateOf<QuickLogTarget?>(null) }
    var quickSwimTarget by remember { mutableStateOf<QuickSwimTarget?>(null) }
    var quickLogFeedback by remember { mutableStateOf<Pair<String, QuickSetLogResult>?>(null) }
    var isGeneratingRoutines by remember { mutableStateOf(false) }
    var historyGenerationMessage by remember { mutableStateOf<String?>(null) }
    var postWorkoutSummary by remember { mutableStateOf<PostWorkoutSummary?>(null) }

    if (isSeeding && exercises.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                Text(
                    text = "Importando base de exercícios e calistenia...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val openedRoutine = routines.firstOrNull { it.id == openedRoutineId }
    val openedLadder = ladders.firstOrNull { it.id == openedLadderId }

    when {
        activeSession != null -> {
            ActiveWorkoutScreen(
                session = activeSession!!,
                repository = repository,
                allExercises = exercises,
                muscleGroups = muscleGroups,
                onOpenTimer = onOpenTimer,
                onWorkoutFinished = { summary ->
                    if (summary.muscleVolume.isNotEmpty()) {
                        postWorkoutSummary = summary
                    }
                },
                modifier = modifier,
            )
        }
        openedRoutine != null -> {
            RoutineDetailView(
                routine = openedRoutine,
                repository = repository,
                allExercises = exercises,
                muscleGroups = muscleGroups,
                onBack = { openedRoutineId = null },
                onStartRoutine = {
                    scope.launch {
                        openedRoutineId = null
                        repository.startSessionFromRoutine(openedRoutine.id)
                    }
                },
                onQuickLog = { quickLogTarget = it },
                modifier = modifier,
            )
        }
        openedLadder != null -> {
            ProgressionLadderDetailView(
                ladder = openedLadder,
                repository = repository,
                allExercises = exercises,
                muscleGroups = muscleGroups,
                onBack = { openedLadderId = null },
                onQuickLog = { quickLogTarget = it },
                modifier = modifier,
            )
        }
        else -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(horizontal = BiofitSpacing.sm),
            ) {
                // Seletor superior: Rotinas | Exercícios | Calistenia | Natação
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = BiofitSpacing.xs, bottom = BiofitSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTabPill(
                        label = "Rotinas (${routines.size})",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                    )
                    BiofitTabPill(
                        label = "Exercícios",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                    )
                    BiofitTabPill(
                        label = "Calistenia",
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                    )
                    BiofitTabPill(
                        label = "Natação",
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                    )
                }

                when (selectedTab) {
                    0 -> RoutinesTab(
                        routines = routines,
                        hasCompletedHistory = completedSessions.isNotEmpty(),
                        isGeneratingRoutines = isGeneratingRoutines,
                        historyGenerationMessage = historyGenerationMessage,
                        onDismissHistoryMessage = { historyGenerationMessage = null },
                        onGenerateRoutinesFromHistory = {
                            if (isGeneratingRoutines) return@RoutinesTab
                            scope.launch {
                                isGeneratingRoutines = true
                                try {
                                    val created = repository.generateRoutinesFromHistory()
                                    historyGenerationMessage = when {
                                        created > 0 -> "$created rotina(s) criada(s) a partir do histórico."
                                        else -> "Nenhuma nova rotina para gerar (os treinos do histórico já existem nas rotinas ou não possuem título)."
                                    }
                                } finally {
                                    isGeneratingRoutines = false
                                }
                            }
                        },
                        onStartRoutine = { routine ->
                            scope.launch { repository.startSessionFromRoutine(routine.id) }
                        },
                        onStartFreeWorkout = {
                            scope.launch { repository.startFreeWorkout() }
                        },
                        onOpenRoutine = { openedRoutineId = it.id },
                        onCreateRoutine = { name, notes ->
                            scope.launch {
                                val newId = repository.createRoutine(name, notes)
                                openedRoutineId = newId
                            }
                        },
                        onUpdateRoutine = { id, name, notes ->
                            scope.launch { repository.updateRoutine(id, name, notes) }
                        },
                        onDuplicateRoutine = { id ->
                            scope.launch { repository.duplicateRoutine(id) }
                        },
                        onDeleteRoutine = { id ->
                            scope.launch { repository.deleteRoutine(id) }
                        },
                    )
                    1 -> ExercisesTab(
                        exercises = remember(exercises) {
                            exercises.filterNot { ExerciseCatalogSearchEngine.isExclusiveSwimmingExercise(it) }
                        },
                        muscleGroups = muscleGroups,
                        repository = repository,
                        onQuickLog = { quickLogTarget = it },
                    )
                    2 -> CalisthenicsLaddersTab(
                        ladders = ladders,
                        allExercises = exercises,
                        muscleGroups = muscleGroups,
                        onOpenLadder = { openedLadderId = it.id },
                        onCreateLadder = { name, desc, muscleId, type ->
                            scope.launch {
                                val newId = repository.createProgressionLadder(name, desc, muscleId, type)
                                openedLadderId = newId
                            }
                        },
                        onUpdateLadder = { id, name, desc, muscleId, type ->
                            scope.launch {
                                repository.updateProgressionLadder(id, name, desc, muscleId, type)
                            }
                        },
                        onDeleteLadder = { id ->
                            scope.launch { repository.deleteProgressionLadder(id) }
                        },
                        onQuickLog = { quickLogTarget = it },
                    )
                    else -> SwimmingTab(
                        repository = repository,
                        allExercises = exercises,
                        swimmingRecords = swimmingRecords,
                        onQuickSwimLog = { quickSwimTarget = it },
                    )
                }
            }
        }
    }

    quickLogTarget?.let { target ->
        QuickSetLogDialog(
            target = target,
            onDismiss = { quickLogTarget = null },
            onConfirm = { weightKg, assistanceKg, reps, durationSeconds, notes ->
                quickLogTarget = null
                scope.launch {
                    val result = repository.logQuickSet(
                        exerciseId = target.exerciseId,
                        exerciseName = target.exerciseName,
                        trackingType = target.trackingType,
                        weightKg = weightKg,
                        assistanceKg = assistanceKg,
                        reps = reps,
                        durationSeconds = durationSeconds,
                        notes = notes,
                    )
                    quickLogFeedback = target.exerciseName to result
                }
            },
        )
    }

    quickSwimTarget?.let { target ->
        QuickSwimLogDialog(
            target = target,
            onDismiss = { quickSwimTarget = null },
            onConfirm = { distanceMeters, durationSeconds, notes ->
                quickSwimTarget = null
                scope.launch {
                    val result = repository.logQuickSwim(
                        exerciseId = target.exerciseId,
                        exerciseName = target.exerciseName,
                        distanceMeters = distanceMeters,
                        durationSeconds = durationSeconds,
                        notes = notes,
                    )
                    quickLogFeedback = target.exerciseName to result
                }
            },
        )
    }

    quickLogFeedback?.let { (exerciseName, result) ->
        QuickLogFeedbackDialog(
            exerciseName = exerciseName,
            result = result,
            onDismiss = { quickLogFeedback = null },
        )
    }

    postWorkoutSummary?.let { summary ->
        PostWorkoutSummaryDialog(
            summary = summary,
            onDismiss = { postWorkoutSummary = null },
        )
    }
}

@Composable
private fun PostWorkoutSummaryDialog(
    summary: PostWorkoutSummary,
    onDismiss: () -> Unit,
) {
    val setsText = if (summary.totalCompletedWorkingSets == 1) {
        "1 série válida concluída"
    } else {
        "${summary.totalCompletedWorkingSets} séries válidas concluídas"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Treino concluído!",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${summary.workoutName} • $setsText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                MuscleHeatmapCard(
                    title = "Músculos trabalhados nesta sessão",
                    subtitle = "Séries válidas concluídas (aquecimento ignorado)",
                    muscleVolume = summary.muscleVolume,
                    wrapInCard = false,
                    showMuscleBreakdownChips = true,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Concluir",
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun RoutinesTab(
    routines: List<RoutineSummary>,
    hasCompletedHistory: Boolean,
    isGeneratingRoutines: Boolean,
    historyGenerationMessage: String?,
    onDismissHistoryMessage: () -> Unit,
    onGenerateRoutinesFromHistory: () -> Unit,
    onStartRoutine: (RoutineSummary) -> Unit,
    onStartFreeWorkout: () -> Unit,
    onOpenRoutine: (RoutineSummary) -> Unit,
    onCreateRoutine: (name: String, notes: String) -> Unit,
    onUpdateRoutine: (id: Long, name: String, notes: String) -> Unit,
    onDuplicateRoutine: (id: Long) -> Unit,
    onDeleteRoutine: (id: Long) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingRoutine by remember { mutableStateOf<RoutineSummary?>(null) }
    var deletingRoutine by remember { mutableStateOf<RoutineSummary?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitPrimaryButton(
                text = "Treino livre",
                onClick = onStartFreeWorkout,
                modifier = Modifier.weight(1f),
            )
            BiofitSecondaryButton(
                text = "Nova rotina",
                onClick = { showCreateDialog = true },
                leadingIconRes = R.drawable.ic_add,
                modifier = Modifier.weight(1f),
            )
        }

        if (hasCompletedHistory) {
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            if (routines.isEmpty()) {
                BiofitSecondaryButton(
                    text = if (isGeneratingRoutines) "Gerando rotinas..." else "Gerar rotinas do histórico",
                    onClick = onGenerateRoutinesFromHistory,
                    enabled = !isGeneratingRoutines,
                    tonal = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    BiofitTextButton(
                        text = if (isGeneratingRoutines) "Gerando rotinas..." else "Gerar rotinas do histórico",
                        onClick = onGenerateRoutinesFromHistory,
                        enabled = !isGeneratingRoutines,
                    )
                }
            }
        }

        if (historyGenerationMessage != null) {
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = historyGenerationMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextButton(
                        text = "OK",
                        onClick = onDismissHistoryMessage,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        if (routines.isEmpty()) {
            BiofitEmptyState(
                title = "Nenhuma rotina salva ainda",
                description = "Crie sua primeira divisão (como Treino A, B ou C), adicione exercícios da base gratuita ou crie os seus próprios. Você pode editar e reutilizar quantas vezes quiser sem alterar treinos já concluídos.",
                iconRes = R.drawable.ic_workout,
                actionLabel = "Criar primeira rotina",
                onActionClick = { showCreateDialog = true },
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                items(routines, key = { it.id }) { routine ->
                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        Text(
                            text = routine.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (routine.exerciseCount == 1) {
                                "1 exercício"
                            } else {
                                "${routine.exerciseCount} exercícios"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (routine.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                            Text(
                                text = routine.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            BiofitPrimaryButton(
                                text = "Iniciar",
                                onClick = { onStartRoutine(routine) },
                            )
                            BiofitSecondaryButton(
                                text = "Abrir",
                                onClick = { onOpenRoutine(routine) },
                                tonal = true,
                            )
                            BiofitTextButton(text = "Editar", onClick = { editingRoutine = routine })
                            BiofitTextButton(text = "Duplicar", onClick = { onDuplicateRoutine(routine.id) })
                            BiofitTextButton(
                                text = "Apagar",
                                onClick = { deletingRoutine = routine },
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        RoutineEditorDialog(
            title = "Nova rotina",
            initialName = "",
            initialNotes = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, notes ->
                showCreateDialog = false
                onCreateRoutine(name, notes)
            },
        )
    }

    editingRoutine?.let { target ->
        RoutineEditorDialog(
            title = "Editar rotina",
            initialName = target.name,
            initialNotes = target.notes,
            onDismiss = { editingRoutine = null },
            onConfirm = { name, notes ->
                editingRoutine = null
                onUpdateRoutine(target.id, name, notes)
            },
        )
    }

    deletingRoutine?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingRoutine = null },
            title = { Text("Apagar rotina?") },
            text = {
                Text(
                    "Deseja apagar \"${target.name}\"? Os treinos que você já concluiu usando esta rotina continuarão salvos no histórico."
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Apagar",
                    onClick = {
                        deletingRoutine = null
                        onDeleteRoutine(target.id)
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingRoutine = null })
            },
        )
    }
}

@Composable
private fun RoutineDetailView(
    routine: RoutineSummary,
    repository: BiofitRepository,
    allExercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    onBack: () -> Unit,
    onStartRoutine: () -> Unit,
    onQuickLog: (QuickLogTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val items by repository.observeRoutineExercises(routine.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allRoutineSets by repository.observeRoutineSets(routine.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    val setsByRoutineExercise = remember(allRoutineSets) {
        allRoutineSets.groupBy { it.routineExerciseId }
    }
    var lastHistoryByExercise by remember { mutableStateOf<Map<Long, List<PreviousSetSummary>>>(emptyMap()) }
    LaunchedEffect(items) {
        lastHistoryByExercise = if (items.isEmpty()) {
            emptyMap()
        } else {
            repository.getLastRecordedSetsByExerciseIds(items.map { it.exerciseId })
        }
    }

    var showPicker by remember { mutableStateOf(false) }
    var showCreateCustomForRoutine by remember { mutableStateOf(false) }
    var configuringItem by remember { mutableStateOf<RoutineExerciseDetail?>(null) }
    var editingSetTarget by remember { mutableStateOf<Pair<RoutineExerciseDetail, RoutineSetEntity>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = "Voltar para rotinas",
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = routine.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (routine.notes.isNotBlank()) {
                    Text(
                        text = routine.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitPrimaryButton(
                text = "Iniciar treino",
                onClick = onStartRoutine,
                modifier = Modifier.weight(1f),
            )
            BiofitSecondaryButton(
                text = "Exercício",
                onClick = { showPicker = true },
                leadingIconRes = R.drawable.ic_add,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        if (items.isEmpty()) {
            BiofitEmptyState(
                title = "Rotina vazia",
                description = "Toque em \"Exercício\" para escolher da base gratuita (musculação e calistenia) ou criar um exercício próprio.",
                iconRes = R.drawable.ic_workout,
                actionLabel = "Adicionar exercício",
                onActionClick = { showPicker = true },
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val plannedSets = setsByRoutineExercise[item.id].orEmpty()
                    val historySets = lastHistoryByExercise[item.exerciseId].orEmpty()
                    val setsCountLabel = if (plannedSets.isNotEmpty()) plannedSets.size else item.targetSets
                    val targetDescription = if (item.trackingTypeEnum == ExerciseTrackingType.TIME_SECONDS) {
                        "$setsCountLabel séries • alvo ${item.targetDurationSeconds ?: 30}s • descanso ${item.restSeconds}s"
                    } else {
                        "$setsCountLabel séries • alvo ${item.targetRepsMin}-${item.targetRepsMax} reps • descanso ${item.restSeconds}s"
                    }
                    var showOverflowMenu by remember(item.id) { mutableStateOf(false) }

                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${index + 1}. ${item.exerciseNamePt}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = buildString {
                                        append(item.muscleNamePt)
                                        append(" • ")
                                        append(item.equipmentPt)
                                        append(" • ")
                                        append(item.trackingTypeEnum.shortLabelPt)
                                        if (item.isCustomExercise) append(" • Próprio")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Text(
                                        text = "⋯",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Subir") },
                                        enabled = index > 0,
                                        onClick = {
                                            showOverflowMenu = false
                                            scope.launch {
                                                repository.moveRoutineExercise(routine.id, item.id, moveUp = true)
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Descer") },
                                        enabled = index < items.lastIndex,
                                        onClick = {
                                            showOverflowMenu = false
                                            scope.launch {
                                                repository.moveRoutineExercise(routine.id, item.id, moveUp = false)
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Ajustar alvo e descanso") },
                                        onClick = {
                                            showOverflowMenu = false
                                            configuringItem = item
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Remover da rotina",
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            scope.launch {
                                                repository.removeExerciseFromRoutine(routine.id, item.id)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        Text(
                            text = targetDescription,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (item.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                        // Tabela compacta de séries planejadas (estilo Hevy)
                        RoutinePlannedSetsTable(
                            trackingType = item.trackingTypeEnum,
                            sets = plannedSets,
                            historySets = historySets,
                            weightUnit = weightUnit,
                            onCycleSetType = { setItem ->
                                scope.launch {
                                    repository.updateRoutineSet(
                                        setId = setItem.id,
                                        setType = setItem.setTypeEnum.next(),
                                        targetWeightKg = setItem.targetWeightKg,
                                        targetReps = setItem.targetReps,
                                        targetDurationSeconds = setItem.targetDurationSeconds,
                                        targetAssistanceKg = setItem.targetAssistanceKg,
                                    )
                                }
                            },
                            onEditSet = { setItem ->
                                editingSetTarget = item to setItem
                            },
                            onAddSet = {
                                scope.launch {
                                    repository.addRoutineSet(item.id)
                                }
                            },
                        )

                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BiofitSecondaryButton(
                                text = "Registrar",
                                onClick = {
                                    onQuickLog(
                                        QuickLogTarget(
                                            exerciseId = item.exerciseId,
                                            exerciseName = item.exerciseNamePt,
                                            trackingType = item.trackingTypeEnum,
                                        )
                                    )
                                },
                                tonal = true,
                                modifier = Modifier.weight(1f),
                            )
                            BiofitSecondaryButton(
                                text = "Ajustar",
                                onClick = { configuringItem = item },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        ExercisePickerDialog(
            exercises = allExercises,
            muscleGroups = muscleGroups,
            onDismiss = { showPicker = false },
            onSelectExercise = { ex ->
                showPicker = false
                scope.launch {
                    repository.addExerciseToRoutine(routine.id, ex.id)
                }
            },
            onCreateCustomExercise = {
                showPicker = false
                showCreateCustomForRoutine = true
            },
        )
    }

    if (showCreateCustomForRoutine) {
        ExerciseFormDialog(
            title = "Novo exercício próprio",
            muscleGroups = muscleGroups,
            onDismiss = { showCreateCustomForRoutine = false },
            onConfirm = { form ->
                showCreateCustomForRoutine = false
                scope.launch {
                    val newExerciseId = repository.createCustomExercise(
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
                    repository.addExerciseToRoutine(routine.id, newExerciseId)
                }
            },
        )
    }

    configuringItem?.let { detail ->
        RoutineExerciseConfigDialog(
            detail = detail,
            onDismiss = { configuringItem = null },
            onConfirm = { sets, min, max, durationSec, rest, notes ->
                configuringItem = null
                scope.launch {
                    repository.updateRoutineExercise(detail.id, sets, min, max, durationSec, rest, notes)
                }
            },
        )
    }

    editingSetTarget?.let { (detail, setItem) ->
        val totalSetsForItem = setsByRoutineExercise[detail.id].orEmpty().size
        RoutineSetEditorDialog(
            exerciseName = detail.exerciseNamePt,
            trackingType = detail.trackingTypeEnum,
            setItem = setItem,
            canDelete = totalSetsForItem > 1,
            weightUnit = weightUnit,
            onDismiss = { editingSetTarget = null },
            onSave = { setType, weightKg, reps, durationSec, assistanceKg ->
                editingSetTarget = null
                scope.launch {
                    repository.updateRoutineSet(
                        setId = setItem.id,
                        setType = setType,
                        targetWeightKg = weightKg,
                        targetReps = reps,
                        targetDurationSeconds = durationSec,
                        targetAssistanceKg = assistanceKg,
                    )
                }
            },
            onDelete = {
                editingSetTarget = null
                scope.launch {
                    repository.deleteRoutineSet(detail.id, setItem.id)
                }
            },
        )
    }
}

@Composable
private fun RoutinePlannedSetsTable(
    trackingType: ExerciseTrackingType,
    sets: List<RoutineSetEntity>,
    historySets: List<PreviousSetSummary>,
    weightUnit: WeightUnit,
    onCycleSetType: (RoutineSetEntity) -> Unit,
    onEditSet: (RoutineSetEntity) -> Unit,
    onAddSet: () -> Unit,
) {
    val unitHeader = weightUnit.symbol.uppercase()
    val hasWeightColumn = trackingType == ExerciseTrackingType.WEIGHT_REPS ||
        trackingType == ExerciseTrackingType.EXTRA_WEIGHT ||
        trackingType == ExerciseTrackingType.ASSISTED
    val weightHeader = when (trackingType) {
        ExerciseTrackingType.EXTRA_WEIGHT -> "+$unitHeader"
        ExerciseTrackingType.ASSISTED -> "ASSIST. ($unitHeader)"
        else -> unitHeader
    }
    val secondHeader = when (trackingType) {
        ExerciseTrackingType.TIME_SECONDS -> "TEMPO (s)"
        else -> "REPS"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SÉRIE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(52.dp),
                )
                if (hasWeightColumn) {
                    Text(
                        text = weightHeader,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = secondHeader,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }

            if (sets.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Toque em + Série para definir carga e repetições.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                sets.forEachIndexed { idx, setItem ->
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    val histMatch = historySets.getOrNull(idx) ?: historySets.lastOrNull()
                    val setType = setItem.setTypeEnum
                    val badgeText = when (setType) {
                        RoutineSetType.WARMUP -> "A"
                        RoutineSetType.DROP -> "D"
                        RoutineSetType.NORMAL -> setItem.setIndex.toString()
                    }
                    val badgeBg = when (setType) {
                        RoutineSetType.WARMUP -> MaterialTheme.colorScheme.tertiaryContainer
                        RoutineSetType.DROP -> MaterialTheme.colorScheme.secondaryContainer
                        RoutineSetType.NORMAL -> MaterialTheme.colorScheme.primaryContainer
                    }
                    val badgeFg = when (setType) {
                        RoutineSetType.WARMUP -> MaterialTheme.colorScheme.onTertiaryContainer
                        RoutineSetType.DROP -> MaterialTheme.colorScheme.onSecondaryContainer
                        RoutineSetType.NORMAL -> MaterialTheme.colorScheme.onPrimaryContainer
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onEditSet(setItem) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(52.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(badgeBg)
                                    .clickable { onCycleSetType(setItem) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                )
                            }
                        }

                        if (hasWeightColumn) {
                            val plannedLoadKg = if (trackingType == ExerciseTrackingType.ASSISTED) {
                                setItem.targetAssistanceKg
                            } else {
                                setItem.targetWeightKg
                            }
                            val historyLoadKg = if (trackingType == ExerciseTrackingType.ASSISTED) {
                                histMatch?.assistanceKg
                            } else {
                                histMatch?.weightKg
                            }
                            val (loadText, isRef) = when {
                                plannedLoadKg != null -> {
                                    val prefix = when (trackingType) {
                                        ExerciseTrackingType.EXTRA_WEIGHT -> "+"
                                        ExerciseTrackingType.ASSISTED -> "-"
                                        else -> ""
                                    }
                                    "$prefix${weightUnit.formatWithUnit(plannedLoadKg)}" to false
                                }
                                historyLoadKg != null -> {
                                    "${weightUnit.formatWithUnit(historyLoadKg)} (últ.)" to true
                                }
                                else -> "—" to true
                            }
                            Text(
                                text = loadText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isRef) FontWeight.Normal else FontWeight.SemiBold,
                                color = if (isRef) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        val (secondText, isSecondRef) = when (trackingType) {
                            ExerciseTrackingType.TIME_SECONDS -> {
                                when {
                                    setItem.targetDurationSeconds != null -> "${setItem.targetDurationSeconds} s" to false
                                    histMatch?.durationSeconds != null -> "${histMatch.durationSeconds} s (últ.)" to true
                                    else -> "—" to true
                                }
                            }
                            else -> {
                                when {
                                    setItem.targetReps != null -> "${setItem.targetReps}" to false
                                    histMatch?.reps != null -> "${histMatch.reps} (últ.)" to true
                                    else -> "—" to true
                                }
                            }
                        }
                        Text(
                            text = secondText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSecondRef) FontWeight.Normal else FontWeight.SemiBold,
                            color = if (isSecondRef) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Toque na série para editar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BiofitTextButton(
                    text = "+ Série",
                    onClick = onAddSet,
                )
            }
        }
    }
}

@Composable
private fun RoutineSetEditorDialog(
    exerciseName: String,
    trackingType: ExerciseTrackingType,
    setItem: RoutineSetEntity,
    canDelete: Boolean,
    weightUnit: WeightUnit,
    onDismiss: () -> Unit,
    onSave: (
        setType: RoutineSetType,
        weightKg: Double?,
        reps: Int?,
        durationSeconds: Int?,
        assistanceKg: Double?,
    ) -> Unit,
    onDelete: () -> Unit,
) {
    var selectedType by remember(setItem.id) { mutableStateOf(setItem.setTypeEnum) }
    var weightText by remember(setItem.id, weightUnit) {
        val rawKg = if (trackingType == ExerciseTrackingType.ASSISTED) {
            setItem.targetAssistanceKg
        } else {
            setItem.targetWeightKg
        }
        mutableStateOf(weightUnit.formatForInput(rawKg))
    }
    var repsText by remember(setItem.id) {
        mutableStateOf(setItem.targetReps?.toString().orEmpty())
    }
    var durationText by remember(setItem.id) {
        mutableStateOf(setItem.targetDurationSeconds?.toString().orEmpty())
    }

    val needsLoad = trackingType == ExerciseTrackingType.WEIGHT_REPS ||
        trackingType == ExerciseTrackingType.EXTRA_WEIGHT ||
        trackingType == ExerciseTrackingType.ASSISTED
    val isTimeBased = trackingType == ExerciseTrackingType.TIME_SECONDS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Série ${setItem.setIndex} • $exerciseName",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Tipo de série",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    RoutineSetType.entries.forEach { type ->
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

                if (needsLoad) {
                    val loadLabel = when (trackingType) {
                        ExerciseTrackingType.EXTRA_WEIGHT -> "Carga extra (${weightUnit.symbol})"
                        ExerciseTrackingType.ASSISTED -> "Assistência / alívio (${weightUnit.symbol})"
                        else -> "Carga (${weightUnit.symbol})"
                    }
                    BiofitTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = loadLabel,
                        placeholder = if (weightUnit == WeightUnit.KG) "Ex.: 20" else "Ex.: 45",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }

                if (isTimeBased) {
                    BiofitTextField(
                        value = durationText,
                        onValueChange = { durationText = it },
                        label = "Tempo planejado (segundos)",
                        placeholder = "Ex.: 45",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                } else {
                    BiofitTextField(
                        value = repsText,
                        onValueChange = { repsText = it },
                        label = "Repetições planejadas",
                        placeholder = "Ex.: 8",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }

                if (canDelete) {
                    BiofitTextButton(
                        text = "Remover esta série",
                        onClick = onDelete,
                        contentColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = {
                    val parsedLoadDisplay = weightText.trim().replace(',', '.').toDoubleOrNull()
                    val loadKg = parsedLoadDisplay?.takeIf { it >= 0.0 }?.let { weightUnit.toKg(it) }
                    val finalWeightKg = if (trackingType == ExerciseTrackingType.ASSISTED) null else loadKg
                    val finalAssistKg = if (trackingType == ExerciseTrackingType.ASSISTED) loadKg else null
                    val finalReps = if (isTimeBased) null else repsText.trim().toIntOrNull()?.takeIf { it > 0 }
                    val finalDuration = if (isTimeBased) durationText.trim().toIntOrNull()?.takeIf { it > 0 } else null
                    onSave(selectedType, finalWeightKg, finalReps, finalDuration, finalAssistKg)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
private fun ExercisesTab(
    exercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    repository: BiofitRepository,
    onQuickLog: (QuickLogTarget) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 0 = Minha Biblioteca (próprios + favoritos + tags pessoais), 1 = Catálogo completo (Todos)
    var librarySubTab by rememberSaveable { mutableIntStateOf(0) }
    var filterState by remember { mutableStateOf(ExerciseFilterState()) }
    var visibleLimit by remember(librarySubTab, filterState.hasActiveFilters) {
        mutableIntStateOf(50)
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<ExerciseWithMuscle?>(null) }
    var pendingDelete by remember { mutableStateOf<Pair<ExerciseWithMuscle, Int>?>(null) }

    val myLibraryCount = remember(exercises) {
        exercises.count { ExerciseCatalogSearchEngine.isInMyLibrary(it) }
    }
    val customTags = remember(exercises) {
        ExerciseCatalogSearchEngine.customTagsFrom(exercises)
    }

    val effectiveFilterState = remember(filterState, librarySubTab) {
        filterState.copy(onlyMyLibrary = librarySubTab == 0)
    }
    val filtered by rememberFilteredExercises(
        exercises = exercises,
        filterState = effectiveFilterState,
    )

    val shouldPaginate = librarySubTab == 1 && !filterState.hasActiveFilters
    val displayedExercises = remember(filtered, shouldPaginate, visibleLimit) {
        if (shouldPaginate && filtered.size > visibleLimit) {
            filtered.take(visibleLimit)
        } else {
            filtered
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sub-abas: Minha Biblioteca vs Catálogo Completo (Todos)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitTabPill(
                label = "Minha Biblioteca ($myLibraryCount)",
                selected = librarySubTab == 0,
                onClick = { librarySubTab = 0 },
                modifier = Modifier.weight(1f),
            )
            BiofitTabPill(
                label = "Todos (${exercises.size})",
                selected = librarySubTab == 1,
                onClick = { librarySubTab = 1 },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        ExerciseCatalogSearchAndFilters(
            filterState = filterState,
            onFilterStateChange = { filterState = it },
            customTags = customTags,
            resultCount = filtered.size,
            searchPlaceholder = "Ex.: ombros, bulgaro, remador, sapinho, taf...",
            excludedDefaultTags = setOf("Natação"),
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        BiofitSecondaryButton(
            text = "Criar exercício próprio",
            onClick = { showCreateDialog = true },
            leadingIconRes = R.drawable.ic_add,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        if (filtered.isEmpty()) {
            BiofitEmptyState(
                title = if (librarySubTab == 0 && !filterState.hasActiveFilters) {
                    "Sua biblioteca está vazia"
                } else {
                    "Nenhum exercício encontrado"
                },
                description = if (librarySubTab == 0 && !filterState.hasActiveFilters) {
                    "Crie exercícios próprios ou marque favoritos e tags pessoais na aba Todos para montar sua coleção (ex.: Reabilitação, Em casa, Mobilidade)."
                } else {
                    "Tente outro termo (com ou sem acento), limpe os filtros ou crie seu próprio exercício."
                },
                iconRes = R.drawable.ic_search,
                actionLabel = if (filterState.hasActiveFilters) "Limpar filtros" else "Criar exercício próprio",
                onActionClick = {
                    if (filterState.hasActiveFilters) {
                        filterState = filterState.cleared()
                    } else {
                        showCreateDialog = true
                    }
                },
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                items(displayedExercises, key = { it.id }) { ex ->
                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ex.namePt,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (ex.nameEn.isNotBlank() && !ex.nameEn.equals(ex.namePt, ignoreCase = true)) {
                                    Text(
                                        text = ex.nameEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            BiofitTextButton(
                                text = if (ex.isFavorite) "★" else "☆",
                                onClick = {
                                    scope.launch { repository.setExerciseFavorite(ex.id, !ex.isFavorite) }
                                },
                                contentColor = if (ex.isFavorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        ExerciseMetadataBadgeRow(exercise = ex)
                        if (ex.technicalNotes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Nota técnica: ${ex.technicalNotes}",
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
                                text = "Registrar",
                                onClick = {
                                    onQuickLog(
                                        QuickLogTarget(
                                            exerciseId = ex.id,
                                            exerciseName = ex.namePt,
                                            trackingType = ex.trackingTypeEnum,
                                        )
                                    )
                                },
                                tonal = true,
                            )
                            BiofitTextButton(text = "Editar", onClick = { editingExercise = ex })
                            BiofitTextButton(
                                text = "Duplicar",
                                onClick = { scope.launch { repository.duplicateExercise(ex.id) } },
                            )
                            BiofitTextButton(
                                text = "Apagar",
                                onClick = {
                                    scope.launch {
                                        val historyCount = repository.countExerciseHistory(ex.id)
                                        pendingDelete = ex to historyCount
                                    }
                                },
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                if (displayedExercises.size < filtered.size) {
                    item(key = "load_more_catalog_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = BiofitSpacing.xs),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Exibindo ${displayedExercises.size} de ${filtered.size} exercícios",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            BiofitSecondaryButton(
                                text = "Carregar mais (+50)",
                                onClick = { visibleLimit += 50 },
                                tonal = true,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ExerciseFormDialog(
            title = "Novo exercício próprio",
            muscleGroups = muscleGroups,
            onDismiss = { showCreateDialog = false },
            onConfirm = { form ->
                showCreateDialog = false
                scope.launch {
                    repository.createCustomExercise(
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
                }
            },
        )
    }

    editingExercise?.let { target ->
        ExerciseFormDialog(
            title = "Editar exercício",
            muscleGroups = muscleGroups,
            initialNamePt = target.namePt,
            initialNameEn = target.nameEn,
            initialMuscleId = target.primaryMuscleGroupId,
            initialSecondaryMusclesPt = target.secondaryMusclesPt,
            initialEquipment = target.equipmentPt,
            initialTrackingType = target.trackingTypeEnum,
            initialMinIncrementKg = target.minIncrementKg,
            initialInstructions = target.instructions,
            initialTechnicalNotes = target.technicalNotes,
            initialTags = target.tags,
            initialIsFavorite = target.isFavorite,
            onDismiss = { editingExercise = null },
            onConfirm = { form ->
                editingExercise = null
                scope.launch {
                    repository.updateExercise(
                        exerciseId = target.id,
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
                }
            },
        )
    }

    pendingDelete?.let { (target, historyCount) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Confirmar exclusão") },
            text = {
                Text(
                    if (historyCount > 0) {
                        "\"${target.namePt}\" aparece em $historyCount registro(s) de treinos já feitos. Ao confirmar, ele será arquivado do catálogo para preservar todo o seu histórico."
                    } else {
                        "Deseja remover \"${target.namePt}\" do catálogo? Ele também será retirado das rotinas que o utilizam."
                    }
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = if (historyCount > 0) "Arquivar" else "Apagar",
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            repository.deleteExercise(target.id, forceHardDelete = false)
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { pendingDelete = null })
            },
        )
    }
}
