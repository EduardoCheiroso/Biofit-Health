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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.entity.ExerciseTrackingType
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RecordSortMode(val label: String) {
    RECENT("Mais recentes"),
    ALPHABETICAL("A–Z"),
}

@Composable
fun RecordsScreen(
    repository: BiofitRepository,
    onOpenSession: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val records by repository.observePersonalRecords()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypeName by rememberSaveable { mutableStateOf<String?>(null) }
    var sortModeName by rememberSaveable { mutableStateOf(RecordSortMode.RECENT.name) }

    val selectedType = remember(selectedTypeName) {
        selectedTypeName?.let { ExerciseTrackingType.fromName(it) }
    }
    val sortMode = remember(sortModeName) {
        RecordSortMode.entries.firstOrNull { it.name == sortModeName } ?: RecordSortMode.RECENT
    }

    val filteredRecords = remember(records, searchQuery, selectedType, sortMode) {
        val query = searchQuery.trim().lowercase()
        val base = records.filter { rec ->
            val matchesType = selectedType == null || rec.trackingType == selectedType
            val matchesQuery = query.isEmpty() ||
                rec.exerciseName.lowercase().contains(query) ||
                (rec.muscleGroupNamePt?.lowercase()?.contains(query) == true)
            matchesType && matchesQuery
        }
        when (sortMode) {
            RecordSortMode.RECENT -> base.sortedByDescending { it.achievedAt }
            RecordSortMode.ALPHABETICAL -> base.sortedBy { it.exerciseName.lowercase() }
        }
    }

    val dateFormatter = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
    ) {
        if (records.isEmpty()) {
            BiofitEmptyState(
                title = "Nenhum recorde registrado ainda",
                description = "Conclua séries válidas em \"Treino de hoje\" ou no registro rápido de calistenia para acompanhar automaticamente suas melhores marcas com data (aquecimento é ignorado).",
                iconRes = R.drawable.ic_records,
            )
        } else {
            BiofitTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Buscar exercício ou grupo muscular",
                leadingIconRes = R.drawable.ic_search,
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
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

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedTypeName = null },
                        label = { Text("Todos (${records.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
                items(ExerciseTrackingType.entries) { type ->
                    val count = records.count { it.trackingType == type }
                    if (count > 0) {
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedTypeName = if (selectedType == type) null else type.name
                            },
                            label = { Text("${type.labelPt} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (filteredRecords.size == 1) {
                        "1 recorde encontrado"
                    } else {
                        "${filteredRecords.size} recordes encontrados"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BiofitTextButton(
                    text = "Ordem: ${sortMode.label}",
                    onClick = {
                        sortModeName = if (sortMode == RecordSortMode.RECENT) {
                            RecordSortMode.ALPHABETICAL.name
                        } else {
                            RecordSortMode.RECENT.name
                        }
                    },
                )
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.xs))

            if (filteredRecords.isEmpty()) {
                BiofitEmptyState(
                    title = "Nenhum recorde corresponde ao filtro",
                    description = "Tente limpar a busca ou selecionar outro tipo de registro.",
                    iconRes = R.drawable.ic_search,
                    actionLabel = "Limpar filtros",
                    onActionClick = {
                        searchQuery = ""
                        selectedTypeName = null
                    },
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
                    contentPadding = PaddingValues(bottom = BiofitSpacing.md),
                ) {
                    items(
                        items = filteredRecords,
                        key = { "${it.exerciseId ?: -1}_${it.exerciseName}" },
                    ) { record ->
                        BiofitCard(
                            contentPadding = BiofitSpacing.sm,
                            onClick = if (record.sessionId > 0L) {
                                { onOpenSession(record.sessionId) }
                            } else {
                                null
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = record.exerciseName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val metaParts = buildList {
                                        record.muscleGroupNamePt?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        add(record.trackingType.labelPt)
                                    }
                                    Text(
                                        text = metaParts.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Batido em ${dateFormatter.format(Date(record.achievedAt))}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                ) {
                                    Text(
                                        text = record.formattedValue(weightUnit),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = BiofitSpacing.xs),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
