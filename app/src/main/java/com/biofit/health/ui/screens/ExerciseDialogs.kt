package com.biofit.health.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biofit.health.R
import com.biofit.health.data.ExerciseCatalogSearchEngine
import com.biofit.health.data.ExerciseFilterState
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.data.dao.RoutineExerciseDetail
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.MuscleGroupEntity
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.components.ExerciseCatalogSearchAndFilters
import com.biofit.health.ui.components.ExerciseMetadataBadgeRow
import com.biofit.health.ui.components.rememberFilteredExercises
import com.biofit.health.ui.theme.BiofitSpacing

@Composable
fun RoutineEditorDialog(
    title: String,
    initialName: String,
    initialNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, notes: String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm)) {
                BiofitTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Nome da rotina (ex.: Treino A)",
                )
                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Observações (opcional)",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                onClick = { onConfirm(name.trim(), notes.trim()) },
                enabled = name.isNotBlank(),
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

data class ExerciseFormResult(
    val namePt: String,
    val nameEn: String,
    val primaryMuscleGroupId: String,
    val secondaryMusclesPt: String,
    val equipmentPt: String,
    val trackingType: ExerciseTrackingType,
    val minIncrementKg: Double?,
    val instructions: String,
    val technicalNotes: String,
    val tags: String,
    val isFavorite: Boolean,
)

