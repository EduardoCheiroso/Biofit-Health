package com.biofit.health.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.IntervalRestMode
import com.biofit.health.data.entity.StructuredModality
import com.biofit.health.data.entity.StructuredWorkoutEntity
import com.biofit.health.data.entity.StructuredWorkoutStepEntity
import com.biofit.health.data.entity.SwimEquipmentFocus
import com.biofit.health.data.entity.SwimStrokeStyle
import com.biofit.health.interval.AndroidIntervalVoiceCoach
import com.biofit.health.interval.CompletedPhaseSplit
import com.biofit.health.interval.IntervalEngineStatus
import com.biofit.health.interval.IntervalPerformanceMetrics
import com.biofit.health.interval.IntervalTransitionEvent
import com.biofit.health.interval.IntervalVoiceMessages
import com.biofit.health.interval.IntervalWorkoutEngine
import com.biofit.health.interval.IntervalWorkoutPlan
import com.biofit.health.interval.StructuredWorkoutBuilders
import com.biofit.health.interval.StructuredWorkoutFormatters
import com.biofit.health.interval.SwimBlockDraft
import com.biofit.health.timer.TimerAudioFeedback
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.delay
import java.util.Locale

private val DeckBackground = Color(0xFF0A0A0A)
private val DeckSurface = Color(0xFF171717)
private val DeckTextPrimary = Color(0xFFFFFFFF)
private val DeckTextMuted = Color(0xFFBDBDBD)
private val DeckWorkAccent = Color(0xFF00E676)
private val DeckRestAccent = Color(0xFFFFD600)
private val DeckWarmupAccent = Color(0xFF40C4FF)
private val DeckOverrunAccent = Color(0xFFFF5252)

/**
 * Tela de Modo Borda (Pool Deck) — 100% sem GPS, alto contraste, números gigantes
 * e botão único grande para toque rápido com a mão molhada na borda da piscina.
 */
