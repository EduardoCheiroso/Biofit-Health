package com.biofit.health.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.biofit.health.data.BodyHighlighterPaths
import com.biofit.health.data.BodyRegion
import com.biofit.health.data.BodyRegionGeometry
import com.biofit.health.data.MuscleHeatmapMapper
import com.biofit.health.data.MuscleHeatmapState
import com.biofit.health.data.MuscleIntensityLevel
import com.biofit.health.data.MuscleVolumeEntry
import com.biofit.health.ui.theme.BiofitSpacing
import kotlin.math.min

/**
 * Cache singleton imutável dos Paths no espaço 0..1000 x 0..2200.
 * Evita qualquer alocação de Path ou FloatArray durante recomposições (otimizado para 4 GB RAM).
 */
private object CachedBodyPaths {
    val anterior: List<Pair<BodyRegion, List<Path>>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildPaths(BodyHighlighterPaths.anteriorRegions)
    }

    val posterior: List<Pair<BodyRegion, List<Path>>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildPaths(BodyHighlighterPaths.posteriorRegions)
    }

    private fun buildPaths(regions: List<BodyRegionGeometry>): List<Pair<BodyRegion, List<Path>>> {
        return regions.map { geometry ->
            val paths = geometry.polygons.map { coords ->
                Path().apply {
                    if (coords.size >= 6) {
                        moveTo(coords[0], coords[1])
                        var i = 2
                        while (i + 1 < coords.size) {
                            lineTo(coords[i], coords[i + 1])
                            i += 2
                        }
                        close()
                    }
                }
            }
            geometry.region to paths
        }
    }
}

@Immutable
internal data class MuscleHeatmapColors(
    val none: Color,
    val decorative: Color,
    val low: Color,
    val moderate: Color,
    val high: Color,
    val separatorStroke: Color,
    val selectedHaloStroke: Color,
    val selectedStroke: Color,
) {
    fun fillFor(intensity: MuscleIntensityLevel): Color = when (intensity) {
        MuscleIntensityLevel.NONE -> none
        MuscleIntensityLevel.LOW -> low
        MuscleIntensityLevel.MODERATE -> moderate
        MuscleIntensityLevel.HIGH -> high
    }

    companion object {
        /**
         * Paleta universal de câmera térmica (infravermelho):
         * Frio (azul escuro) -> Leve (verde-água/verde) -> Moderado (amarelo/laranja) -> Intenso (vermelho vivo).
         * Mantida fixa para todos os temas (claro e escuro).
         */
        val ThermalNone: Color = Color(0xFF1B3675)
        val ThermalDecorative: Color = Color(0xFF142857)
        val ThermalLow: Color = Color(0xFF10B981)
        val ThermalModerate: Color = Color(0xFFF59E0B)
        val ThermalHigh: Color = Color(0xFFEF4444)
        val ThermalOutlineDark: Color = Color(0xFF4A65A3).copy(alpha = 0.65f)
        val ThermalOutlineLight: Color = Color(0xFF0F1F4A).copy(alpha = 0.72f)
        val ThermalSelectedHalo: Color = Color(0xFF0F172A).copy(alpha = 0.85f)
        val ThermalSelectedStroke: Color = Color.White

        fun thermal(isDarkSurface: Boolean): MuscleHeatmapColors {
            return MuscleHeatmapColors(
                none = ThermalNone,
                decorative = ThermalDecorative,
                low = ThermalLow,
                moderate = ThermalModerate,
                high = ThermalHigh,
                separatorStroke = if (isDarkSurface) ThermalOutlineDark else ThermalOutlineLight,
                selectedHaloStroke = ThermalSelectedHalo,
                selectedStroke = ThermalSelectedStroke,
            )
        }

        fun from(colorScheme: ColorScheme): MuscleHeatmapColors {
            val isDark = colorScheme.surface.luminance() < 0.5f
            return thermal(isDarkSurface = isDark)
        }
    }
}

@Immutable
internal data class SilhouetteTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
) {
    fun screenToModel(x: Float, y: Float): Pair<Float, Float> {
        return ((x - offsetX) / scale) to ((y - offsetY) / scale)
    }
}

