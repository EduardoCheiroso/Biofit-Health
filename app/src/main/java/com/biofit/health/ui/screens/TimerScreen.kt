package com.biofit.health.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.data.BiofitRepository
import com.biofit.health.timer.IntervalPhase
import com.biofit.health.timer.LapRecord
import com.biofit.health.timer.WorkoutTimerMode
import com.biofit.health.timer.WorkoutTimerService
import com.biofit.health.timer.WorkoutTimerState
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch

private data class IntervalPreset(
    val title: String,
    val subtitle: String,
    val workSeconds: Int,
    val restSeconds: Int,
    val rounds: Int,
)

private val INTERVAL_PRESETS = listOf(
    IntervalPreset(
        title = "Tabata",
        subtitle = "20s trabalho / 10s descanso • 8x",
        workSeconds = 20,
        restSeconds = 10,
        rounds = 8,
    ),
    IntervalPreset(
        title = "EMOM 10 min",
        subtitle = "A cada 1 min • 10 rodadas",
        workSeconds = 60,
        restSeconds = 0,
        rounds = 10,
    ),
    IntervalPreset(
        title = "EMOM 15 min",
        subtitle = "A cada 1 min • 15 rodadas",
        workSeconds = 60,
        restSeconds = 0,
        rounds = 15,
    ),
    IntervalPreset(
        title = "HIIT 30/30",
        subtitle = "30s trabalho / 30s descanso • 10x",
        workSeconds = 30,
        restSeconds = 30,
        rounds = 10,
    ),
    IntervalPreset(
        title = "HIIT 40/20",
        subtitle = "40s trabalho / 20s descanso • 8x",
        workSeconds = 40,
        restSeconds = 20,
        rounds = 8,
    ),
)

private val COUNTDOWN_PRESETS = listOf(
    30 to "30s",
    45 to "45s",
    60 to "1 min",
    90 to "1m30",
    120 to "2 min",
    180 to "3 min",
    300 to "5 min",
    600 to "10 min",
)

