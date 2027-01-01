package com.biofit.health.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.biofit.health.data.entity.IntervalPhaseType
import com.biofit.health.data.entity.SwimStrokeStyle
import com.biofit.health.interval.IntervalChartsAnalytics
import com.biofit.health.interval.RunIntervalChartSummary
import com.biofit.health.interval.RunPaceBarStatus
import com.biofit.health.interval.RunSplitRow
import com.biofit.health.interval.StructuredWorkoutFormatters
import com.biofit.health.interval.SwimPaceEvolutionSummary
import com.biofit.health.interval.SwimPaceTrend
import com.biofit.health.interval.SwimWeeklyVolumeSummary
import com.biofit.health.running.RunMetricsCalculator
import com.biofit.health.ui.theme.BiofitSpacing
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

// Paleta semântica leve e de alto contraste (claro/escuro) para gráficos de performance
private val FasterGreenLight = Color(0xFF2E7D32)
private val FasterGreenDark = Color(0xFF66BB6A)
private val SlowerAmberLight = Color(0xFFC65A1E)
private val SlowerAmberDark = Color(0xFFFFB74D)

// Paleta fixa por estilo de natação (distintas e legíveis em fundo claro e escuro)
private fun swimStyleColor(style: SwimStrokeStyle, isDark: Boolean): Color {
    return when (style) {
        SwimStrokeStyle.CRAWL -> if (isDark) Color(0xFF4FC3F7) else Color(0xFF0277BD)
        SwimStrokeStyle.COSTAS -> if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32)
        SwimStrokeStyle.PEITO -> if (isDark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
        SwimStrokeStyle.BORBOLETA -> if (isDark) Color(0xFFCE93D8) else Color(0xFF7B1FA2)
        SwimStrokeStyle.MEDLEY -> if (isDark) Color(0xFFF06292) else Color(0xFFC2185B)
    }
}

private fun formatShortPace(paceSeconds: Int?): String {
    if (paceSeconds == null || paceSeconds <= 0) return "--:--"
    val min = paceSeconds / 60
    val sec = paceSeconds % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}

private fun formatMetersCompact(meters: Int): String {
    return when {
        meters <= 0 -> "0m"
        meters >= 1000 -> String.format(Locale("pt", "BR"), "%.1fk", meters / 1000.0)
        else -> "${meters}m"
    }
}

/**
 * Conteúdo reutilizável de gráficos de Corrida:
 * - Gráfico de barras de Pace por tiro (topo = mais rápido) com linha tracejada de Pace Alvo.
 * - Tabela limpa de Parciais (splits) por tiro/volta com tempo, distância, pace e Δ alvo.
 */