internal fun calculateSilhouetteTransform(
    slotLeft: Float,
    slotWidth: Float,
    slotHeight: Float,
    paddingPx: Float,
    boundsWidth: Float = BodyHighlighterPaths.VIEWPORT_WIDTH,
    boundsHeight: Float = BodyHighlighterPaths.VIEWPORT_HEIGHT,
): SilhouetteTransform {
    val availableWidth = (slotWidth - paddingPx * 2f).coerceAtLeast(0f)
    val availableHeight = (slotHeight - paddingPx * 2f).coerceAtLeast(0f)
    if (availableWidth <= 0f || availableHeight <= 0f || boundsWidth <= 0f || boundsHeight <= 0f) {
        return SilhouetteTransform(scale = 0f, offsetX = slotLeft, offsetY = 0f)
    }
    val scale = min(availableWidth / boundsWidth, availableHeight / boundsHeight)
    val drawnWidth = boundsWidth * scale
    val drawnHeight = boundsHeight * scale
    val offsetX = slotLeft + (slotWidth - drawnWidth) / 2f
    val offsetY = (slotHeight - drawnHeight) / 2f
    return SilhouetteTransform(scale = scale, offsetX = offsetX, offsetY = offsetY)
}

/**
 * Componente reutilizável de Mapa Muscular 2D (Frente e Costas) no estilo Hevy,
 * desenhado com Canvas nativo usando escala universal de câmera térmica (infravermelho).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MuscleHeatmapCard(
    title: String,
    muscleVolume: List<MuscleVolumeEntry>,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    emptyHint: String = "Conclua séries válidas para iluminar os grupos musculares trabalhados.",
    wrapInCard: Boolean = true,
    showMuscleBreakdownChips: Boolean = false,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val heatmapState = remember(muscleVolume) {
        MuscleHeatmapMapper.buildHeatmapState(muscleVolume)
    }
    var selectedRegion by remember(muscleVolume) { mutableStateOf<BodyRegion?>(null) }

    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            BiofitSectionHeader(
                title = title,
                subtitle = subtitle,
                badgeText = badgeText,
            )

            if (headerContent != null) {
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                headerContent()
            }

            Spacer(modifier = Modifier.height(BiofitSpacing.sm))

            MuscleHeatmapVisualContent(
                state = heatmapState,
                selectedRegion = selectedRegion,
                onSelectRegion = { region ->
                    selectedRegion = if (selectedRegion == region) null else region
                },
                emptyHint = emptyHint,
            )

            if (showMuscleBreakdownChips && muscleVolume.isNotEmpty()) {
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    muscleVolume.forEach { entry ->
                        val setsText = if (entry.workingSets == 1) "1 série" else "${entry.workingSets} séries"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "${entry.muscleGroupName}: $setsText",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (wrapInCard) {
        BiofitCard(
            modifier = modifier,
            contentPadding = BiofitSpacing.md,
        ) {
            content()
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun MuscleHeatmapVisualContent(
    state: MuscleHeatmapState,
    selectedRegion: BodyRegion?,
    onSelectRegion: (BodyRegion) -> Unit,
    emptyHint: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = remember(colorScheme) { MuscleHeatmapColors.from(colorScheme) }

    // Rótulos Frente e Costas separados acima da área de desenho
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Frente",
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Costas",
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Área de desenho única com enquadramento proporcional (fit inside) e recorte seguro
    MuscleHeatmapCanvas(
        state = state,
        colors = colors,
        selectedRegion = selectedRegion,
        onSelectRegion = onSelectRegion,
    )

    Spacer(modifier = Modifier.height(BiofitSpacing.sm))

    // Resumo interativo ao tocar em um músculo
    val selectedStat = selectedRegion?.let { state.statFor(it) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selectedStat != null && selectedStat.workingSets > 0) {
            colorScheme.primaryContainer
        } else {
            colorScheme.surfaceVariant
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = when {
                selectedStat != null -> selectedStat.summaryText()
                state.totalWorkingSets == 0 -> emptyHint
                else -> "Toque em um músculo no mapa para ver o total de séries."
            },
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selectedStat != null) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selectedStat != null && selectedStat.workingSets > 0) {
                colorScheme.onPrimaryContainer
            } else {
                colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.xs),
        )
    }

    Spacer(modifier = Modifier.height(BiofitSpacing.sm))

    // Legenda compacta de intensidade térmica: Sem treino -> Leve -> Moderado -> Intenso
    MuscleIntensityLegend(colors = colors)
}

@Composable
private fun MuscleHeatmapCanvas(
    state: MuscleHeatmapState,
    colors: MuscleHeatmapColors,
    selectedRegion: BodyRegion?,
    onSelectRegion: (BodyRegion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paddingPx = with(LocalDensity.current) { 6.dp.toPx() }
    val currentOnSelectRegion by rememberUpdatedState(onSelectRegion)
    val separatorStroke = remember {
        Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val selectedHaloStroke = remember {
        Stroke(width = 24f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val selectedStroke = remember {
        Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.12f)
            .clipToBounds()
            .semantics { contentDescription = "Mapa muscular — Frente e Costas" }
            .pointerInput(paddingPx) {
                detectTapGestures { tapOffset ->
                    val halfWidth = size.width / 2f
                    val isAnterior = tapOffset.x < halfWidth
                    val slotLeft = if (isAnterior) 0f else halfWidth
                    val transform = calculateSilhouetteTransform(
                        slotLeft = slotLeft,
                        slotWidth = halfWidth,
                        slotHeight = size.height.toFloat(),
                        paddingPx = paddingPx,
                    )
                    if (transform.scale <= 0f) return@detectTapGestures
                    val (modelX, modelY) = transform.screenToModel(tapOffset.x, tapOffset.y)
                    val geometries = if (isAnterior) {
                        BodyHighlighterPaths.anteriorRegions
                    } else {
                        BodyHighlighterPaths.posteriorRegions
                    }
                    val hit = BodyHighlighterPaths.hitTest(geometries, modelX, modelY)
                    if (hit != null) {
                        currentOnSelectRegion(hit)
                    }
                }
            },
    ) {
        val halfWidth = size.width / 2f
        val anteriorTransform = calculateSilhouetteTransform(
            slotLeft = 0f,
            slotWidth = halfWidth,
            slotHeight = size.height,
            paddingPx = paddingPx,
        )
        val posteriorTransform = calculateSilhouetteTransform(
            slotLeft = halfWidth,
            slotWidth = halfWidth,
            slotHeight = size.height,
            paddingPx = paddingPx,
        )

        drawBodySilhouette(
            paths = CachedBodyPaths.anterior,
            transform = anteriorTransform,
            state = state,
            colors = colors,
            selectedRegion = selectedRegion,
            separatorStroke = separatorStroke,
            selectedHaloStroke = selectedHaloStroke,
            selectedStroke = selectedStroke,
        )
        drawBodySilhouette(
            paths = CachedBodyPaths.posterior,
            transform = posteriorTransform,
            state = state,
            colors = colors,
            selectedRegion = selectedRegion,
            separatorStroke = separatorStroke,
            selectedHaloStroke = selectedHaloStroke,
            selectedStroke = selectedStroke,
        )
    }
}

private fun DrawScope.drawBodySilhouette(
    paths: List<Pair<BodyRegion, List<Path>>>,
    transform: SilhouetteTransform,
    state: MuscleHeatmapState,
    colors: MuscleHeatmapColors,
    selectedRegion: BodyRegion?,
    separatorStroke: Stroke,
    selectedHaloStroke: Stroke,
    selectedStroke: Stroke,
) {
    if (transform.scale <= 0f) return
    withTransform({
        translate(left = transform.offsetX, top = transform.offsetY)
        scale(scaleX = transform.scale, scaleY = transform.scale, pivot = Offset.Zero)
    }) {
        // 1. Preenchimento térmico e contorno sutil da silhueta
        for (i in paths.indices) {
            val (region, regionPaths) = paths[i]
            val fillColor = if (!region.isInteractive) {
                colors.decorative
            } else {
                val intensity = state.regionStats[region]?.intensity ?: MuscleIntensityLevel.NONE
                colors.fillFor(intensity)
            }
            for (p in regionPaths.indices) {
                val path = regionPaths[p]
                drawPath(path = path, color = fillColor)
                drawPath(path = path, color = colors.separatorStroke, style = separatorStroke)
            }
        }

        // 2. Contorno de destaque branco brilhante sobre o músculo selecionado
        if (selectedRegion != null) {
            for (i in paths.indices) {
                val (region, regionPaths) = paths[i]
                if (region == selectedRegion) {
                    for (p in regionPaths.indices) {
                        val path = regionPaths[p]
                        drawPath(
                            path = path,
                            color = colors.selectedHaloStroke,
                            style = selectedHaloStroke,
                        )
                        drawPath(
                            path = path,
                            color = colors.selectedStroke,
                            style = selectedStroke,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MuscleIntensityLegend(
    colors: MuscleHeatmapColors,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendSwatchItem(color = colors.none, label = "Sem treino")
        Spacer(modifier = Modifier.width(12.dp))
        LegendSwatchItem(color = colors.low, label = "Leve")
        Spacer(modifier = Modifier.width(12.dp))
        LegendSwatchItem(color = colors.moderate, label = "Moderado")
        Spacer(modifier = Modifier.width(12.dp))
        LegendSwatchItem(color = colors.high, label = "Intenso")
    }
}

@Composable
private fun LegendSwatchItem(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
