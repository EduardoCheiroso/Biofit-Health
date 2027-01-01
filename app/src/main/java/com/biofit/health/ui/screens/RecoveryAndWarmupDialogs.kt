package com.biofit.health.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.biofit.health.data.CalculatedWarmupSet
import com.biofit.health.data.WarmupCalculator
import com.biofit.health.data.WarmupPreset
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlin.math.roundToInt

private val quickPainAreas = listOf(
    "Sem dor",
    "Ombro",
    "Lombar",
    "Joelho",
    "Cotovelo",
    "Punho",
    "Quadril",
    "Pescoço",
)

/**
 * Calculadora de Aquecimento estilo Hevy (Educação Física / Fisioterapia).
 */
@Composable
fun WarmupCalculatorDialog(
    exerciseName: String,
    initialWorkingWeightKg: Double?,
    minIncrementKg: Double?,
    weightUnit: WeightUnit,
    onDismiss: () -> Unit,
    onInsertWarmups: (List<CalculatedWarmupSet>) -> Unit,
) {
    val initialDisplay = remember(initialWorkingWeightKg, weightUnit) {
        if (initialWorkingWeightKg != null && initialWorkingWeightKg > 0.0) {
            weightUnit.formatForInput(initialWorkingWeightKg)
        } else {
            ""
        }
    }
    var targetLoadText by remember { mutableStateOf(initialDisplay) }
    var selectedPreset by remember { mutableStateOf(WarmupPreset.STANDARD_HEVY) }

    val parsedDisplayLoad = targetLoadText.trim().replace(',', '.').toDoubleOrNull()
    val workingWeightKg = parsedDisplayLoad?.let { weightUnit.toKg(it) }
    val calculatedSets = remember(workingWeightKg, selectedPreset, minIncrementKg) {
        if (workingWeightKg != null && workingWeightKg > 0.0) {
            WarmupCalculator.calculateWarmupSets(
                workingWeightKg = workingWeightKg,
                preset = selectedPreset,
                minIncrementKg = minIncrementKg,
            )
        } else {
            emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Aquecimento • $exerciseName",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitTextField(
                    value = targetLoadText,
                    onValueChange = { targetLoadText = it },
                    label = "Carga de trabalho (${weightUnit.symbol})",
                    placeholder = if (weightUnit == WeightUnit.KG) "Ex.: 60" else "Ex.: 135",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )

                Text(
                    text = "Protocolo de aquecimento",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WarmupPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            label = { Text(preset.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                Text(
                    text = selectedPreset.descriptionPt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (calculatedSets.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(BiofitSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            calculatedSets.forEach { set ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Aquec. ${set.stepIndex} (${set.percentage}%)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${weightUnit.formatWithUnit(set.weightKg)} × ${set.reps} reps",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Digite a carga da sua primeira série de trabalho para calcular o aquecimento.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Inserir séries de aquecimento",
                enabled = calculatedSets.isNotEmpty(),
                onClick = { onInsertWarmups(calculatedSets) },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

/**
 * Registro opcional e rápido de Dor e Descanso (Fisioterapia — sem diagnóstico médico).
 */
@Composable
fun RecoveryCheckInDialog(
    title: String = "Como você se sentiu? (Opcional)",
    skipLabel: String = "Pular e concluir",
    confirmLabel: String = "Salvar e concluir",
    showUpdateRoutineOption: Boolean = false,
    updateRoutineChecked: Boolean = false,
    onUpdateRoutineCheckedChange: (Boolean) -> Unit = {},
    onSkip: () -> Unit,
    onSave: (painArea: String, painIntensity: Int, sleepQuality: Int, fatigueLevel: Int, notes: String) -> Unit,
) {
    var selectedArea by remember { mutableStateOf("Sem dor") }
    var customArea by remember { mutableStateOf("") }
    var painSlider by remember { mutableFloatStateOf(0f) }
    var sleepQuality by remember { mutableIntStateOf(4) }
    var fatigueLevel by remember { mutableIntStateOf(3) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                if (showUpdateRoutineOption) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdateRoutineCheckedChange(!updateRoutineChecked) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = updateRoutineChecked,
                                onCheckedChange = onUpdateRoutineCheckedChange,
                            )
                            Text(
                                text = "Atualizar cargas, repetições e séries na rotina salva",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
                Text(
                    text = "Dor ou desconforto (local)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    quickPainAreas.forEach { area ->
                        FilterChip(
                            selected = selectedArea == area,
                            onClick = {
                                selectedArea = area
                                if (area == "Sem dor") {
                                    painSlider = 0f
                                    customArea = ""
                                } else if (painSlider < 1f) {
                                    painSlider = 3f
                                }
                            },
                            label = { Text(area) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                if (selectedArea != "Sem dor") {
                    BiofitTextField(
                        value = customArea,
                        onValueChange = { customArea = it },
                        label = "Detalhe do local (opcional)",
                        placeholder = selectedArea,
                    )
                    Text(
                        text = "Intensidade da dor: ${painSlider.roundToInt()}/10",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Slider(
                        value = painSlider,
                        onValueChange = { painSlider = it },
                        valueRange = 0f..10f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Text(
                    text = "Qualidade do sono: $sleepQuality/5",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { level ->
                        FilterChip(
                            selected = sleepQuality == level,
                            onClick = { sleepQuality = level },
                            label = { Text(level.toString()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                Text(
                    text = "Nível de cansaço: $fatigueLevel/5",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { level ->
                        FilterChip(
                            selected = fatigueLevel == level,
                            onClick = { fatigueLevel = level },
                            label = { Text(level.toString()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                BiofitTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Nota rápida (opcional)",
                    placeholder = "Ex.: dormi bem, leve fadiga nas pernas...",
                )

                Text(
                    text = "Uso apenas para registro pessoal de treino. Este app não faz diagnóstico médico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = confirmLabel,
                onClick = {
                    val resolvedArea = when {
                        selectedArea == "Sem dor" -> ""
                        customArea.isNotBlank() -> customArea.trim()
                        else -> selectedArea
                    }
                    val resolvedIntensity = if (resolvedArea.isBlank()) 0 else painSlider.roundToInt()
                    onSave(resolvedArea, resolvedIntensity, sleepQuality, fatigueLevel, notes)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = skipLabel, onClick = onSkip)
        },
    )
}
