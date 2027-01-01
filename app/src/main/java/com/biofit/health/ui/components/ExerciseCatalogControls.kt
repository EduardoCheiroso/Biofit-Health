package com.biofit.health.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.biofit.health.R
import com.biofit.health.data.ExerciseCatalogSearchEngine
import com.biofit.health.data.ExerciseEquipmentFilter
import com.biofit.health.data.ExerciseFilterState
import com.biofit.health.data.ExerciseMuscleFilter
import com.biofit.health.data.dao.ExerciseWithMuscle
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Executa a indexação e filtragem/ordenação fora da UI thread (Dispatchers.Default),
 * mantendo digitação e rolagem fluidas mesmo em celulares com 4 GB de RAM.
 */
@Composable
fun rememberFilteredExercises(
    exercises: List<ExerciseWithMuscle>,
    filterState: ExerciseFilterState,
): State<List<ExerciseWithMuscle>> {
    val indexed by produceState<List<ExerciseCatalogSearchEngine.IndexedExercise>>(
        initialValue = emptyList(),
        key1 = exercises,
    ) {
        value = withContext(Dispatchers.Default) {
            ExerciseCatalogSearchEngine.buildIndex(exercises)
        }
    }

    return produceState(
        initialValue = emptyList(),
        key1 = indexed,
        key2 = filterState,
    ) {
        value = withContext(Dispatchers.Default) {
            ExerciseCatalogSearchEngine.filterAndRank(indexed, filterState)
        }
    }
}

@Composable
fun ExerciseCatalogSearchAndFilters(
    filterState: ExerciseFilterState,
    onFilterStateChange: (ExerciseFilterState) -> Unit,
    customTags: List<String>,
    resultCount: Int,
    searchPlaceholder: String = "Buscar exercício, músculo, apelido ou tag...",
    excludedDefaultTags: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    var muscleMenuExpanded by remember { mutableStateOf(false) }
    var equipmentMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        BiofitTextField(
            value = filterState.query,
            onValueChange = { onFilterStateChange(filterState.copy(query = it)) },
            placeholder = searchPlaceholder,
            leadingIconRes = R.drawable.ic_search,
            trailingIcon = if (filterState.query.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { onFilterStateChange(filterState.copy(query = "")) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = "Limpar busca",
                        )
                    }
                }
            } else {
                null
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        // Chips horizontais: Tags / Objetivos
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            FilterChip(
                selected = !filterState.hasTagOrObjectiveFilter,
                onClick = {
                    onFilterStateChange(
                        filterState.copy(
                            onlyFavorites = false,
                            onlyCustom = false,
                            selectedTag = null,
                        )
                    )
                },
                label = { Text("Todos") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
            FilterChip(
                selected = filterState.onlyFavorites,
                onClick = {
                    onFilterStateChange(filterState.copy(onlyFavorites = !filterState.onlyFavorites))
                },
                label = { Text("★ Favoritos") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
            FilterChip(
                selected = filterState.onlyCustom,
                onClick = {
                    onFilterStateChange(filterState.copy(onlyCustom = !filterState.onlyCustom))
                },
                label = { Text("Só próprios") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
            ExerciseCatalogSearchEngine.DEFAULT_OBJECTIVE_TAGS
                .filterNot { tag ->
                    excludedDefaultTags.any { it.equals(tag, ignoreCase = true) }
                }
                .forEach { tag ->
                val isSelected = filterState.selectedTag.equals(tag, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        onFilterStateChange(
                            filterState.copy(selectedTag = if (isSelected) null else tag)
                        )
                    },
                    label = { Text(tag) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
            customTags.forEach { tag ->
                val isSelected = filterState.selectedTag.equals(tag, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        onFilterStateChange(
                            filterState.copy(selectedTag = if (isSelected) null else tag)
                        )
                    },
                    label = { Text("#$tag") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Dropdowns compactos: Grupo Muscular + Equipamento
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                CompactFilterDropdownChip(
                    label = filterState.muscleFilter.labelPt,
                    isActive = filterState.muscleFilter != ExerciseMuscleFilter.ALL,
                    onClick = { muscleMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = muscleMenuExpanded,
                    onDismissRequest = { muscleMenuExpanded = false },
                ) {
                    ExerciseMuscleFilter.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (option == filterState.muscleFilter) {
                                        "✓ ${option.labelPt}"
                                    } else {
                                        option.labelPt
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            onClick = {
                                muscleMenuExpanded = false
                                onFilterStateChange(filterState.copy(muscleFilter = option))
                            },
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                CompactFilterDropdownChip(
                    label = filterState.equipmentFilter.labelPt,
                    isActive = filterState.equipmentFilter != ExerciseEquipmentFilter.ALL,
                    onClick = { equipmentMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = equipmentMenuExpanded,
                    onDismissRequest = { equipmentMenuExpanded = false },
                ) {
                    ExerciseEquipmentFilter.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (option == filterState.equipmentFilter) {
                                        "✓ ${option.labelPt}"
                                    } else {
                                        option.labelPt
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            onClick = {
                                equipmentMenuExpanded = false
                                onFilterStateChange(filterState.copy(equipmentFilter = option))
                            },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Contador de resultados + botão discreto "Limpar filtros"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (resultCount == 1) {
                    "1 exercício encontrado"
                } else {
                    "$resultCount exercícios encontrados"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (filterState.hasActiveFilters) {
                BiofitTextButton(
                    text = "Limpar filtros",
                    onClick = { onFilterStateChange(filterState.cleared()) },
                )
            }
        }
    }
}

@Composable
private fun CompactFilterDropdownChip(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = " ▾",
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
fun ExerciseMetadataBadgeRow(
    exercise: ExerciseWithMuscle,
    modifier: Modifier = Modifier,
) {
    val primaryTag = remember(exercise.tags, exercise.trackingType) {
        ExerciseCatalogSearchEngine.primaryTagOrLabel(exercise)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Text(
            text = buildString {
                append(exercise.primaryMuscleNamePt)
                append(" • ")
                append(exercise.equipmentPt)
                append(" • ")
                append(primaryTag)
                if (exercise.isCustom) append(" • Próprio")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