@Composable
fun ExerciseFormDialog(
    title: String,
    muscleGroups: List<MuscleGroupEntity>,
    initialNamePt: String = "",
    initialNameEn: String = "",
    initialMuscleId: String = "chest",
    initialSecondaryMusclesPt: String = "",
    initialEquipment: String = "Halteres",
    initialTrackingType: ExerciseTrackingType = ExerciseTrackingType.WEIGHT_REPS,
    initialMinIncrementKg: Double? = null,
    initialInstructions: String = "",
    initialTechnicalNotes: String = "",
    initialTags: String = "",
    initialIsFavorite: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (ExerciseFormResult) -> Unit,
) {
    var namePt by remember { mutableStateOf(initialNamePt) }
    var nameEn by remember { mutableStateOf(initialNameEn) }
    var selectedMuscleId by remember {
        mutableStateOf(
            muscleGroups.firstOrNull { it.id == initialMuscleId }?.id
                ?: muscleGroups.firstOrNull()?.id
                ?: "other"
        )
    }
    var secondaryMusclesPt by remember { mutableStateOf(initialSecondaryMusclesPt) }
    var equipment by remember { mutableStateOf(initialEquipment) }
    var trackingType by remember { mutableStateOf(initialTrackingType) }
    var minIncrementText by remember {
        mutableStateOf(
            initialMinIncrementKg?.let { inc ->
                if (inc % 1.0 == 0.0) inc.toInt().toString() else inc.toString()
            }.orEmpty()
        )
    }
    var instructions by remember { mutableStateOf(initialInstructions) }
    var technicalNotes by remember { mutableStateOf(initialTechnicalNotes) }
    var tags by remember { mutableStateOf(initialTags) }
    var isFavorite by remember { mutableStateOf(initialIsFavorite) }

    val suggestedTags = listOf("Reabilitação", "Em casa", "Mobilidade", "Aquecimento", "Unilateral")

    val commonEquipment = listOf(
        "Peso corporal",
        "Halteres",
        "Barra",
        "Polia / Cabo",
        "Máquina",
        "Elástico",
        "Kettlebell",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTextField(
                    value = namePt,
                    onValueChange = { namePt = it },
                    label = "Nome em português *",
                )
                BiofitTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = "Apelido / nome em inglês (opcional)",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    FilterChip(
                        selected = isFavorite,
                        onClick = { isFavorite = !isFavorite },
                        label = { Text(if (isFavorite) "★ Favorito" else "☆ Marcar como favorito") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }

                Text(
                    text = "Tipo de registro",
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
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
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

                BiofitTextField(
                    value = secondaryMusclesPt,
                    onValueChange = { secondaryMusclesPt = it },
                    label = "Músculos secundários (opcional, ex.: Tríceps, Ombros)",
                )

                Text(
                    text = "Equipamento",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    commonEquipment.forEach { eq ->
                        FilterChip(
                            selected = equipment.equals(eq, ignoreCase = true),
                            onClick = {
                                equipment = eq
                                if (eq == "Peso corporal" && trackingType == ExerciseTrackingType.WEIGHT_REPS) {
                                    trackingType = ExerciseTrackingType.REPS_ONLY
                                }
                            },
                            label = { Text(eq) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                BiofitTextField(
                    value = equipment,
                    onValueChange = { equipment = it },
                    label = "Ou digite outro equipamento",
                )

                if (trackingType == ExerciseTrackingType.WEIGHT_REPS ||
                    trackingType == ExerciseTrackingType.EXTRA_WEIGHT ||
                    trackingType == ExerciseTrackingType.ASSISTED
                ) {
                    Text(
                        text = "Menor incremento do aparelho (kg)",
                        style = MaterialTheme.typography.labelLarge,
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
                                selected = minIncrementText.replace(',', '.') == preset,
                                onClick = { minIncrementText = preset },
                                label = { Text("${preset.replace('.', ',')} kg") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }
                    BiofitTextField(
                        value = minIncrementText,
                        onValueChange = { raw ->
                            minIncrementText = raw.filter { c -> c.isDigit() || c == '.' || c == ',' }
                        },
                        label = "Menor incremento em kg (vazio = padrão 2 kg)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }

                Text(
                    text = "Tags / coleções",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    val currentTagSet = tags.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                    suggestedTags.forEach { preset ->
                        val active = preset.lowercase() in currentTagSet
                        FilterChip(
                            selected = active,
                            onClick = {
                                val list = tags.split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
                                if (active) {
                                    list.removeAll { it.equals(preset, ignoreCase = true) }
                                } else {
                                    list.add(preset)
                                }
                                tags = list.joinToString(", ")
                            },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                BiofitTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = "Tags separadas por vírgula (ex.: Reabilitação, Em casa)",
                )

                BiofitTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = "Instruções passo a passo (opcional)",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                )

                BiofitTextField(
                    value = technicalNotes,
                    onValueChange = { technicalNotes = it },
                    label = "Notas técnicas / posturais (opcional)",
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
                    val parsedIncrement = minIncrementText.replace(',', '.').toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                    onConfirm(
                        ExerciseFormResult(
                            namePt = namePt.trim(),
                            nameEn = nameEn.trim(),
                            primaryMuscleGroupId = selectedMuscleId,
                            secondaryMusclesPt = secondaryMusclesPt.trim(),
                            equipmentPt = equipment.trim(),
                            trackingType = trackingType,
                            minIncrementKg = parsedIncrement,
                            instructions = instructions.trim(),
                            technicalNotes = technicalNotes.trim(),
                            tags = tags.trim(),
                            isFavorite = isFavorite,
                        )
                    )
                },
                enabled = namePt.isNotBlank(),
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun RoutineExerciseConfigDialog(
    detail: RoutineExerciseDetail,
    onDismiss: () -> Unit,
    onConfirm: (sets: Int, repsMin: Int, repsMax: Int, durationSec: Int?, restSec: Int, notes: String) -> Unit,
) {
    val isTimeBased = detail.trackingTypeEnum == ExerciseTrackingType.TIME_SECONDS
    var setsText by remember { mutableStateOf(detail.targetSets.toString()) }
    var repsMinText by remember { mutableStateOf(detail.targetRepsMin.toString()) }
    var repsMaxText by remember { mutableStateOf(detail.targetRepsMax.toString()) }
    var durationText by remember { mutableStateOf((detail.targetDurationSeconds ?: 30).toString()) }
    var restText by remember { mutableStateOf(detail.restSeconds.toString()) }
    var notes by remember { mutableStateOf(detail.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(detail.exerciseNamePt, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = detail.trackingTypeEnum.labelPt,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    BiofitTextField(
                        value = setsText,
                        onValueChange = { setsText = it.filter(Char::isDigit) },
                        label = "Séries",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = restText,
                        onValueChange = { restText = it.filter(Char::isDigit) },
                        label = "Descanso (s)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (isTimeBased) {
                    BiofitTextField(
                        value = durationText,
                        onValueChange = { durationText = it.filter(Char::isDigit) },
                        label = "Tempo alvo (segundos)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                        BiofitTextField(
                            value = repsMinText,
                            onValueChange = { repsMinText = it.filter(Char::isDigit) },
                            label = "Reps mín.",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        BiofitTextField(
                            value = repsMaxText,
                            onValueChange = { repsMaxText = it.filter(Char::isDigit) },
                            label = "Reps máx.",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Nota para este exercício na rotina",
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
                    val sets = setsText.toIntOrNull()?.coerceIn(1, 20) ?: detail.targetSets
                    val min = repsMinText.toIntOrNull()?.coerceIn(1, 100) ?: detail.targetRepsMin
                    val max = repsMaxText.toIntOrNull()?.coerceIn(min, 100) ?: min
                    val dur = if (isTimeBased) {
                        durationText.toIntOrNull()?.coerceIn(5, 3600) ?: (detail.targetDurationSeconds ?: 30)
                    } else {
                        null
                    }
                    val rest = restText.toIntOrNull()?.coerceIn(0, 600) ?: detail.restSeconds
                    onConfirm(sets, min, max, dur, rest, notes)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
fun ExercisePickerDialog(
    exercises: List<ExerciseWithMuscle>,
    muscleGroups: List<MuscleGroupEntity>,
    onDismiss: () -> Unit,
    onSelectExercise: (ExerciseWithMuscle) -> Unit,
    onCreateCustomExercise: () -> Unit,
    showCreateButton: Boolean = true,
) {
    var filterState by remember { mutableStateOf(ExerciseFilterState()) }
    var visibleLimit by remember(filterState.hasActiveFilters) { mutableIntStateOf(50) }

    val customTags = remember(exercises) {
        ExerciseCatalogSearchEngine.customTagsFrom(exercises)
    }

    val filtered by rememberFilteredExercises(
        exercises = exercises,
        filterState = filterState,
    )

    val displayedExercises = remember(filtered, filterState.hasActiveFilters, visibleLimit) {
        if (!filterState.hasActiveFilters && filtered.size > visibleLimit) {
            filtered.take(visibleLimit)
        } else {
            filtered
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                Text(
                    text = "Escolher exercício",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Busque em português, inglês, músculo, equipamento ou tag",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                ExerciseCatalogSearchAndFilters(
                    filterState = filterState,
                    onFilterStateChange = { filterState = it },
                    customTags = customTags,
                    resultCount = filtered.size,
                    searchPlaceholder = "Ex.: flexão, ombros, bulgaro, taf, natacao...",
                )

                if (showCreateButton) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    BiofitSecondaryButton(
                        text = "Criar exercício próprio e adicionar",
                        onClick = onCreateCustomExercise,
                        leadingIconRes = R.drawable.ic_add,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    items(displayedExercises, key = { it.id }) { ex ->
                        Surface(
                            onClick = { onSelectExercise(ex) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                                Text(
                                    text = if (ex.isFavorite) "★ ${ex.namePt}" else ex.namePt,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (ex.nameEn.isNotBlank() && !ex.nameEn.equals(ex.namePt, ignoreCase = true)) {
                                    Text(
                                        text = ex.nameEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                ExerciseMetadataBadgeRow(exercise = ex)
                            }
                        }
                    }
                    if (displayedExercises.size < filtered.size) {
                        item(key = "load_more_picker_footer") {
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

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = BiofitSpacing.xs),
                    color = MaterialTheme.colorScheme.outline,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    BiofitTextButton(text = "Fechar", onClick = onDismiss)
                }
            }
        }
    }
}
