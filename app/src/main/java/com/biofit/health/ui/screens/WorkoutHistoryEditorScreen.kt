package com.biofit.health.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.WorkoutChangeScope
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.data.entity.WorkoutExerciseEntity
import com.biofit.health.data.entity.WorkoutSetEntity
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutHistoryEditorScreen(
    sessionId: Long,
    repository: BiofitRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sessionFlow = remember(sessionId) { repository.observeSessionById(sessionId) }
    val exercisesFlow = remember(sessionId) { repository.observeSessionExercises(sessionId) }
    val setsFlow = remember(sessionId) { repository.observeSessionSets(sessionId) }

    val session by sessionFlow.collectAsStateWithLifecycle(initialValue = null)
    val exercises by exercisesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSets by setsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    val scope = rememberCoroutineScope()
    val setsByExercise = remember(allSets) { allSets.groupBy { it.workoutExerciseId } }

    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var exerciseIdToDelete by remember { mutableStateOf<Long?>(null) }
    var isSavingAsRoutine by remember { mutableStateOf(false) }
    var savedRoutineFeedback by remember { mutableStateOf<String?>(null) }

    var titleDraft by remember(sessionId) { mutableStateOf("") }
    var notesDraft by remember(sessionId) { mutableStateOf("") }
    var initializedSessionId by remember(sessionId) { mutableStateOf<Long?>(null) }

    LaunchedEffect(session?.id) {
        val current = session
        if (current != null && initializedSessionId != current.id) {
            initializedSessionId = current.id
            titleDraft = current.routineNameSnapshot
            notesDraft = current.notes
        }
    }

    val dateTimeFormatter = remember {
        SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale("pt", "BR"))
    }

    val currentSession = session
    if (currentSession == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(BiofitSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
        ) {
            BiofitSecondaryButton(
                text = "Voltar",
                onClick = onBack,
                leadingIconRes = R.drawable.ic_arrow_back,
            )
            BiofitEmptyState(
                title = "Carregando treino...",
                description = "Aguarde um instante enquanto buscamos as séries salvas.",
                iconRes = R.drawable.ic_workout,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        // Cabeçalho com Voltar + Excluir
        item(key = "header_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BiofitSecondaryButton(
                    text = "Voltar",
                    onClick = onBack,
                    leadingIconRes = R.drawable.ic_arrow_back,
                )

                BiofitTextButton(
                    text = "Excluir treino",
                    onClick = { showDeleteConfirm = true },
                    contentColor = MaterialTheme.colorScheme.error,
                )
            }
        }

        // Resumo rápido do dia (volume, séries válidas e duração)
        item(key = "session_day_summary") {
            val workingSets = remember(allSets) { allSets.filter { it.isCompleted && !it.isWarmup } }
            val sessionVolumeKg = remember(workingSets) {
                workingSets.sumOf { s ->
                    val w = s.weightKg ?: 0.0
                    val r = s.reps ?: 0
                    if (w > 0.0 && r > 0) w * r else 0.0
                }
            }
            val durationMin = remember(currentSession) {
                val end = currentSession.finishedAt ?: currentSession.startedAt
                ((end - currentSession.startedAt).coerceAtLeast(0L) / 60_000L).toInt()
            }
            BiofitCard(
                contentPadding = BiofitSpacing.sm,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "Resumo do treino",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append("${exercises.size} exercícios • ${workingSets.size} séries válidas")
                        if (sessionVolumeKg > 0.0) {
                            append(" • ${weightUnit.formatWithUnit(sessionVolumeKg)} vol.")
                        }
                        if (durationMin > 0) {
                            append(" • ${durationMin} min")
                        }
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (exercises.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                    BiofitSecondaryButton(
                        text = if (isSavingAsRoutine) "Salvando rotina..." else "Salvar como rotina",
                        onClick = {
                            if (isSavingAsRoutine) return@BiofitSecondaryButton
                            scope.launch {
                                isSavingAsRoutine = true
                                try {
                                    val saved = repository.saveSessionAsRoutine(
                                        sessionId = currentSession.id,
                                        customName = titleDraft.trim().ifBlank { currentSession.routineNameSnapshot },
                                    )
                                    savedRoutineFeedback = if (saved != null) {
                                        "Rotina \"${saved.routineName}\" salva (${saved.exerciseCount} exercício(s)). Disponível na aba Rotinas."
                                    } else {
                                        "Não foi possível salvar este treino como rotina."
                                    }
                                } finally {
                                    isSavingAsRoutine = false
                                }
                            }
                        },
                        leadingIconRes = R.drawable.ic_add,
                        enabled = !isSavingAsRoutine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (savedRoutineFeedback != null) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Text(
                        text = savedRoutineFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        // Cartão de detalhes da sessão e data
        item(key = "session_meta") {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Editar treino concluído",
                    subtitle = "Qualquer alteração de data, carga, série ou aquecimento recalcula automaticamente Evolução, Painel e Recordes.",
                )

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                // Data do treino
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(BiofitSpacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Data do treino",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = dateTimeFormatter.format(Date(currentSession.startedAt)),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        BiofitPrimaryButton(
                            text = "Alterar data",
                            onClick = { showDatePicker = true },
                            leadingIconRes = R.drawable.ic_calendar,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                BiofitTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = "Nome do treino",
                )

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                BiofitTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    label = "Notas gerais do treino",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                )

                val hasMetadataChanges = titleDraft.trim() != currentSession.routineNameSnapshot ||
                    notesDraft.trim() != currentSession.notes

                if (hasMetadataChanges) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                    BiofitPrimaryButton(
                        text = "Salvar nome e notas",
                        onClick = {
                            scope.launch {
                                repository.updateSessionMetadata(
                                    sessionId = currentSession.id,
                                    routineName = titleDraft,
                                    notes = notesDraft,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Lista de exercícios e séries editáveis
        if (exercises.isEmpty()) {
            item(key = "no_exercises") {
                BiofitEmptyState(
                    title = "Sem exercícios registrados",
                    description = "Este treino não possui exercícios salvos.",
                    iconRes = R.drawable.ic_workout,
                )
            }
        } else {
            items(
                items = exercises,
                key = { it.id },
            ) { workoutEx ->
                HistoryExerciseEditorCard(
                    workoutExercise = workoutEx,
                    sets = setsByExercise[workoutEx.id].orEmpty(),
                    weightUnit = weightUnit,
                    repository = repository,
                    onRequestRemoveExercise = { exerciseIdToDelete = workoutEx.id },
                )
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(BiofitSpacing.md)) }
    }

    if (showDatePicker) {
        val currentLocalDate = remember(currentSession.startedAt) {
            Instant.ofEpochMilli(currentSession.startedAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
        }
        val initialUtcMillis = remember(currentLocalDate) {
            currentLocalDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialUtcMillis,
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                BiofitTextButton(
                    text = "Confirmar",
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        showDatePicker = false
                        if (selectedMillis != null) {
                            val pickedDate = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            scope.launch {
                                repository.updateSessionDate(
                                    sessionId = currentSession.id,
                                    newDate = pickedDate,
                                )
                            }
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { showDatePicker = false })
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Excluir treino concluído?") },
            text = {
                Text(
                    "Esta ação apaga permanentemente \"${currentSession.routineNameSnapshot}\" e todas as suas séries. " +
                        "Volume mensal, sequência semanal e recordes serão recalculados automaticamente."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            repository.deleteCompletedSession(currentSession.id)
                            onBack()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { showDeleteConfirm = false })
            },
        )
    }

    exerciseIdToDelete?.let { targetExId ->
        val exName = exercises.firstOrNull { it.id == targetExId }?.exerciseNameSnapshot ?: "este exercício"
        AlertDialog(
            onDismissRequest = { exerciseIdToDelete = null },
            title = { Text("Remover exercício do treino?") },
            text = { Text("Todas as séries de \"$exName\" nesta sessão serão removidas e os indicadores serão recalculados.") },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Remover",
                    onClick = {
                        exerciseIdToDelete = null
                        scope.launch {
                            repository.removeWorkoutExercise(
                                sessionId = currentSession.id,
                                workoutExerciseId = targetExId,
                                scope = WorkoutChangeScope.ONLY_TODAY,
                            )
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(text = "Cancelar", onClick = { exerciseIdToDelete = null })
            },
        )
    }
}

@Composable
private fun HistoryExerciseEditorCard(
    workoutExercise: WorkoutExerciseEntity,
    sets: List<WorkoutSetEntity>,
    weightUnit: WeightUnit,
    repository: BiofitRepository,
    onRequestRemoveExercise: () -> Unit,
) {
    val trackingType = remember(workoutExercise.trackingTypeSnapshot) {
        ExerciseTrackingType.fromName(workoutExercise.trackingTypeSnapshot)
    }
    val scope = rememberCoroutineScope()
    var notesDraft by remember(workoutExercise.id) { mutableStateOf(workoutExercise.notes) }

    BiofitCard(contentPadding = BiofitSpacing.sm) {
        BiofitSectionHeader(
            title = workoutExercise.exerciseNameSnapshot,
            subtitle = trackingType.labelPt,
            trailing = {
                BiofitTextButton(
                    text = "Remover",
                    onClick = onRequestRemoveExercise,
                    contentColor = MaterialTheme.colorScheme.error,
                )
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        BiofitTextField(
            value = notesDraft,
            onValueChange = { newText ->
                notesDraft = newText
                scope.launch {
                    repository.updateWorkoutExerciseNotes(workoutExercise.id, newText)
                }
            },
            label = "Notas do exercício",
            singleLine = false,
            maxLines = 3,
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        sets.forEachIndexed { index, setItem ->
            HistorySetEditorRow(
                setItem = setItem,
                trackingType = trackingType,
                weightUnit = weightUnit,
                onSaveValues = { wKg, aKg, reps, dur ->
                    scope.launch {
                        repository.updateWorkoutSetValues(
                            setId = setItem.id,
                            weightKg = wKg,
                            assistanceKg = aKg,
                            reps = reps,
                            durationSeconds = dur,
                        )
                    }
                },
                onToggleFlags = { isWarmup, isDropSet ->
                    scope.launch {
                        repository.updateWorkoutSetFlags(
                            setId = setItem.id,
                            isWarmup = isWarmup,
                            isDropSet = isDropSet,
                        )
                    }
                },
                onDelete = {
                    scope.launch {
                        repository.deleteWorkoutSet(workoutExercise.id, setItem.id)
                    }
                },
            )
            if (index < sets.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = BiofitSpacing.xs),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        BiofitSecondaryButton(
            text = "Adicionar série",
            onClick = {
                scope.launch {
                    repository.addCompletedSetToHistoryExercise(workoutExercise.id)
                }
            },
            leadingIconRes = R.drawable.ic_add,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HistorySetEditorRow(
    setItem: WorkoutSetEntity,
    trackingType: ExerciseTrackingType,
    weightUnit: WeightUnit,
    onSaveValues: (weightKg: Double?, assistanceKg: Double?, reps: Int?, durationSeconds: Int?) -> Unit,
    onToggleFlags: (isWarmup: Boolean, isDropSet: Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var weightText by remember(setItem.id, weightUnit) {
        mutableStateOf(
            when (trackingType) {
                ExerciseTrackingType.ASSISTED -> weightUnit.formatForInput(setItem.assistanceKg)
                else -> weightUnit.formatForInput(setItem.weightKg)
            }
        )
    }
    var repsText by remember(setItem.id) {
        mutableStateOf(setItem.reps?.toString() ?: "")
    }
    var durationText by remember(setItem.id) {
        mutableStateOf(setItem.durationSeconds?.toString() ?: "")
    }

    fun persistCurrent(wStr: String, rStr: String, dStr: String) {
        val parsedNumber = wStr.replace(',', '.').toDoubleOrNull()
        val weightKg = when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS,
            ExerciseTrackingType.EXTRA_WEIGHT -> parsedNumber?.let { weightUnit.toKg(it) }
            else -> setItem.weightKg
        }
        val assistanceKg = when (trackingType) {
            ExerciseTrackingType.ASSISTED -> parsedNumber?.let { weightUnit.toKg(it) }
            else -> setItem.assistanceKg
        }
        val reps = rStr.toIntOrNull()
        val duration = dStr.toIntOrNull()
        onSaveValues(weightKg, assistanceKg, reps, duration)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Série ${setItem.setNumber}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = setItem.isWarmup,
                    onClick = { onToggleFlags(!setItem.isWarmup, false) },
                    label = { Text("Aquec.", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                FilterChip(
                    selected = setItem.isDropSet,
                    onClick = { onToggleFlags(false, !setItem.isDropSet) },
                    label = { Text("Drop", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                BiofitTextButton(
                    text = "Apagar",
                    onClick = onDelete,
                    contentColor = MaterialTheme.colorScheme.error,
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (trackingType == ExerciseTrackingType.WEIGHT_REPS ||
                trackingType == ExerciseTrackingType.EXTRA_WEIGHT ||
                trackingType == ExerciseTrackingType.ASSISTED
            ) {
                val label = when (trackingType) {
                    ExerciseTrackingType.ASSISTED -> "Alívio (${weightUnit.symbol})"
                    ExerciseTrackingType.EXTRA_WEIGHT -> "+Carga (${weightUnit.symbol})"
                    else -> "Carga (${weightUnit.symbol})"
                }
                BiofitTextField(
                    value = weightText,
                    onValueChange = { next ->
                        weightText = next
                        persistCurrent(next, repsText, durationText)
                    },
                    label = label,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            if (trackingType != ExerciseTrackingType.TIME_SECONDS) {
                BiofitTextField(
                    value = repsText,
                    onValueChange = { next ->
                        repsText = next.filter { it.isDigit() }
                        persistCurrent(weightText, repsText, durationText)
                    },
                    label = "Reps",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            } else {
                BiofitTextField(
                    value = durationText,
                    onValueChange = { next ->
                        durationText = next.filter { it.isDigit() }
                        persistCurrent(weightText, repsText, durationText)
                    },
                    label = "Tempo (seg)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