@Composable
fun SwimPoolDeckScreen(
    plan: IntervalWorkoutPlan,
    onSaveAndExit: (splits: List<CompletedPhaseSplit>, poolLengthMeters: Int) -> Unit,
    onDiscardAndExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val poolLength = plan.poolLengthMeters ?: 25

    val engine = remember(plan) { IntervalWorkoutEngine(plan) }
    var engineState by remember(engine) { mutableStateOf(engine.currentState()) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var currentStrokeCount by remember { mutableIntStateOf(0) }
    var lastCountdownBeepSec by remember { mutableIntStateOf(-1) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val audioFeedback = remember(context) { TimerAudioFeedback(context) }
    val voiceCoach = remember(context) { AndroidIntervalVoiceCoach(context) }

    // Mantém a tela acesa enquanto o atleta está na borda da piscina
    DisposableEffect(view, audioFeedback, voiceCoach) {
        val prevKeepScreenOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = prevKeepScreenOn
            audioFeedback.release()
            voiceCoach.shutdown()
        }
    }

    fun handleEvents(events: List<IntervalTransitionEvent>) {
        for (ev in events) {
            when (ev) {
                is IntervalTransitionEvent.WorkoutStarted -> {
                    lastCountdownBeepSec = -1
                    audioFeedback.playWorkStart(soundEnabled = true, vibrationEnabled = true)
                    if (voiceEnabled) {
                        voiceCoach.speak(IntervalVoiceMessages.forPhaseStart(ev.firstSegment))
                    }
                }
                is IntervalTransitionEvent.PhaseChanged -> {
                    lastCountdownBeepSec = -1
                    currentStrokeCount = 0
                    if (ev.nextSegment.phaseType == IntervalPhaseType.DESCANSO) {
                        audioFeedback.playRestStart(soundEnabled = true, vibrationEnabled = true)
                    } else {
                        audioFeedback.playWorkStart(soundEnabled = true, vibrationEnabled = true)
                    }
                    if (voiceEnabled) {
                        voiceCoach.speak(
                            IntervalVoiceMessages.forPhaseStart(
                                segment = ev.nextSegment,
                                computedSendOffRestSeconds = ev.computedSendOffRestSeconds,
                                sendOffOverrunSeconds = ev.sendOffOverrunSeconds,
                            )
                        )
                    }
                }
                is IntervalTransitionEvent.WorkoutCompleted -> {
                    lastCountdownBeepSec = -1
                    audioFeedback.playCompleted(soundEnabled = true, vibrationEnabled = true)
                    if (voiceEnabled) {
                        voiceCoach.speak(IntervalVoiceMessages.forWorkoutCompleted())
                    }
                }
            }
        }
    }

    // Relógio local determinístico sem GPS (avança por SystemClock.elapsedRealtime)
    LaunchedEffect(engine, engineState.status) {
        if (engineState.status != IntervalEngineStatus.RUNNING) return@LaunchedEffect
        var lastTickMs = SystemClock.elapsedRealtime()
        var carryMs = 0L
        while (true) {
            delay(200L)
            val nowMs = SystemClock.elapsedRealtime()
            val deltaMs = (nowMs - lastTickMs).coerceAtLeast(0L)
            lastTickMs = nowMs
            carryMs += deltaMs
            val wholeSec = (carryMs / 1000L).toInt()
            if (wholeSec > 0) {
                carryMs -= wholeSec * 1000L
                val events = engine.advanceBy(deltaSeconds = wholeSec)
                handleEvents(events)
                val nextState = engine.currentState()
                engineState = nextState

                // Contagem regressiva sonora e vibração nos últimos 3 segundos do descanso / send-off
                val rem = nextState.phaseRemainingSeconds
                if (nextState.currentPhase == IntervalPhaseType.DESCANSO &&
                    rem != null &&
                    rem in 1..3 &&
                    rem != lastCountdownBeepSec
                ) {
                    lastCountdownBeepSec = rem
                    audioFeedback.playCountdownTick(soundEnabled = true, vibrationEnabled = true)
                } else if (rem == null || rem > 3) {
                    lastCountdownBeepSec = -1
                }

                if (nextState.status == IntervalEngineStatus.COMPLETED) break
            }
        }
    }

    val currentSegment = engineState.currentSegment
    val currentPhase = engineState.currentPhase
    val isRest = currentPhase == IntervalPhaseType.DESCANSO
    val isWork = currentPhase == IntervalPhaseType.TIRO
    val isCompleted = engineState.status == IntervalEngineStatus.COMPLETED
    val isIdle = engineState.status == IntervalEngineStatus.IDLE
    val isPaused = engineState.status == IntervalEngineStatus.PAUSED

    val activeAccent = when {
        isCompleted -> DeckWorkAccent
        engineState.lastSendOffOverrunSeconds > 0 && isWork -> DeckOverrunAccent
        isRest -> DeckRestAccent
        isWork -> DeckWorkAccent
        else -> DeckWarmupAccent
    }

    val primaryClockSeconds = when {
        isRest && engineState.phaseRemainingSeconds != null -> engineState.phaseRemainingSeconds!!
        else -> engineState.phaseElapsedSeconds
    }

    val sendOffSeconds = currentSegment?.spec?.sendOffSeconds
    val sendOffLiveDelta = if (isWork && sendOffSeconds != null && sendOffSeconds > 0) {
        sendOffSeconds - engineState.phaseElapsedSeconds
    } else {
        null
    }

    val lastWorkSplit = remember(engineState.completedSplits) {
        engineState.completedSplits.lastOrNull { it.phaseType == IntervalPhaseType.TIRO }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = DeckBackground,
        contentColor = DeckTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 1. Cabeçalho compacto de alto contraste
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeckTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Modo Borda • Piscina ${poolLength}m • ${plan.defaultRestMode.labelPt}",
                        style = MaterialTheme.typography.labelMedium,
                        color = DeckTextMuted,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { voiceEnabled = !voiceEnabled },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = if (voiceEnabled) "Voz ON" else "Voz OFF",
                            color = if (voiceEnabled) DeckWorkAccent else DeckTextMuted,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (engineState.completedSplits.isEmpty() && isIdle) {
                                onDiscardAndExit()
                            } else {
                                showDiscardConfirm = true
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = "Sair",
                            color = DeckOverrunAccent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // 2. Painel central com números gigantes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Badge de fase + repetição
                val phaseHeader = when {
                    isCompleted -> "TREINO CONCLUÍDO"
                    currentSegment == null -> "PRONTO"
                    currentSegment.repetitionTotal > 1 -> {
                        val distLabel = currentSegment.spec.targetDistanceMeters?.let { " • ${it}m" }.orEmpty()
                        "${currentSegment.phaseType.labelPt.uppercase(Locale.ROOT)} ${currentSegment.repetitionIndex}/${currentSegment.repetitionTotal}$distLabel"
                    }
                    else -> {
                        val distLabel = currentSegment.spec.targetDistanceMeters?.let { " • ${it}m" }.orEmpty()
                        "${currentSegment.phaseType.labelPt.uppercase(Locale.ROOT)}$distLabel"
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = activeAccent.copy(alpha = 0.2f),
                ) {
                    Text(
                        text = phaseHeader,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = activeAccent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                // Estilo + Equipamento do bloco atual
                if (currentSegment != null) {
                    val styleLabel = currentSegment.spec.swimStrokeStyle?.labelPt
                    val equipLabel = currentSegment.spec.swimEquipmentFocus?.labelPt
                    val techLine = listOfNotNull(styleLabel, equipLabel).joinToString(" • ")
                    if (techLine.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = techLine,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DeckTextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Cronômetro GIGANTE
                Text(
                    text = if (isRest) "DESCANSO RESTANTE" else "CRONÔMETRO DA FASE",
                    style = MaterialTheme.typography.labelLarge,
                    color = DeckTextMuted,
                )
                Text(
                    text = StructuredWorkoutFormatters.formatClock(primaryClockSeconds),
                    fontSize = 76.sp,
                    lineHeight = 82.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = activeAccent,
                    textAlign = TextAlign.Center,
                )

                // Indicador ao vivo de Send-off durante o tiro
                if (sendOffLiveDelta != null && sendOffSeconds != null) {
                    val sendOffText = if (sendOffLiveDelta >= 0) {
                        "Send-off ${StructuredWorkoutFormatters.formatClock(sendOffSeconds)} • Sobra: ${StructuredWorkoutFormatters.formatClock(sendOffLiveDelta)}"
                    } else {
                        "SEND-OFF ESTOURADO (+${-sendOffLiveDelta}s)"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (sendOffLiveDelta < 0) DeckOverrunAccent else DeckSurface,
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Text(
                            text = sendOffText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sendOffLiveDelta < 0) Color.Black else DeckRestAccent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }

                // Alerta se o tiro anterior estourou o send-off
                if (engineState.lastSendOffOverrunSeconds > 0 && isWork) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DeckOverrunAccent,
                    ) {
                        Text(
                            text = "Tiro anterior estourou +${engineState.lastSendOffOverrunSeconds}s — descanso 0s!",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                // Métricas rápidas do total e último tiro (pace/100m + SWOLF)
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DeckSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Total: ${StructuredWorkoutFormatters.formatClock(engineState.totalElapsedSeconds)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DeckTextPrimary,
                            )
                            Text(
                                text = "${engineState.totalDistanceMeters.toInt()} m",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = DeckWarmupAccent,
                            )
                            Text(
                                text = "Etapa ${engineState.currentSegmentIndex.coerceAtMost(engineState.totalSegments)}/${engineState.totalSegments}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DeckTextMuted,
                            )
                        }
                        if (lastWorkSplit != null) {
                            HorizontalDivider(color = Color(0xFF2B2B2B))
                            val swolfPart = lastWorkSplit.swolfScore?.let { " • SWOLF $it" }.orEmpty()
                            Text(
                                text = "Último tiro (${lastWorkSplit.distanceMeters.toInt()}m): " +
                                    "${StructuredWorkoutFormatters.formatClock(lastWorkSplit.durationSeconds)} • " +
                                    "${StructuredWorkoutFormatters.formatSwimPace(lastWorkSplit.paceSecondsPerUnit)}$swolfPart",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = DeckWorkAccent,
                            )
                        }
                    }
                }

                // Controle rápido de braçadas (para cálculo de SWOLF ao tocar na borda)
                if (!isIdle && !isCompleted && !isRest) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DeckSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (currentStrokeCount > 0) {
                                    "Braçadas no tiro: $currentStrokeCount (SWOLF ≈ ${engineState.phaseElapsedSeconds + currentStrokeCount})"
                                } else {
                                    "Braçadas (opcional p/ SWOLF)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = DeckTextMuted,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { currentStrokeCount = (currentStrokeCount - 1).coerceAtLeast(0) },
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("-1", color = DeckTextPrimary, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { currentStrokeCount += 1 },
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("+1", color = DeckTextPrimary, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { currentStrokeCount += 5 },
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 60.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("+5", color = DeckWorkAccent, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { currentStrokeCount += 10 },
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 64.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("+10", color = DeckWorkAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 3. BOTÃO ÚNICO GIGANTE PARA MÃO MOLHADA NA BORDA + controles secundários
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val mainButtonText = when {
                    isIdle -> "INICIAR TREINO NA PISCINA"
                    isCompleted -> "SALVAR TREINO (${engineState.completedSplits.size} PARCIAIS)"
                    isRest -> "SAIR AGORA (PRÓXIMO TIRO)"
                    else -> "CONCLUIR TIRO • TOQUE NA BORDA"
                }

                Button(
                    onClick = {
                        when {
                            isIdle -> {
                                val events = engine.start()
                                handleEvents(events)
                                engineState = engine.currentState()
                            }
                            isCompleted -> {
                                onSaveAndExit(engineState.completedSplits, poolLength)
                            }
                            else -> {
                                audioFeedback.playLapFeedback(vibrationEnabled = true)
                                val strokes = currentStrokeCount.takeIf { it > 0 && !isRest }
                                val events = engine.completeCurrentPhase(strokeCount = strokes)
                                handleEvents(events)
                                engineState = engine.currentState()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeAccent,
                        contentColor = Color.Black,
                    ),
                ) {
                    Text(
                        text = mainButtonText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                }

                if (!isIdle && !isCompleted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isPaused) engine.resume() else engine.pause()
                                engineState = engine.currentState()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(
                                text = if (isPaused) "Retomar" else "Pausar",
                                color = DeckTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                        }
                        Button(
                            onClick = {
                                val st = engine.currentState()
                                if (st.phaseElapsedSeconds > 0 && st.currentPhase != IntervalPhaseType.DESCANSO) {
                                    engine.completeCurrentPhase(strokeCount = currentStrokeCount.takeIf { it > 0 })
                                }
                                onSaveAndExit(engine.currentState().completedSplits, poolLength)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DeckSurface,
                                contentColor = DeckWorkAccent,
                            ),
                        ) {
                            Text(
                                text = "Finalizar e Salvar",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Sair do Modo Borda?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = if (engineState.completedSplits.isNotEmpty()) {
                        "Você já concluiu ${engineState.completedSplits.size} parcial(is). Deseja salvar antes de sair ou descartar?"
                    } else {
                        "Deseja encerrar e sair do Modo Borda?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                if (engineState.completedSplits.isNotEmpty()) {
                    BiofitPrimaryButton(
                        text = "Salvar e sair",
                        onClick = {
                            showDiscardConfirm = false
                            onSaveAndExit(engineState.completedSplits, poolLength)
                        },
                    )
                } else {
                    BiofitPrimaryButton(
                        text = "Sair",
                        onClick = {
                            showDiscardConfirm = false
                            onDiscardAndExit()
                        },
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (engineState.completedSplits.isNotEmpty()) {
                        BiofitTextButton(
                            text = "Descartar",
                            contentColor = MaterialTheme.colorScheme.error,
                            onClick = {
                                showDiscardConfirm = false
                                onDiscardAndExit()
                            },
                        )
                    }
                    BiofitTextButton(
                        text = "Continuar",
                        onClick = { showDiscardConfirm = false },
                    )
                }
            },
        )
    }
}

/**
 * Formulário para criar ou editar treino estruturado de Natação (Modo Piscina),
 * suportando Piscina 25m/50m, Descanso Fixo ou Send-off, e múltiplos blocos por Estilo e Equipamento.
 */
@Composable
fun StructuredSwimWorkoutDialog(
    existingWorkout: StructuredWorkoutEntity?,
    existingSteps: List<StructuredWorkoutStepEntity>,
    currentCssPaceSec: Int?,
    onDismiss: () -> Unit,
    onSave: (StructuredWorkoutEntity, List<StructuredWorkoutStepEntity>) -> Unit,
) {
    val initialWarmup = existingSteps.firstOrNull {
        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.AQUECIMENTO
    }?.targetDistanceMeters ?: 200
    val initialCooldown = existingSteps.firstOrNull {
        IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.DESAQUECIMENTO
    }?.targetDistanceMeters ?: 100

    val initialBlocks = remember(existingSteps) {
        val workSteps = existingSteps.filter { IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.TIRO }
        if (workSteps.isEmpty()) {
            listOf(
                SwimBlockDraft(
                    repetitions = 8,
                    distanceMeters = 50,
                    restSeconds = 30,
                    sendOffSeconds = 75,
                    strokeStyle = SwimStrokeStyle.CRAWL,
                    equipmentFocus = SwimEquipmentFocus.NADO_COMPLETO,
                )
            )
        } else {
            workSteps.map { w ->
                val matchingRest = existingSteps.firstOrNull {
                    IntervalPhaseType.fromName(it.phaseType) == IntervalPhaseType.DESCANSO &&
                        it.repeatGroupId != null && it.repeatGroupId == w.repeatGroupId
                }
                SwimBlockDraft(
                    repetitions = w.repetitions.coerceAtLeast(1),
                    distanceMeters = w.targetDistanceMeters ?: 50,
                    restSeconds = matchingRest?.targetDurationSeconds ?: 30,
                    sendOffSeconds = w.sendOffSeconds ?: matchingRest?.sendOffSeconds ?: 75,
                    strokeStyle = SwimStrokeStyle.fromName(w.swimStrokeStyle) ?: SwimStrokeStyle.CRAWL,
                    equipmentFocus = SwimEquipmentFocus.fromName(w.swimEquipmentFocus) ?: SwimEquipmentFocus.NADO_COMPLETO,
                )
            }
        }
    }

    var name by remember(existingWorkout) { mutableStateOf(existingWorkout?.name ?: "8x 50m Crawl Send-off") }
    var poolLength by remember(existingWorkout) { mutableIntStateOf(existingWorkout?.poolLengthMeters ?: 25) }
    var restMode by remember(existingWorkout) {
        mutableStateOf(IntervalRestMode.fromName(existingWorkout?.restMode ?: IntervalRestMode.SEND_OFF.name))
    }
    var warmupMetersText by remember(existingWorkout) { mutableStateOf(initialWarmup.toString()) }
    var cooldownMetersText by remember(existingWorkout) { mutableStateOf(initialCooldown.toString()) }
    val blocks = remember(existingWorkout) {
        mutableStateListOf<SwimBlockDraft>().apply { addAll(initialBlocks) }
    }

    val canSave = name.isNotBlank() && blocks.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingWorkout == null) "Novo treino de piscina" else "Editar treino de piscina",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Nome do treino",
                    placeholder = "Ex.: 8x 50m Send-off 1:15",
                )

                Text(
                    text = "Comprimento da piscina",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    listOf(25, 50).forEach { len ->
                        FilterChip(
                            selected = poolLength == len,
                            onClick = { poolLength = len },
                            label = { Text("${len}m") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                Text(
                    text = "Modo de intervalo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    FilterChip(
                        selected = restMode == IntervalRestMode.SEND_OFF,
                        onClick = { restMode = IntervalRestMode.SEND_OFF },
                        label = { Text("Send-off (saída)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                    FilterChip(
                        selected = restMode == IntervalRestMode.FIXED_REST,
                        onClick = { restMode = IntervalRestMode.FIXED_REST },
                        label = { Text("Descanso fixo") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = warmupMetersText,
                        onValueChange = { warmupMetersText = it.filter(Char::isDigit) },
                        label = "Aquec. (m)",
                        placeholder = "200",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = cooldownMetersText,
                        onValueChange = { cooldownMetersText = it.filter(Char::isDigit) },
                        label = "Desaq. (m)",
                        placeholder = "100",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "Blocos da série principal (${blocks.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                blocks.forEachIndexed { idx, block ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Bloco ${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (blocks.size > 1) {
                                    BiofitTextButton(
                                        text = "Remover",
                                        contentColor = MaterialTheme.colorScheme.error,
                                        onClick = { blocks.removeAt(idx) },
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                BiofitTextField(
                                    value = block.repetitions.toString(),
                                    onValueChange = { v ->
                                        val parsed = v.filter(Char::isDigit).toIntOrNull() ?: 1
                                        blocks[idx] = block.copy(repetitions = parsed.coerceIn(1, 100))
                                    },
                                    label = "Reps",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                BiofitTextField(
                                    value = block.distanceMeters.toString(),
                                    onValueChange = { v ->
                                        val parsed = v.filter(Char::isDigit).toIntOrNull() ?: 25
                                        blocks[idx] = block.copy(distanceMeters = parsed.coerceIn(25, 2000))
                                    },
                                    label = "Dist. (m)",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                if (restMode == IntervalRestMode.FIXED_REST) {
                                    BiofitTextField(
                                        value = block.restSeconds.toString(),
                                        onValueChange = { v ->
                                            val parsed = v.filter(Char::isDigit).toIntOrNull() ?: 15
                                            blocks[idx] = block.copy(restSeconds = parsed.coerceIn(5, 600))
                                        },
                                        label = "Desc (s)",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    BiofitTextField(
                                        value = block.sendOffSeconds.toString(),
                                        onValueChange = { v ->
                                            val parsed = v.filter(Char::isDigit).toIntOrNull() ?: 60
                                            blocks[idx] = block.copy(sendOffSeconds = parsed.coerceIn(20, 1200))
                                        },
                                        label = "Saída (s)",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            if (restMode == IntervalRestMode.SEND_OFF) {
                                Text(
                                    text = "Send-off atual: ${StructuredWorkoutFormatters.formatClock(block.sendOffSeconds)} por tiro",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            Text(
                                text = "Estilo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SwimStrokeStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = block.strokeStyle == style,
                                        onClick = { blocks[idx] = block.copy(strokeStyle = style) },
                                        label = { Text(style.labelPt) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    )
                                }
                            }

                            Text(
                                text = "Equipamento / Foco",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SwimEquipmentFocus.entries.forEach { equip ->
                                    FilterChip(
                                        selected = block.equipmentFocus == equip,
                                        onClick = { blocks[idx] = block.copy(equipmentFocus = equip) },
                                        label = { Text(equip.labelPt) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                BiofitSecondaryButton(
                    text = "+ Adicionar bloco (estilo/equipamento)",
                    tonal = true,
                    onClick = {
                        blocks.add(
                            SwimBlockDraft(
                                repetitions = 4,
                                distanceMeters = 50,
                                restSeconds = 20,
                                sendOffSeconds = 70,
                                strokeStyle = SwimStrokeStyle.CRAWL,
                                equipmentFocus = SwimEquipmentFocus.PERNA_PRANCHA,
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = canSave,
                onClick = {
                    val workoutEntity = (existingWorkout ?: StructuredWorkoutEntity(
                        name = name.trim(),
                        modality = StructuredModality.NATACAO.name,
                        restMode = restMode.name,
                        poolLengthMeters = poolLength,
                        cssPaceSecondsPer100m = currentCssPaceSec,
                    )).copy(
                        name = name.trim(),
                        restMode = restMode.name,
                        poolLengthMeters = poolLength,
                        cssPaceSecondsPer100m = currentCssPaceSec,
                    )
                    val steps = StructuredWorkoutBuilders.buildSwimmingSteps(
                        workoutId = workoutEntity.id,
                        restMode = restMode,
                        warmupDistanceMeters = warmupMetersText.trim().toIntOrNull() ?: 0,
                        blocks = blocks.toList(),
                        cooldownDistanceMeters = cooldownMetersText.trim().toIntOrNull() ?: 0,
                    )
                    onSave(workoutEntity, steps)
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

/**
 * Diálogo para registrar o Teste CSS (Critical Swim Speed): 400m forte + 200m forte,
 * com cálculo automático imediato em min/100m e persistência no Room.
 */
@Composable
fun CssTestDialog(
    onDismiss: () -> Unit,
    onSave: (time400mSeconds: Int, time200mSeconds: Int, poolLengthMeters: Int) -> Unit,
) {
    var poolLength by remember { mutableIntStateOf(25) }
    var min400 by remember { mutableStateOf("6") }
    var sec400 by remember { mutableStateOf("40") }
    var min200 by remember { mutableStateOf("3") }
    var sec200 by remember { mutableStateOf("10") }

    val total400 = StructuredWorkoutFormatters.parseMinutesSeconds(min400, sec400)
    val total200 = StructuredWorkoutFormatters.parseMinutesSeconds(min200, sec200)
    val calculatedCss = if (total400 != null && total200 != null) {
        IntervalPerformanceMetrics.calculateCssPaceSecondsPer100m(total400, total200)
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Teste CSS (400m + 200m)", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Informe os tempos dos tiros máximos de 400m e 200m (com descanso entre eles). O CSS é o seu ritmo de limiar aeróbico na piscina.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    listOf(25, 50).forEach { len ->
                        FilterChip(
                            selected = poolLength == len,
                            onClick = { poolLength = len },
                            label = { Text("Piscina ${len}m") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                Text("Tempo nos 400m", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    BiofitTextField(
                        value = min400,
                        onValueChange = { min400 = it.filter(Char::isDigit) },
                        label = "Min",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = sec400,
                        onValueChange = { sec400 = it.filter(Char::isDigit) },
                        label = "Seg",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text("Tempo nos 200m", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    BiofitTextField(
                        value = min200,
                        onValueChange = { min200 = it.filter(Char::isDigit) },
                        label = "Min",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = sec200,
                        onValueChange = { sec200 = it.filter(Char::isDigit) },
                        label = "Seg",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (calculatedCss != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(BiofitSpacing.sm)) {
                        Text(
                            text = if (calculatedCss != null) {
                                "CSS estimado: ${StructuredWorkoutFormatters.formatSwimPace(calculatedCss)}"
                            } else {
                                "Tempo dos 400m deve ser maior que o dos 200m"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (calculatedCss != null) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (calculatedCss != null) {
                            Text(
                                text = "Referência para 100m send-off: ${StructuredWorkoutFormatters.formatClock(calculatedCss + 10)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar CSS",
                enabled = calculatedCss != null && total400 != null && total200 != null,
                onClick = {
                    if (total400 != null && total200 != null) {
                        onSave(total400, total200, poolLength)
                    }
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}