@Composable
fun RunIntervalPaceChartContent(
    summary: RunIntervalChartSummary,
    showSplitsTable: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fasterColor = if (isDark) FasterGreenDark else FasterGreenLight
    val slowerColor = if (isDark) SlowerAmberDark else SlowerAmberLight
    val onTargetColor = MaterialTheme.colorScheme.primary
    val targetLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
    ) {
        if (!summary.hasChartData) {
            Text(
                text = "Sem voltas com distância/pace suficientes para montar o gráfico.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        // Métricas resumidas dos tiros
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            MiniMetricChip(
                label = "Médio",
                value = StructuredWorkoutFormatters.formatRunPace(summary.avgPaceSecondsPerKm),
                modifier = Modifier.weight(1f),
            )
            MiniMetricChip(
                label = "Melhor",
                value = StructuredWorkoutFormatters.formatRunPace(summary.bestPaceSecondsPerKm),
                modifier = Modifier.weight(1f),
            )
            summary.targetPaceSecondsPerKm?.let { target ->
                MiniMetricChip(
                    label = "Alvo",
                    value = StructuredWorkoutFormatters.formatRunPace(target),
                    highlighted = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Badge de Negative Split / Consistência
        summary.negativeSplitDeltaSeconds?.let { negDelta ->
            val splitLabel = when {
                negDelta <= -3 -> "Negative split (${negDelta}s na 2ª metade)"
                negDelta >= 4 -> "Queda na 2ª metade (+${negDelta}s)"
                else -> "Ritmo estável entre metades (${IntervalChartsAnalytics.formatSignedDeltaSeconds(negDelta)})"
            }
            val splitTint = when {
                negDelta <= -3 -> fasterColor
                negDelta >= 4 -> slowerColor
                else -> onTargetColor
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(splitTint),
                )
                Text(
                    text = splitLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Cálculo de escala (eixo invertido: menor pace em seg/km fica mais alto = mais rápido)
        val scale = remember(summary.bars, summary.targetPaceSecondsPerKm) {
            val allValues = buildList {
                summary.bars.forEach { add(it.paceSecondsPerKm) }
                summary.targetPaceSecondsPerKm?.let { add(it) }
            }
            val minPace = allValues.minOrNull() ?: 240
            val maxPace = allValues.maxOrNull() ?: 360
            val padding = ((maxPace - minPace) * 0.25f).roundToInt().coerceAtLeast(8)
            val fastBound = (minPace - padding).coerceAtLeast(90)
            val slowBound = maxPace + padding
            val span = (slowBound - fastBound).coerceAtLeast(10)
            Triple(fastBound, slowBound, span)
        }
        val (fastBound, slowBound, span) = scale

        fun paceToHeightFraction(paceSec: Int): Float {
            // Mais rápido (menor pace) => fração mais alta (próxima de 1.0)
            return ((slowBound - paceSec).toFloat() / span.toFloat()).coerceIn(0.12f, 0.98f)
        }

        val targetFraction = summary.targetPaceSecondsPerKm?.let { paceToHeightFraction(it) }
        val chartHeight = 148.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight + 36.dp),
        ) {
            // Área de barras + linha tracejada de alvo
            val needsHorizontalScroll = summary.bars.size > 7
            val barsScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight),
            ) {
                // Linhas guia de fundo + linha de pace alvo
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val h = size.height
                    val w = size.width
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h * 0.25f),
                        end = Offset(w, h * 0.25f),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h * 0.65f),
                        end = Offset(w, h * 0.65f),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h - 1.dp.toPx()),
                        end = Offset(w, h - 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                    if (targetFraction != null) {
                        val y = h * (1f - targetFraction)
                        drawLine(
                            color = targetLineColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.8.dp.toPx(),
                            pathEffect = dashEffect,
                        )
                    }
                }

                // Etiqueta do Pace Alvo no canto superior direito da linha
                if (summary.targetPaceSecondsPerKm != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp),
                    ) {
                        Text(
                            text = "Alvo ${formatShortPace(summary.targetPaceSecondsPerKm)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                val rowModifier = if (needsHorizontalScroll) {
                    Modifier
                        .fillMaxSize()
                        .horizontalScroll(barsScrollState)
                        .padding(horizontal = 4.dp)
                } else {
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                }

                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    summary.bars.forEach { bar ->
                        val frac = paceToHeightFraction(bar.paceSecondsPerKm)
                        val barColor = when (bar.status) {
                            RunPaceBarStatus.FASTER_THAN_TARGET -> fasterColor
                            RunPaceBarStatus.ON_TARGET -> onTargetColor
                            RunPaceBarStatus.SLOWER_THAN_TARGET -> slowerColor
                            RunPaceBarStatus.NO_TARGET -> onTargetColor
                        }
                        val colMod = if (needsHorizontalScroll) {
                            Modifier.width(42.dp).fillMaxHeight()
                        } else {
                            Modifier.weight(1f).fillMaxHeight()
                        }
                        Column(
                            modifier = colMod,
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = formatShortPace(bar.paceSecondsPerKm),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.68f)
                                    .height((chartHeight - 24.dp) * frac)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
            }

            // Rótulos do eixo X (T1, T2, ...) sincronizados com a rolagem das barras
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(28.dp)
                    .then(
                        if (needsHorizontalScroll) Modifier.horizontalScroll(barsScrollState) else Modifier,
                    )
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                summary.bars.forEach { bar ->
                    val labelMod = if (summary.bars.size > 7) Modifier.width(42.dp) else Modifier.weight(1f)
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = labelMod,
                        maxLines = 1,
                    )
                }
            }
        }

        // Legenda de cores (apenas quando há pace alvo)
        if (summary.targetPaceSecondsPerKm != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDotItem(color = fasterColor, label = "Mais rápido")
                LegendDotItem(color = onTargetColor, label = "No alvo")
                LegendDotItem(color = slowerColor, label = "Mais lento")
            }
        }

        // Tabela de parciais (splits)
        if (showSplitsTable && summary.allSplits.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Parciais (splits)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            RunSplitsTable(
                splits = summary.allSplits,
                fasterColor = fasterColor,
                slowerColor = slowerColor,
                onTargetColor = onTargetColor,
            )
        }
    }
}

