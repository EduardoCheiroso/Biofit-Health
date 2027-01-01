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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.QuickSetLogResult
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.ProgressionLadderSummary
import com.biofit.health.data.dao.ProgressionStepDetail
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch

data class QuickLogTarget(
    val exerciseId: Long?,
    val exerciseName: String,
    val trackingType: ExerciseTrackingType,
)

@Composable
fun CalisthenicsLaddersTab(
    ladders: List<ProgressionLadderSummary>,
    allExercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    onOpenLadder: (ProgressionLadderSummary) -> Unit,
    onCreateLadder: (name: String, description: String, muscleId: String, type: ExerciseTrackingType) -> Unit,
    onUpdateLadder: (id: Long, name: String, description: String, muscleId: String, type: ExerciseTrackingType) -> Unit,
    onDeleteLadder: (id: Long) -> Unit,
    onQuickLog: (QuickLogTarget) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingLadder by remember { mutableStateOf<ProgressionLadderSummary?>(null) }
    var deletingLadder by remember { mutableStateOf<ProgressionLadderSummary?>(null) }

    val quickPushup = remember(allExercises) {
        allExercises.firstOrNull { it.externalId == "cal_standard_pushup" }
            ?: allExercises.firstOrNull { it.nameEn.contains("push-up", ignoreCase = true) }
    }
    val quickPlank = remember(allExercises) {
        allExercises.firstOrNull { it.externalId == "cal_front_plank" }
            ?: allExercises.firstOrNull { it.nameEn.contains("plank", ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
            contentPadding = PaddingValues(bottom = BiofitSpacing.md),
        ) {
            item(key = "quick_test_card") {
                BiofitCard(contentPadding = BiofitSpacing.sm) {
                    BiofitSectionHeader(
                        title = "Registro rápido sem carga",
                        subtitle = "Teste registrar uma flexão (só repetições) ou uma prancha (tempo em segundos) sem digitar carga — o recorde é salvo automaticamente.",
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    ) {
                        BiofitSecondaryButton(
                            text = "Flexão (reps)",
                            onClick = {
                                onQuickLog(
                                    QuickLogTarget(
                                        exerciseId = quickPushup?.id,
                                        exerciseName = quickPushup?.namePt ?: "Flexão de braços tradicional",
                                        trackingType = ExerciseTrackingType.REPS_ONLY,
                                    )
                                )
                            },
                            tonal = true,
                            modifier = Modifier.weight(1f),
                        )
                        BiofitSecondaryButton(
                            text = "Prancha (s)",
                            onClick = {
                                onQuickLog(
                                    QuickLogTarget(
                                        exerciseId = quickPlank?.id,
                                        exerciseName = quickPlank?.namePt ?: "Prancha frontal (antebraços)",
                                        trackingType = ExerciseTrackingType.TIME_SECONDS,
                                    )
                                )
                            },
                            tonal = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item(key = "create_ladder_btn") {
                BiofitPrimaryButton(
                    text = "Nova escada de progressão",
                    onClick = { showCreateDialog = true },
                    leadingIconRes = R.drawable.ic_add,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (ladders.isEmpty()) {
                item(key = "empty_ladders") {
                    BiofitEmptyState(
                        title = "Nenhuma escada cadastrada",
                        description = "Monte uma escada de progressão de calistenia do nível iniciante ao avançado.",
                        iconRes = R.drawable.ic_evolution,
                    )
                }
            } else {
                items(ladders, key = { it.id }) { ladder ->
                    val progress = if (ladder.stepCount > 0) {
                        ladder.completedStepCount.toFloat() / ladder.stepCount.toFloat()
                    } else {
                        0f
                    }

                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        BiofitSectionHeader(
                            title = ladder.name,
                            subtitle = "${ladder.primaryMuscleNamePt} • ${ladder.trackingTypeEnum.shortLabelPt}",
                            badgeText = "${ladder.completedStepCount}/${ladder.stepCount} degraus",
                        )

                        if (ladder.stepCount > 0) {
                            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }

                        if (ladder.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                            Text(
                                text = ladder.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            BiofitSecondaryButton(
                                text = "Abrir degraus",
                                onClick = { onOpenLadder(ladder) },
                                tonal = true,
                            )
                            BiofitTextButton(text = "Editar", onClick = { editingLadder = ladder })
                            BiofitTextButton(
                                text = "Apagar",
                                onClick = { deletingLadder = ladder },
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ProgressionLadderFormDialog(
            title = "Nova escada de progressão",
            muscleGroups = muscleGroups,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc, muscleId, type ->
                showCreateDialog = false
                onCreateLadder(name, desc, muscleId, type)
            },
        )
    }

    editingLadder?.let { target ->
        ProgressionLadderFormDialog(
            title = "Editar escada",
            muscleGroups = muscleGroups,
            initialName = target.name,
            initialDescription = target.description,
            initialMuscleId = target.primaryMuscleGroupId,
            initialTrackingType = target.trackingTypeEnum,
            onDismiss = { editingLadder = null },
            onConfirm = { name, desc, muscleId, type ->
                editingLadder = null
                onUpdateLadder(target.id, name, desc, muscleId, type)
            },
        )
    }

    deletingLadder?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingLadder = null },
            title = { Text("Apagar escada?") },
            text = {
                Text("Deseja apagar a escada \"${target.name}\" e seus degraus? Os exercícios e recordes já registrados não serão apagados.")
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Apagar",
                    onClick = {
                        deletingLadder = null
                        onDeleteLadder(target.id)
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { deletingLadder = null })
            },
        )
    }
}

@Composable
fun ProgressionLadderDetailView(
    ladder: ProgressionLadderSummary,
    repository: BiofitRepository,
    allExercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    onBack: () -> Unit,
    onQuickLog: (QuickLogTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val steps by repository.observeProgressionSteps(ladder.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showAddStep by remember { mutableStateOf(false) }
    var editingStep by remember { mutableStateOf<ProgressionStepDetail?>(null) }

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
                    contentDescription = "Voltar para escadas",
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Escada: ${ladder.name}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${ladder.primaryMuscleNamePt} • ${ladder.completedStepCount}/${ladder.stepCount} dominados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (ladder.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            BiofitCard(contentPadding = BiofitSpacing.sm) {
                Text(
                    text = "Orientação de progressão segura",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = ladder.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        BiofitPrimaryButton(
            text = "Adicionar degrau",
            onClick = { showAddStep = true },
            leadingIconRes = R.drawable.ic_add,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        if (steps.isEmpty()) {
            BiofitEmptyState(
                title = "Nenhum degrau nesta escada",
                description = "Toque em \"Adicionar degrau\" para montar a progressão do mais fácil ao mais avançado.",
                iconRes = R.drawable.ic_evolution,
                actionLabel = "Adicionar degrau",
                onActionClick = { showAddStep = true },
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                contentPadding = PaddingValues(bottom = BiofitSpacing.md),
            ) {
                itemsIndexed(steps, key = { _, step -> step.id }) { index, step ->
                    BiofitCard(contentPadding = BiofitSpacing.sm) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Degrau ${index + 1} • ${step.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                            FilterChip(
                                selected = step.isCompleted,
                                onClick = {
                                    scope.launch {
                                        repository.toggleProgressionStepCompleted(step.id)
                                    }
                                },
                                label = { Text(if (step.isCompleted) "Dominado" else "Em prática") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append("Registro: ${step.trackingTypeEnum.labelPt}")
                                if (step.targetHint.isNotBlank()) {
                                    append(" • Meta: ${step.targetHint}")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (!step.exerciseNamePt.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Vinculado ao catálogo: ${step.exerciseNamePt}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (step.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = step.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            BiofitSecondaryButton(
                                text = "Registrar",
                                onClick = {
                                    onQuickLog(
                                        QuickLogTarget(
                                            exerciseId = step.exerciseId,
                                            exerciseName = step.exerciseNamePt ?: step.title,
                                            trackingType = step.trackingTypeEnum,
                                        )
                                    )
                                },
                                tonal = true,
                            )
                            BiofitTextButton(
                                text = "Subir",
                                onClick = {
                                    scope.launch {
                                        repository.moveProgressionStep(ladder.id, step.id, moveUp = true)
                                    }
                                },
                                enabled = index > 0,
                            )
                            BiofitTextButton(
                                text = "Descer",
                                onClick = {
                                    scope.launch {
                                        repository.moveProgressionStep(ladder.id, step.id, moveUp = false)
                                    }
                                },
                                enabled = index < steps.lastIndex,
                            )
                            BiofitTextButton(text = "Editar", onClick = { editingStep = step })
                            BiofitTextButton(
                                text = "Remover",
                                onClick = {
                                    scope.launch {
                                        repository.deleteProgressionStep(ladder.id, step.id)
                                    }
                                },
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddStep) {
        ProgressionStepFormDialog(
            title = "Novo degrau",
            initialTrackingType = ladder.trackingTypeEnum,
            allExercises = allExercises,
            muscleGroups = muscleGroups,
            onDismiss = { showAddStep = false },
            onConfirm = { stepTitle, targetHint, trackingType, exerciseId, notes ->
                showAddStep = false
                scope.launch {
                    repository.addProgressionStep(
                        ladderId = ladder.id,
                        title = stepTitle,
                        targetHint = targetHint,
                        trackingType = trackingType,
                        exerciseId = exerciseId,
                        notes = notes,
                    )
                }
            },
        )
    }

    editingStep?.let { target ->
        ProgressionStepFormDialog(
            title = "Editar degrau",
            initialTitle = target.title,
            initialTargetHint = target.targetHint,
            initialTrackingType = target.trackingTypeEnum,
            initialExerciseId = target.exerciseId,
            initialNotes = target.notes,
            allExercises = allExercises,
            muscleGroups = muscleGroups,
            onDismiss = { editingStep = null },
            onConfirm = { stepTitle, targetHint, trackingType, exerciseId, notes ->
                editingStep = null
                scope.launch {
                    repository.updateProgressionStep(
                        stepId = target.id,
                        title = stepTitle,
                        targetHint = targetHint,
                        trackingType = trackingType,
                        exerciseId = exerciseId,
                        notes = notes,
                    )
                }
            },
        )
    }
}

@Composable
fun ProgressionLadderFormDialog(
    title: String,
    muscleGroups: List<MuscleGroupEntity>,
    initialName: String = "",
    initialDescription: String = "",
    initialMuscleId: String = "chest",
    initialTrackingType: ExerciseTrackingType = ExerciseTrackingType.REPS_ONLY,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, muscleId: String, type: ExerciseTrackingType) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var selectedMuscleId by remember {
        mutableStateOf(
            muscleGroups.firstOrNull { it.id == initialMuscleId }?.id
                ?: muscleGroups.firstOrNull()?.id
                ?: "other"
        )
    }
    var selectedType by remember { mutableStateOf(initialTrackingType) }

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
                    label = "Nome da escada (ex.: Handstand / Flexão)",
                )

                Text(
                    text = "Grupo muscular principal",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    muscleGroups.forEach { group ->
                        FilterChip(
                            selected = selectedMuscleId == group.id,
                            onClick = { selectedMuscleId = group.id },
                            label = { Text(group.namePt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                Text(
                    text = "Tipo de registro padrão",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    ExerciseTrackingType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.shortLabelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                BiofitTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Orientação de segurança / critérios (opcional)",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = { onConfirm(name.trim(), description.trim(), selectedMuscleId, selectedType) },
                enabled = name.isNotBlank(),
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun ProgressionStepFormDialog(
    title: String,
    allExercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    initialTitle: String = "",
    initialTargetHint: String = "",
    initialTrackingType: ExerciseTrackingType = ExerciseTrackingType.REPS_ONLY,
    initialExerciseId: Long? = null,
    initialNotes: String = "",
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        targetHint: String,
        trackingType: ExerciseTrackingType,
        exerciseId: Long?,
        notes: String,
    ) -> Unit,
) {
    var stepTitle by remember { mutableStateOf(initialTitle) }
    var targetHint by remember { mutableStateOf(initialTargetHint) }
    var trackingType by remember { mutableStateOf(initialTrackingType) }
    var linkedExerciseId by remember { mutableStateOf(initialExerciseId) }
    var notes by remember { mutableStateOf(initialNotes) }
    var showExercisePicker by remember { mutableStateOf(false) }

    val linkedExercise = remember(allExercises, linkedExerciseId) {
        allExercises.firstOrNull { it.id == linkedExerciseId }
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
                    value = stepTitle,
                    onValueChange = { stepTitle = it },
                    label = "Nome do degrau *",
                )
                BiofitTextField(
                    value = targetHint,
                    onValueChange = { targetHint = it },
                    label = "Meta sugerida (ex.: 3×10–12 reps ou 3×30s)",
                )

                Text(
                    text = "Tipo de registro deste degrau",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    ExerciseTrackingType.entries.forEach { type ->
                        FilterChip(
                            selected = trackingType == type,
                            onClick = { trackingType = type },
                            label = { Text(type.shortLabelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                Text(
                    text = trackingType.descriptionPt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = "Exercício do catálogo (opcional)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (linkedExercise != null) {
                    Text(
                        text = "Vinculado: ${linkedExercise.namePt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    BiofitSecondaryButton(
                        text = if (linkedExercise == null) "Vincular exercício" else "Trocar exercício",
                        onClick = { showExercisePicker = true },
                    )
                    if (linkedExercise != null) {
                        BiofitTextButton(text = "Desvincular", onClick = { linkedExerciseId = null })
                    }
                }

                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notas técnicas / postura (opcional)",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = {
                    onConfirm(
                        stepTitle.trim(),
                        targetHint.trim(),
                        trackingType,
                        linkedExerciseId,
                        notes.trim(),
                    )
                },
                enabled = stepTitle.isNotBlank(),
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )

    if (showExercisePicker) {
        ExercisePickerDialog(
            exercises = allExercises,
            muscleGroups = muscleGroups,
            onDismiss = { showExercisePicker = false },
            onSelectExercise = { ex ->
                linkedExerciseId = ex.id
                if (stepTitle.isBlank()) {
                    stepTitle = ex.namePt
                }
                trackingType = ex.trackingTypeEnum
                showExercisePicker = false
            },
            onCreateCustomExercise = {
                showExercisePicker = false
            },
            showCreateButton = false,
        )
    }
}

@Composable
fun QuickSetLogDialog(
    target: QuickLogTarget,
    onDismiss: () -> Unit,
    onConfirm: (weightKg: Double?, assistanceKg: Double?, reps: Int?, durationSeconds: Int?, notes: String) -> Unit,
) {
    var weightText by remember { mutableStateOf("") }
    var assistanceText by remember { mutableStateOf("") }
    var repsText by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val parsedWeight = weightText.replace(',', '.').toDoubleOrNull()
    val parsedAssistance = assistanceText.replace(',', '.').toDoubleOrNull()
    val parsedReps = repsText.toIntOrNull()
    val parsedDuration = durationText.toIntOrNull()

    val canSubmit = when (target.trackingType) {
        ExerciseTrackingType.REPS_ONLY -> (parsedReps ?: 0) > 0
        ExerciseTrackingType.TIME_SECONDS -> (parsedDuration ?: 0) > 0
        ExerciseTrackingType.WEIGHT_REPS -> (parsedWeight ?: 0.0) > 0.0 && (parsedReps ?: 0) > 0
        ExerciseTrackingType.EXTRA_WEIGHT -> (parsedWeight ?: 0.0) >= 0.0 && weightText.isNotBlank() && (parsedReps ?: 0) > 0
        ExerciseTrackingType.ASSISTED -> (parsedAssistance ?: -1.0) >= 0.0 && assistanceText.isNotBlank() && (parsedReps ?: 0) > 0
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(target.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = target.trackingType.labelPt,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                when (target.trackingType) {
                    ExerciseTrackingType.REPS_ONLY -> {
                        Text(
                            text = "Peso corporal — não precisa informar carga.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BiofitTextField(
                            value = repsText,
                            onValueChange = { repsText = it.filter(Char::isDigit) },
                            label = "Repetições *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            listOf(5, 8, 10, 12, 15, 20).forEach { preset ->
                                FilterChip(
                                    selected = parsedReps == preset,
                                    onClick = { repsText = preset.toString() },
                                    label = { Text("$preset reps") },
                                )
                            }
                        }
                    }

                    ExerciseTrackingType.TIME_SECONDS -> {
                        Text(
                            text = "Isometria / tempo — não precisa informar carga.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BiofitTextField(
                            value = durationText,
                            onValueChange = { durationText = it.filter(Char::isDigit) },
                            label = "Tempo em segundos *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            listOf(15, 30, 45, 60, 90).forEach { preset ->
                                FilterChip(
                                    selected = parsedDuration == preset,
                                    onClick = { durationText = preset.toString() },
                                    label = { Text("${preset}s") },
                                )
                            }
                        }
                    }

                    ExerciseTrackingType.WEIGHT_REPS -> {
                        BiofitTextField(
                            value = weightText,
                            onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                            label = "Carga (kg) *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        BiofitTextField(
                            value = repsText,
                            onValueChange = { repsText = it.filter(Char::isDigit) },
                            label = "Repetições *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }

                    ExerciseTrackingType.EXTRA_WEIGHT -> {
                        BiofitTextField(
                            value = weightText,
                            onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                            label = "Peso extra adicionado (+kg) *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        BiofitTextField(
                            value = repsText,
                            onValueChange = { repsText = it.filter(Char::isDigit) },
                            label = "Repetições *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }

                    ExerciseTrackingType.ASSISTED -> {
                        BiofitTextField(
                            value = assistanceText,
                            onValueChange = { assistanceText = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                            label = "Alívio / assistência (-kg) *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        BiofitTextField(
                            value = repsText,
                            onValueChange = { repsText = it.filter(Char::isDigit) },
                            label = "Repetições *",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }

                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Observação (opcional)",
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Registrar série",
                onClick = {
                    onConfirm(
                        if (target.trackingType == ExerciseTrackingType.WEIGHT_REPS ||
                            target.trackingType == ExerciseTrackingType.EXTRA_WEIGHT
                        ) parsedWeight else null,
                        if (target.trackingType == ExerciseTrackingType.ASSISTED) parsedAssistance else null,
                        if (target.trackingType != ExerciseTrackingType.TIME_SECONDS) parsedReps else null,
                        if (target.trackingType == ExerciseTrackingType.TIME_SECONDS) parsedDuration else null,
                        notes,
                    )
                },
                enabled = canSubmit,
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun QuickLogFeedbackDialog(
    exerciseName: String,
    result: QuickSetLogResult,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (result.isNewRecord) "Novo recorde!" else "Série registrada",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "$exerciseName: ${result.formattedMetric}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (result.isNewRecord && result.previousBestFormatted != null) {
                    Text(
                        text = "Superou sua marca anterior (${result.previousBestFormatted}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (result.isNewRecord) {
                    Text(
                        text = "Primeira melhor marca salva na aba Recordes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (result.previousBestFormatted != null) {
                    Text(
                        text = "Seu recorde atual continua sendo ${result.previousBestFormatted}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(text = "OK", onClick = onDismiss)
        },
    )
}
