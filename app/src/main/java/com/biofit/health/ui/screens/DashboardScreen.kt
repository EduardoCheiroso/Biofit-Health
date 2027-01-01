package com.biofit.health.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.biofit.health.data.AppSettingsState
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.DashboardSummary
import com.biofit.health.data.WeekDayTrainingStatus
import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.entity.RecoveryLogEntity
import kotlinx.coroutines.launch
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.theme.BiofitSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    repository: BiofitRepository,
    hasActiveWorkout: Boolean,
    onNavigateToWorkout: () -> Unit,
    onOpenSessionHistory: (Long) -> Unit,
    onOpenFullHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dashboard by repository.observeDashboardSummary()
        .collectAsStateWithLifecycle(
            initialValue = DashboardSummary(
                weekDays = emptyList(),
                currentWeekWorkouts = emptyList(),
                currentStreakWeeks = 0,
                trainedThisWeek = false,
                bestStreakWeeks = 0,
                recentSessions = emptyList(),
            )
        )
    val settings by repository.observeAppSettings()
        .collectAsStateWithLifecycle(initialValue = AppSettingsState())
    val recoveryLogs by repository.observeRecoveryLogs()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    var showAllHistory by rememberSaveable { mutableStateOf(false) }
    var showAllRecoveryLogs by rememberSaveable { mutableStateOf(false) }
    var showQuickRecoveryDialog by remember { mutableStateOf(false) }

    val visibleHistory = remember(dashboard.recentSessions, showAllHistory) {
        if (showAllHistory) dashboard.recentSessions else dashboard.recentSessions.take(15)
    }

    val dateTimeFormatter = remember {
        SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale("pt", "BR"))
    }
    val dayShortFormatter = remember {
        SimpleDateFormat("EEE, dd/MM", Locale("pt", "BR"))
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.md),
    ) {
        // Cartão de Sequência semanal (Streak)
        if (settings.dashboardShowStreak) {
            item {
                StreakCard(
                    currentStreakWeeks = dashboard.currentStreakWeeks,
                    trainedThisWeek = dashboard.trainedThisWeek,
                    bestStreakWeeks = dashboard.bestStreakWeeks,
                    hasActiveWorkout = hasActiveWorkout,
                    onNavigateToWorkout = onNavigateToWorkout,
                )
            }
        }

        // Cartão de Treinos da semana atual
        if (settings.dashboardShowWeeklyWorkouts) {
            item {
                WeeklyWorkoutsCard(
                    weekDays = dashboard.weekDays,
                    currentWeekWorkouts = dashboard.currentWeekWorkouts,
                    dayShortFormatter = dayShortFormatter,
                    onOpenSessionHistory = onOpenSessionHistory,
                )
            }
        }

        // Cartão de Dor e descanso (Fisioterapia — consultável e sem diagnóstico)
        item {
            RecoveryHistoryCard(
                logs = recoveryLogs,
                showAll = showAllRecoveryLogs,
                dateTimeFormatter = dateTimeFormatter,
                onToggleShowAll = { showAllRecoveryLogs = !showAllRecoveryLogs },
                onAddQuickLog = { showQuickRecoveryDialog = true },
                onDeleteLog = { id -> scope.launch { repository.deleteRecoveryLog(id) } },
            )
        }

        // Cabeçalho do histórico recente
        if (settings.dashboardShowRecentHistory) {
            item {
                BiofitSectionHeader(
                    title = "Histórico recente",
                    subtitle = "Toque em um treino para editar séries, cargas, notas ou data",
                    badgeText = if (dashboard.recentSessions.isNotEmpty()) "${dashboard.recentSessions.size} total" else null,
                    trailing = {
                        BiofitTextButton(
                            text = "Ver tudo",
                            onClick = onOpenFullHistory,
                        )
                    },
                )
            }

            if (visibleHistory.isEmpty()) {
                item {
                    BiofitEmptyState(
                        title = "Nenhum treino concluído ainda",
                        description = "Quando você concluir um treino em \"Treino de hoje\", ele aparecerá aqui para consulta e edição.",
                        iconRes = R.drawable.ic_workout,
                        actionLabel = if (hasActiveWorkout) "Continuar treino" else "Ir para Treino de hoje",
                        onActionClick = onNavigateToWorkout,
                    )
                }
            } else {
                items(
                    items = visibleHistory,
                    key = { it.id },
                ) { session ->
                    HistorySessionRowCard(
                        session = session,
                        dateLabel = dateTimeFormatter.format(Date(session.startedAt)),
                        onClick = { onOpenSessionHistory(session.id) },
                    )
                }

                item {
                    BiofitSecondaryButton(
                        text = "Abrir histórico completo (${dashboard.recentSessions.size} treinos)",
                        onClick = onOpenFullHistory,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(BiofitSpacing.sm)) }
    }

    if (showQuickRecoveryDialog) {
        RecoveryCheckInDialog(
            title = "Registrar dor e descanso",
            skipLabel = "Cancelar",
            confirmLabel = "Salvar registro",
            onSkip = { showQuickRecoveryDialog = false },
            onSave = { area, intensity, sleep, fatigue, notes ->
                scope.launch {
                    repository.saveRecoveryLog(
                        sessionId = null,
                        painArea = area,
                        painIntensity = intensity,
                        sleepQuality = sleep,
                        fatigueLevel = fatigue,
                        notes = notes,
                    )
                    showQuickRecoveryDialog = false
                }
            },
        )
    }
}

@Composable
private fun RecoveryHistoryCard(
    logs: List<RecoveryLogEntity>,
    showAll: Boolean,
    dateTimeFormatter: SimpleDateFormat,
    onToggleShowAll: () -> Unit,
    onAddQuickLog: () -> Unit,
    onDeleteLog: (Long) -> Unit,
) {
    val displayed = remember(logs, showAll) { if (showAll) logs else logs.take(3) }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Dor e descanso",
            subtitle = "Histórico pessoal de conforto articular, sono e cansaço (não faz diagnóstico)",
            trailing = {
                BiofitTextButton(
                    text = "Registrar",
                    onClick = onAddQuickLog,
                )
            },
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        if (displayed.isEmpty()) {
            Text(
                text = "Nenhum registro ainda. Você pode registrar rapidamente ao fim de cada treino ou tocar em \"Registrar\" acima.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            displayed.forEachIndexed { idx, log ->
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = dateTimeFormatter.format(Date(log.recordedAt)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BiofitTextButton(
                            text = "Excluir",
                            onClick = { onDeleteLog(log.id) },
                            contentColor = MaterialTheme.colorScheme.error,
                        )
                    }
                    val painSummary = if (log.painArea.isNotBlank() && log.painIntensity > 0) {
                        "Dor: ${log.painArea} (${log.painIntensity}/10)"
                    } else {
                        "Sem dor relatada"
                    }
                    Text(
                        text = "$painSummary • Sono ${log.sleepQuality}/5 • Cansaço ${log.fatigueLevel}/5",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (log.notes.isNotBlank()) {
                        Text(
                            text = log.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (idx < displayed.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }

            if (logs.size > 3) {
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                BiofitSecondaryButton(
                    text = if (showAll) "Mostrar menos" else "Ver todos (${logs.size} registros)",
                    onClick = onToggleShowAll,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StreakCard(
    currentStreakWeeks: Int,
    trainedThisWeek: Boolean,
    bestStreakWeeks: Int,
    hasActiveWorkout: Boolean,
    onNavigateToWorkout: () -> Unit,
) {
    BiofitCard(contentPadding = BiofitSpacing.md) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sequência de semanas",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    Text(
                        text = currentStreakWeeks.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (currentStreakWeeks == 1) "semana seguida" else "semanas seguidas",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = BiofitSpacing.xs),
                    )
                }
            }

            if (bestStreakWeeks > 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = BiofitSpacing.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Melhor",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = if (bestStreakWeeks == 1) "1 sem." else "$bestStreakWeeks sem.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        val statusText = when {
            trainedThisWeek && currentStreakWeeks > 0 ->
                "Semana atual garantida! Continue no seu ritmo."
            !trainedThisWeek && currentStreakWeeks > 0 ->
                "Conclua pelo menos 1 treino esta semana para manter sua sequência."
            else ->
                "Conclua um treino esta semana para iniciar uma nova sequência."
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        BiofitPrimaryButton(
            text = if (hasActiveWorkout) "Continuar treino em andamento" else "Ir para Treino de hoje",
            onClick = onNavigateToWorkout,
            leadingIconRes = R.drawable.ic_workout,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WeeklyWorkoutsCard(
    weekDays: List<WeekDayTrainingStatus>,
    currentWeekWorkouts: List<CompletedSessionSummary>,
    dayShortFormatter: SimpleDateFormat,
    onOpenSessionHistory: (Long) -> Unit,
) {
    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(
            title = "Treinos da semana",
            badgeText = if (currentWeekWorkouts.size == 1) {
                "1 treino"
            } else {
                "${currentWeekWorkouts.size} treinos"
            },
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        if (weekDays.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                weekDays.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = day.dayShortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (day.isToday) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = when {
                                day.hasWorkout -> MaterialTheme.colorScheme.primary
                                day.isToday -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.background
                            },
                            border = if (day.isToday && !day.hasWorkout) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else if (!day.hasWorkout) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            } else {
                                null
                            },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (day.hasWorkout) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_check),
                                        contentDescription = "Treino concluído",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Text(
                                        text = day.date.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (currentWeekWorkouts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))

            currentWeekWorkouts.forEachIndexed { index, session ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onOpenSessionHistory(session.id) }
                        .padding(vertical = BiofitSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.routineNameSnapshot,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${dayShortFormatter.format(Date(session.startedAt))} • ${session.workingSetCount} séries válidas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BiofitTextButton(
                        text = "Editar",
                        onClick = { onOpenSessionHistory(session.id) },
                    )
                }
                if (index < currentWeekWorkouts.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun HistorySessionRowCard(
    session: CompletedSessionSummary,
    dateLabel: String,
    onClick: () -> Unit,
) {
    val durationMin = ((session.finishedAt - session.startedAt).coerceAtLeast(0L) / 60_000L).toInt()
    val durationLabel = if (durationMin > 0) " • ${durationMin} min" else ""

    BiofitCard(
        contentPadding = BiofitSpacing.sm,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.routineNameSnapshot,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$dateLabel$durationLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                val exText = if (session.exerciseCount == 1) "1 exercício" else "${session.exerciseCount} exercícios"
                val setText = if (session.workingSetCount == 1) "1 série válida" else "${session.workingSetCount} séries válidas"
                Text(
                    text = "$exText • $setText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (session.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = session.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(BiofitSpacing.xs))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "Editar",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = BiofitSpacing.xs),
                )
            }
        }
    }
}