@Composable
private fun RunSplitsTable(
    splits: List<RunSplitRow>,
    fasterColor: Color,
    slowerColor: Color,
    onTargetColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Fase",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.35f),
            )
            Text(
                text = "Tempo",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.8f),
            )
            Text(
                text = "Dist.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.75f),
            )
            Text(
                text = "Pace",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.95f),
            )
        }

        splits.forEach { split ->
            val repLabel = if (split.repetitionTotal > 1) " ${split.repetitionIndex}/${split.repetitionTotal}" else ""
            val distLabel = if (split.distanceMeters >= 10.0) "${split.distanceMeters.roundToInt()}m" else "—"
            val paceColor = when (split.status) {
                RunPaceBarStatus.FASTER_THAN_TARGET -> fasterColor
                RunPaceBarStatus.SLOWER_THAN_TARGET -> slowerColor
                RunPaceBarStatus.ON_TARGET -> onTargetColor
                RunPaceBarStatus.NO_TARGET -> MaterialTheme.colorScheme.onSurface
            }
            val deltaSuffix = split.deltaToTargetSeconds?.let { d ->
                " (${IntervalChartsAnalytics.formatSignedDeltaSeconds(d)})"
            }.orEmpty()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1.35f)) {
                    Text(
                        text = "${split.lapIndex}. ${split.phaseType.labelPt}$repLabel",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (split.phaseType == IntervalPhaseType.TIRO) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (deltaSuffix.isNotBlank()) {
                        Text(
                            text = "Alvo$deltaSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = paceColor,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = RunMetricsCalculator.formatDuration(split.durationSeconds),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.8f),
                )
                Text(
                    text = distLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.75f),
                )
                Text(
                    text = formatShortPace(split.paceSecondsPerKm),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = paceColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.95f),
                )
            }
        }
    }
}

/**
 * Gráfico de evolução do pace/100m por tiro na Natação.
 * Curva ascendente = melhora de ritmo (menor tempo por 100m no topo).
 */