@Composable
fun TimerScreen(
    repository: BiofitRepository,
    hasActiveWorkout: Boolean,
    onBackToWorkout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val timerState by WorkoutTimerService.state.collectAsStateWithLifecycle()
    val soundEnabled by repository.observeTimerSoundEnabled().collectAsStateWithLifecycle(initialValue = true)
    val vibrationEnabled by repository.observeTimerVibrationEnabled().collectAsStateWithLifecycle(initialValue = true)

    LaunchedEffect(soundEnabled, vibrationEnabled) {
        WorkoutTimerService.updateFeedbackPreferences(
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
        )
    }

    // 0 = Voltas, 1 = Regressivo, 2 = Intervalos
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(timerState.mode) {
        when (timerState.mode) {
            WorkoutTimerMode.STOPWATCH -> selectedTab = 0
            WorkoutTimerMode.COUNTDOWN -> selectedTab = 1
            WorkoutTimerMode.INTERVAL -> selectedTab = 2
            else -> Unit
        }
    }

    var countdownConfigSeconds by rememberSaveable { mutableIntStateOf(60) }
    var intervalTitle by rememberSaveable { mutableStateOf("Tabata") }
    var workSeconds by rememberSaveable { mutableIntStateOf(20) }
    var restSeconds by rememberSaveable { mutableIntStateOf(10) }
    var rounds by rememberSaveable { mutableIntStateOf(8) }

    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        pendingStartAction?.invoke()
        pendingStartAction = null
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        action()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
        contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.sm),
    ) {
        if (hasActiveWorkout) {
            item(key = "active_workout_shortcut") {
                Surface(
                    onClick = onBackToWorkout,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = BiofitSpacing.sm, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Treino em andamento",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "Toque para voltar às suas séries",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = "Voltar →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        // Controles de som e vibração
        item(key = "audio_controls") {
            BiofitCard(contentPadding = BiofitSpacing.sm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = soundEnabled,
                        onClick = { scope.launch { repository.setTimerSoundEnabled(!soundEnabled) } },
                        label = { Text(if (soundEnabled) "Som: Ligado" else "Som: Silencioso") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = vibrationEnabled,
                        onClick = { scope.launch { repository.setTimerVibrationEnabled(!vibrationEnabled) } },
                        label = { Text(if (vibrationEnabled) "Vibração: Ligada" else "Vibração: Off") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    )
                }
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Text(
                    text = if (soundEnabled) {
                        "Bipes nativos e vibração em 3-2-1, trocas de fase e fim. Continua preciso com a tela apagada."
                    } else {
                        "Modo silencioso ativo: apenas vibração nas transições e no fim."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Abas: Voltas | Regressivo | Intervalos
        item(key = "mode_selector") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTabPill(
                    label = if (timerState.mode == WorkoutTimerMode.STOPWATCH) "• Voltas" else "Voltas",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                BiofitTabPill(
                    label = if (timerState.mode == WorkoutTimerMode.COUNTDOWN) "• Regressivo" else "Regressivo",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f),
                )
                BiofitTabPill(
                    label = if (timerState.mode == WorkoutTimerMode.INTERVAL) "• Intervalos" else "Intervalos",
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        when (selectedTab) {
            0 -> {
                item(key = "stopwatch_card") {
                    StopwatchCard(
                        state = timerState,
                        onStart = {
                            runWithNotificationPermission { WorkoutTimerService.startStopwatch(context) }
                        },
                        onPauseResume = { WorkoutTimerService.togglePauseResume(context) },
                        onLap = { WorkoutTimerService.recordLap(context) },
                        onReset = { WorkoutTimerService.stop(context) },
                    )
                }
                if (timerState.mode == WorkoutTimerMode.STOPWATCH && timerState.laps.isNotEmpty()) {
                    item(key = "laps_header") {
                        BiofitSectionHeader(
                            title = "Voltas registradas",
                            badgeText = "${timerState.laps.size}",
                        )
                    }
                    items(timerState.laps, key = { it.lapNumber }) { lap ->
                        LapRowCard(lap = lap)
                    }
                }
            }

            1 -> {
                item(key = "countdown_card") {
                    CountdownCard(
                        state = timerState,
                        configuredSeconds = countdownConfigSeconds,
                        onChangeConfiguredSeconds = { next ->
                            countdownConfigSeconds = next.coerceIn(5, 7200)
                        },
                        onStart = {
                            val sec = countdownConfigSeconds
                            runWithNotificationPermission {
                                WorkoutTimerService.startCountdown(
                                    context = context,
                                    durationSeconds = sec,
                                    label = "Contagem ${WorkoutTimerService.formatSeconds(sec)}",
                                )
                            }
                        },
                        onPauseResume = { WorkoutTimerService.togglePauseResume(context) },
                        onStop = { WorkoutTimerService.stop(context) },
                    )
                }
            }

            else -> {
                item(key = "interval_card") {
                    IntervalCard(
                        state = timerState,
                        intervalTitle = intervalTitle,
                        workSeconds = workSeconds,
                        restSeconds = restSeconds,
                        rounds = rounds,
                        onSelectPreset = { preset ->
                            intervalTitle = preset.title
                            workSeconds = preset.workSeconds
                            restSeconds = preset.restSeconds
                            rounds = preset.rounds
                        },
                        onChangeWork = { next ->
                            workSeconds = next.coerceIn(5, 600)
                            intervalTitle = if (restSeconds == 0) "EMOM" else "Intervalos"
                        },
                        onChangeRest = { next ->
                            restSeconds = next.coerceIn(0, 600)
                            intervalTitle = if (restSeconds == 0) "EMOM" else "Intervalos"
                        },
                        onChangeRounds = { next ->
                            rounds = next.coerceIn(1, 60)
                        },
                        onStart = {
                            val title = intervalTitle.ifBlank {
                                if (restSeconds == 0) "EMOM" else "Intervalos"
                            }
                            runWithNotificationPermission {
                                WorkoutTimerService.startInterval(
                                    context = context,
                                    workSeconds = workSeconds,
                                    restSeconds = restSeconds,
                                    rounds = rounds,
                                    title = title,
                                )
                            }
                        },
                        onPauseResume = { WorkoutTimerService.togglePauseResume(context) },
                        onStop = { WorkoutTimerService.stop(context) },
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(BiofitSpacing.sm)) }
    }
}

@Composable
private fun StopwatchCard(
    state: WorkoutTimerState,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
) {
    val isThisMode = state.mode == WorkoutTimerMode.STOPWATCH
    val displayMs = if (isThisMode) state.elapsedMillis else 0L
    val currentLapMs = if (isThisMode) state.currentLapMillis else 0L

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(title = "Cronômetro com voltas")
        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        Text(
            text = WorkoutTimerService.formatMillisWithTenths(displayMs),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isThisMode && state.laps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = "Volta atual: ${WorkoutTimerService.formatMillisWithTenths(currentLapMs)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        if (!isThisMode) {
            BiofitPrimaryButton(
                text = "Iniciar",
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitPrimaryButton(
                    text = if (state.isPaused) "Retomar" else "Pausar",
                    onClick = onPauseResume,
                    modifier = Modifier.weight(1f),
                )
                BiofitSecondaryButton(
                    text = "Volta",
                    onClick = onLap,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            BiofitSecondaryButton(
                text = "Zerar",
                onClick = onReset,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LapRowCard(lap: LapRecord) {
    BiofitCard(contentPadding = BiofitSpacing.sm) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Volta #${lap.lapNumber}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "+${WorkoutTimerService.formatMillisWithTenths(lap.lapMillis)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Total ${WorkoutTimerService.formatMillisWithTenths(lap.totalMillis)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CountdownCard(
    state: WorkoutTimerState,
    configuredSeconds: Int,
    onChangeConfiguredSeconds: (Int) -> Unit,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
) {
    val isThisMode = state.mode == WorkoutTimerMode.COUNTDOWN
    val shownSec = if (isThisMode) {
        ((state.remainingMillis + 999L) / 1000L).toInt()
    } else {
        configuredSeconds
    }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(title = "Contagem regressiva")
        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        Text(
            text = WorkoutTimerService.formatSeconds(shownSec),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isThisMode) {
            val progress = if (state.phaseTotalMillis > 0L) {
                state.remainingMillis.toFloat() / state.phaseTotalMillis.toFloat()
            } else {
                0f
            }
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitPrimaryButton(
                    text = if (state.isPaused) "Retomar" else "Pausar",
                    onClick = onPauseResume,
                    modifier = Modifier.weight(1f),
                )
                BiofitSecondaryButton(
                    text = "Parar",
                    onClick = onStop,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BiofitTextButton(text = "-1 min", onClick = { onChangeConfiguredSeconds(configuredSeconds - 60) })
                BiofitTextButton(text = "-15s", onClick = { onChangeConfiguredSeconds(configuredSeconds - 15) })
                BiofitTextButton(text = "+15s", onClick = { onChangeConfiguredSeconds(configuredSeconds + 15) })
                BiofitTextButton(text = "+1 min", onClick = { onChangeConfiguredSeconds(configuredSeconds + 60) })
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = "Presets rápidos",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                COUNTDOWN_PRESETS.forEach { (sec, label) ->
                    FilterChip(
                        selected = configuredSeconds == sec,
                        onClick = { onChangeConfiguredSeconds(sec) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            BiofitPrimaryButton(
                text = "Iniciar contagem",
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun IntervalCard(
    state: WorkoutTimerState,
    intervalTitle: String,
    workSeconds: Int,
    restSeconds: Int,
    rounds: Int,
    onSelectPreset: (IntervalPreset) -> Unit,
    onChangeWork: (Int) -> Unit,
    onChangeRest: (Int) -> Unit,
    onChangeRounds: (Int) -> Unit,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
) {
    val isThisMode = state.mode == WorkoutTimerMode.INTERVAL

    if (isThisMode) {
        val isWork = state.intervalPhase == IntervalPhase.WORK
        val remainingSec = ((state.remainingMillis + 999L) / 1000L).toInt()
        val progress = if (state.phaseTotalMillis > 0L) {
            state.remainingMillis.toFloat() / state.phaseTotalMillis.toFloat()
        } else {
            0f
        }

        BiofitCard(contentPadding = BiofitSpacing.md) {
            BiofitSectionHeader(
                title = state.intervalTitle.ifBlank { "Intervalos" },
                subtitle = "Rodada ${state.currentRound} de ${state.totalRounds}",
                badgeText = if (state.isPaused) "${state.intervalPhase.labelPt} • Pausado" else state.intervalPhase.labelPt.uppercase(),
                badgeHighlighted = isWork,
            )

            Spacer(modifier = Modifier.height(BiofitSpacing.md))

            Text(
                text = WorkoutTimerService.formatSeconds(remainingSec),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = if (isWork) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )

            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = if (state.restSeconds > 0) {
                    "Ciclo: ${state.workSeconds}s trabalho / ${state.restSeconds}s descanso"
                } else {
                    "EMOM: alerta a cada ${WorkoutTimerService.formatSeconds(state.workSeconds)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(BiofitSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitPrimaryButton(
                    text = if (state.isPaused) "Retomar" else "Pausar",
                    onClick = onPauseResume,
                    modifier = Modifier.weight(1f),
                )
                BiofitSecondaryButton(
                    text = "Parar",
                    onClick = onStop,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }

    val totalSeconds = if (restSeconds > 0) {
        workSeconds * rounds + restSeconds * (rounds - 1).coerceAtLeast(0)
    } else {
        workSeconds * rounds
    }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        BiofitSectionHeader(title = "Intervalos (HIIT / Calistenia)")
        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        Text(
            text = "Presets prontos",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            INTERVAL_PRESETS.forEach { preset ->
                val isSelected = workSeconds == preset.workSeconds &&
                    restSeconds == preset.restSeconds &&
                    rounds == preset.rounds
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.title) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        IntervalStepperRow(
            label = "Trabalho",
            valueText = WorkoutTimerService.formatSeconds(workSeconds),
            onMinusBig = { onChangeWork(workSeconds - 15) },
            onMinusSmall = { onChangeWork(workSeconds - 5) },
            onPlusSmall = { onChangeWork(workSeconds + 5) },
            onPlusBig = { onChangeWork(workSeconds + 15) },
            bigStepLabel = "15s",
            smallStepLabel = "5s",
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        IntervalStepperRow(
            label = "Descanso",
            valueText = if (restSeconds == 0) "0s (EMOM)" else WorkoutTimerService.formatSeconds(restSeconds),
            onMinusBig = { onChangeRest(restSeconds - 15) },
            onMinusSmall = { onChangeRest(restSeconds - 5) },
            onPlusSmall = { onChangeRest(restSeconds + 5) },
            onPlusBig = { onChangeRest(restSeconds + 15) },
            bigStepLabel = "15s",
            smallStepLabel = "5s",
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Rodadas",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$rounds ${if (rounds == 1) "rodada" else "rodadas"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                BiofitSecondaryButton(
                    text = "-1",
                    onClick = { onChangeRounds(rounds - 1) },
                    contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = 12.dp),
                )
                BiofitSecondaryButton(
                    text = "+1",
                    onClick = { onChangeRounds(rounds + 1) },
                    contentPadding = PaddingValues(horizontal = BiofitSpacing.sm, vertical = 12.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                Text(
                    text = "$intervalTitle • Total estimado: ${WorkoutTimerService.formatSeconds(totalSeconds)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (restSeconds == 0) {
                        "Modo EMOM: um alerta toca a cada ${WorkoutTimerService.formatSeconds(workSeconds)} por $rounds rodadas."
                    } else {
                        "Transições com som/vibração e aviso 3-2-1 antes de trocar entre trabalho e descanso."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))
        BiofitPrimaryButton(
            text = "Iniciar intervalos",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun IntervalStepperRow(
    label: String,
    valueText: String,
    onMinusBig: () -> Unit,
    onMinusSmall: () -> Unit,
    onPlusSmall: () -> Unit,
    onPlusBig: () -> Unit,
    bigStepLabel: String,
    smallStepLabel: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitSecondaryButton(
                text = "-$bigStepLabel",
                onClick = onMinusBig,
                contentPadding = PaddingValues(horizontal = BiofitSpacing.xs),
                modifier = Modifier.weight(1f),
            )
            BiofitSecondaryButton(
                text = "-$smallStepLabel",
                onClick = onMinusSmall,
                contentPadding = PaddingValues(horizontal = BiofitSpacing.xs),
                modifier = Modifier.weight(1f),
            )
            BiofitSecondaryButton(
                text = "+$smallStepLabel",
                onClick = onPlusSmall,
                contentPadding = PaddingValues(horizontal = BiofitSpacing.xs),
                modifier = Modifier.weight(1f),
            )
            BiofitSecondaryButton(
                text = "+$bigStepLabel",
                onClick = onPlusBig,
                contentPadding = PaddingValues(horizontal = BiofitSpacing.xs),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