@Composable
fun SwimPaceEvolutionChartCard(
    summary: SwimPaceEvolutionSummary,
    cssPaceSecondsPer100m: Int?,
    showingAllSessions: Boolean,
    onToggleScope: (Boolean) -> Unit,
    hasMultipleSessions: Boolean,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fasterColor = if (isDark) FasterGreenDark else FasterGreenLight
    val slowerColor = if (isDark) SlowerAmberDark else SlowerAmberLight
    val lineColor = MaterialTheme.colorScheme.primary
    val cssLineColor = if (isDark) Color(0xFF4FC3F7) else Color(0xFF0288D1)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    BiofitCard(modifier = modifier, contentPadding = BiofitSpacing.sm) {
        val badgeText = when (summary.trend) {
            SwimPaceTrend.IMPROVING -> "Evoluindo (${IntervalChartsAnalytics.formatSignedDeltaSeconds(summary.trendDeltaSeconds)})"
            SwimPaceTrend.DECLINING -> "Queda (${IntervalChartsAnalytics.formatSignedDeltaSeconds(summary.trendDeltaSeconds)})"
            SwimPaceTrend.STABLE -> "Estável"
            SwimPaceTrend.INSUFFICIENT_DATA -> null
        }
        BiofitSectionHeader(
            title = "Evolução do pace/100m por tiro",
            subtitle = "Quanto mais alto na curva, mais rápido o tiro. Pontos verdes indicam melhora sobre o tiro anterior.",
            badgeText = badgeText,
            badgeHighlighted = summary.trend == SwimPaceTrend.IMPROVING,
        )

        if (hasMultipleSessions) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                FilterChip(
                    selected = !showingAllSessions,
                    onClick = { onToggleScope(false) },
                    label = { Text("Última sessão", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                FilterChip(
                    selected = showingAllSessions,
                    onClick = { onToggleScope(true) },
                    label = { Text("Últimos tiros", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        if (!summary.hasChartData) {
            EmptyChartPlaceholder(
                text = "Conclua uma sessão no Modo Borda para acompanhar a evolução do pace/100m e SWOLF a cada tiro.",
            )
            return@BiofitCard
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            MiniMetricChip(
                label = "Melhor",
                value = StructuredWorkoutFormatters.formatSwimPace(summary.bestPaceSecondsPer100m),
                highlighted = true,
                modifier = Modifier.weight(1f),
            )
            MiniMetricChip(
                label = "Médio",
                value = StructuredWorkoutFormatters.formatSwimPace(summary.avgPaceSecondsPer100m),
                modifier = Modifier.weight(1f),
            )
            summary.avgSwolf?.let { swolf ->
                MiniMetricChip(
                    label = "SWOLF",
                    value = swolf.toString(),
                    modifier = Modifier.weight(0.75f),
                )
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        val scale = remember(summary.points, cssPaceSecondsPer100m) {
            val values = buildList {
                summary.points.forEach { add(it.paceSecondsPer100m) }
                cssPaceSecondsPer100m?.takeIf { it > 0 }?.let { add(it) }
            }
            val minVal = values.minOrNull() ?: 90
            val maxVal = values.maxOrNull() ?: 150
            val pad = ((maxVal - minVal) * 0.2f).roundToInt().coerceAtLeast(4)
            val fastBound = (minVal - pad).coerceAtLeast(30)
            val slowBound = maxVal + pad
            val span = (slowBound - fastBound).coerceAtLeast(8)
            Triple(fastBound, slowBound, span)
        }
        val (fastBound, slowBound, span) = scale

        fun paceToYFraction(paceSec: Int): Float {
            // 0f = topo (mais rápido), 1f = base (mais lento)
            return ((paceSec - fastBound).toFloat() / span.toFloat()).coerceIn(0.05f, 0.95f)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Rótulos do eixo Y (rápido no topo, lento na base)
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatShortPace(fastBound),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatShortPace((fastBound + slowBound) / 2),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatShortPace(slowBound),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Canvas da curva de evolução
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                val w = size.width
                val h = size.height

                // Linhas de grade horizontais
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h * frac),
                        end = Offset(w, h * frac),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Linha tracejada do CSS (limiar), se existir
                cssPaceSecondsPer100m?.takeIf { it > 0 }?.let { css ->
                    val cssY = h * paceToYFraction(css)
                    drawLine(
                        color = cssLineColor.copy(alpha = 0.8f),
                        start = Offset(0f, cssY),
                        end = Offset(w, cssY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashEffect,
                    )
                }

                val pts = summary.points
                val count = pts.size
                val coords = pts.mapIndexed { idx, p ->
                    val x = if (count <= 1) w * 0.5f else (w * idx.toFloat() / (count - 1).toFloat())
                    val y = h * paceToYFraction(p.paceSecondsPer100m)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val path = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                coords.forEachIndexed { idx, center ->
                    val delta = pts[idx].deltaFromPreviousSeconds
                    val dotColor = when {
                        delta == null -> lineColor
                        delta < 0 -> fasterColor
                        delta > 0 -> slowerColor
                        else -> lineColor
                    }
                    drawCircle(
                        color = dotColor,
                        radius = 4.8.dp.toPx(),
                        center = center,
                    )
                }
            }
        }

        // Rótulos resumidos do eixo X (primeiro, meio, último)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 42.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = summary.points.first().label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary.points.size >= 3) {
                Text(
                    text = summary.points[summary.points.size / 2].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (summary.points.size >= 2) {
                Text(
                    text = summary.points.last().label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDotItem(color = fasterColor, label = "Melhorou")
            LegendDotItem(color = slowerColor, label = "Caiu ritmo")
            if (cssPaceSecondsPer100m != null && cssPaceSecondsPer100m > 0) {
                LegendDotItem(
                    color = cssLineColor,
                    label = "CSS ${formatShortPace(cssPaceSecondsPer100m)}",
                )
            }
        }

        // Faixa horizontal com os últimos tiros detalhados
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            summary.points.takeLast(8).forEach { pt ->
                val deltaColor = when {
                    pt.deltaFromPreviousSeconds == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    pt.deltaFromPreviousSeconds < 0 -> fasterColor
                    pt.deltaFromPreviousSeconds > 0 -> slowerColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatShortPace(pt.paceSecondsPer100m),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        pt.deltaFromPreviousSeconds?.let { d ->
                            Text(
                                text = IntervalChartsAnalytics.formatSignedDeltaSeconds(d),
                                style = MaterialTheme.typography.labelSmall,
                                color = deltaColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Gráfico de volume semanal empilhado por estilo na Natação:
 * Crawl, Costas, Peito, Borboleta e Medley.
 */
@Composable
fun SwimWeeklyVolumeStackedChartCard(
    summary: SwimWeeklyVolumeSummary,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }
    var showCurrentWeekLegend by remember { mutableStateOf(true) }

    BiofitCard(modifier = modifier, contentPadding = BiofitSpacing.sm) {
        BiofitSectionHeader(
            title = "Volume semanal por estilo",
            subtitle = "Metros empilhados nas últimas ${summary.weeks.size} semanas (Crawl, Costas, Peito, Borboleta e Medley).",
            badgeText = if (summary.currentWeekMeters > 0) "${intFmt.format(summary.currentWeekMeters)} m/sem" else null,
            badgeHighlighted = summary.currentWeekMeters > 0,
        )

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        if (!summary.hasData) {
            EmptyChartPlaceholder(
                text = "Registre blocos de natação no Modo Borda para visualizar o volume semanal empilhado por estilo.",
            )
            return@BiofitCard
        }

        val maxMeters = summary.maxWeekMeters.coerceAtLeast(1)
        val barAreaHeight = 136.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barAreaHeight + 36.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            summary.weeks.forEachIndexed { idx, week ->
                val isCurrentWeek = idx == summary.weeks.lastIndex
                val totalFrac = (week.totalMeters.toFloat() / maxMeters.toFloat()).coerceIn(0f, 1f)
                val stackedHeight = (barAreaHeight - 22.dp) * totalFrac

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (week.totalMeters > 0) formatMetersCompact(week.totalMeters) else "—",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isCurrentWeek) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCurrentWeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    if (week.totalMeters > 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(stackedHeight.coerceAtLeast(6.dp))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            // Empilha de cima para baixo (Medley -> Crawl na base)
                            SwimStrokeStyle.entries.reversed().forEach { style ->
                                val share = week.sharesByStyle[style] ?: 0f
                                if (share > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(share)
                                            .background(swimStyleColor(style, isDark)),
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = week.weekLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isCurrentWeek) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrentWeek) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Proporção por estilo",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = showCurrentWeekLegend,
                    onClick = { showCurrentWeekLegend = true },
                    label = { Text("Esta semana", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                FilterChip(
                    selected = !showCurrentWeekLegend,
                    onClick = { showCurrentWeekLegend = false },
                    label = { Text("${summary.weeks.size} sem.", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        val metersMap = if (showCurrentWeekLegend) {
            summary.currentWeekMetersByStyle
        } else {
            summary.totalWindowMetersByStyle
        }
        val sharesMap = if (showCurrentWeekLegend) {
            summary.currentWeekSharesByStyle
        } else {
            summary.totalWindowSharesByStyle
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SwimStrokeStyle.entries.forEach { style ->
                val meters = metersMap[style] ?: 0
                val pct = ((sharesMap[style] ?: 0f) * 100f).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDotItem(
                        color = swimStyleColor(style, isDark),
                        label = style.labelPt,
                    )
                    Text(
                        text = if (meters > 0) "${intFmt.format(meters)} m ($pct%)" else "0 m (0%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (meters > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMetricChip(
    label: String,
    value: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LegendDotItem(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyChartPlaceholder(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(BiofitSpacing.sm),
        )
    }
}
