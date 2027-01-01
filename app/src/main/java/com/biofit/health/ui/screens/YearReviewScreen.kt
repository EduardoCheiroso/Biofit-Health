package com.biofit.health.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.YearReviewCalculator
import com.biofit.health.data.YearReviewMode
import com.biofit.health.data.YearReviewPresentation
import com.biofit.health.data.YearReviewSummary
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitStatCard
import com.biofit.health.ui.theme.BiofitSpacing
import com.biofit.health.ui.theme.LocalBiofitExtendedColors
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ReviewSlideType {
    CONSISTENCY,
    VOLUME,
    HIGHLIGHTS,
    STEPS_AND_RUN,
    CALISTHENICS_AND_DELOAD,
    FINAL_SUMMARY,
}

@Composable
fun YearReviewScreen(
    repository: BiofitRepository,
    onClose: () -> Unit,
    onSelectedYearChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalBiofitExtendedColors.current.isDark
    val today = remember { LocalDate.now() }
    val currentYear = today.year
    var selectedYear by rememberSaveable { mutableIntStateOf(currentYear) }
    var shareFeedback by remember { mutableStateOf<String?>(null) }
    val presentation = remember(selectedYear, today) {
        YearReviewCalculator.resolvePresentation(selectedYear = selectedYear, today = today)
    }

    val reviewFlow = remember(selectedYear) { repository.observeYearReview(selectedYear) }
    val summary by reviewFlow.collectAsStateWithLifecycle(
        initialValue = YearReviewSummary(
            year = selectedYear,
            availableYears = listOf(selectedYear),
            totalWorkouts = 0,
            totalMinutesTrained = 0L,
            mostActiveMonthName = null,
            mostActiveMonthWorkouts = 0,
            favoriteWeekdayName = null,
            favoriteWeekdayWorkouts = 0,
            longestWeeklyStreakInYear = 0,
            totalVolumeKg = 0.0,
            funVolumeComparison = null,
            totalWorkingSets = 0,
            totalReps = 0,
            topExercises = emptyList(),
            topMuscleGroupName = null,
            topMuscleGroupSets = 0,
            personalRecordsBrokenInYear = 0,
            biggestProgressHighlight = null,
            totalStepsInYear = 0L,
            bestStepDay = null,
            totalRunsCount = 0,
            totalRunDistanceKm = 0.0,
            longestRunKm = 0.0,
            completedCalisthenicsStepsCount = 0,
            bestCalisthenicsMarks = emptyList(),
            deloadWeeksCount = 0,
        )
    )
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    val slides = remember(summary) {
        buildList {
            if (summary.hasWorkoutData) add(ReviewSlideType.CONSISTENCY)
            if (summary.hasVolumeData) add(ReviewSlideType.VOLUME)
            if (summary.hasHighlightsData) add(ReviewSlideType.HIGHLIGHTS)
            if (summary.hasStepsOrRunData) add(ReviewSlideType.STEPS_AND_RUN)
            if (summary.hasCalisthenicsOrDeloadData) add(ReviewSlideType.CALISTHENICS_AND_DELOAD)
            if (summary.hasAnyData) add(ReviewSlideType.FINAL_SUMMARY)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.xs),
    ) {
        // Barra superior: seletor de ano + botão fechar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                summary.availableYears.forEach { year ->
                    FilterChip(
                        selected = selectedYear == year,
                        onClick = {
                            selectedYear = year
                            shareFeedback = null
                            onSelectedYearChange(year)
                        },
                        label = { Text(year.toString()) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_close),
                    contentDescription = "Fechar retrospectiva",
                )
            }
        }

        // Cabeçalho dinâmico (título + subtítulo discreto quando jan-nov do ano atual)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = BiofitSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = presentation.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            presentation.subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (slides.isEmpty()) {
            Spacer(modifier = Modifier.height(BiofitSpacing.lg))
            val emptyTitle = if (presentation.mode == YearReviewMode.SO_FAR) {
                "Seu resumo de $selectedYear está começando"
            } else {
                "Sua retrospectiva de $selectedYear está começando"
            }
            BiofitEmptyState(
                title = emptyTitle,
                description = "Conclua treinos, corridas ou registre passos em $selectedYear para desbloquear os cartões de conquistas do ano.",
                iconRes = R.drawable.ic_records,
                actionLabel = "Voltar",
                onActionClick = onClose,
            )
            return
        }

        val pagerState = rememberPagerState(
            initialPage = 0,
            pageCount = { slides.size },
        )

        // Barra de progresso estilo Stories no topo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = BiofitSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            slides.indices.forEach { index ->
                val filled = index <= pagerState.currentPage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                )
            }
        }

        // Pager nativo (HorizontalPager)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            val slide = slides[page]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = BiofitSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
            ) {
                when (slide) {
                    ReviewSlideType.CONSISTENCY -> ConsistencyStoryCard(summary, presentation)
                    ReviewSlideType.VOLUME -> VolumeStoryCard(summary, weightUnit, presentation)
                    ReviewSlideType.HIGHLIGHTS -> HighlightsStoryCard(summary, presentation)
                    ReviewSlideType.STEPS_AND_RUN -> StepsAndRunStoryCard(summary, presentation)
                    ReviewSlideType.CALISTHENICS_AND_DELOAD -> CalisthenicsAndDeloadStoryCard(summary, presentation)
                    ReviewSlideType.FINAL_SUMMARY -> FinalSummaryStoryCard(
                        summary = summary,
                        weightUnit = weightUnit,
                        presentation = presentation,
                        shareFeedback = shareFeedback,
                        onSharePng = {
                            val result = YearReviewShareRenderer.renderAndShare(
                                context = context,
                                summary = summary,
                                weightUnit = weightUnit,
                                darkTheme = isDark,
                            )
                            shareFeedback = result.fold(
                                onSuccess = { "Resumo PNG pronto para salvar ou compartilhar!" },
                                onFailure = { "Não foi possível gerar o resumo: ${it.message ?: "erro inesperado"}" },
                            )
                        },
                    )
                }
            }
        }

        // Navegação inferior entre cartões
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = BiofitSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BiofitSecondaryButton(
                text = "Anterior",
                enabled = pagerState.currentPage > 0,
                onClick = {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                },
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${pagerState.currentPage + 1}/${slides.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            BiofitPrimaryButton(
                text = if (pagerState.currentPage < slides.lastIndex) "Próximo" else "Concluir",
                onClick = {
                    if (pagerState.currentPage < slides.lastIndex) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onClose()
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StorySlideBanner(
    kicker: String,
    headline: String,
    subtitle: String,
) {
    BiofitCard(
        contentPadding = BiofitSpacing.md,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = kicker.uppercase(Locale("pt", "BR")),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        Text(
            text = headline,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun ConsistencyStoryCard(
    summary: YearReviewSummary,
    presentation: YearReviewPresentation,
) {
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }
    val hours = summary.totalMinutesTrained / 60L
    val mins = summary.totalMinutesTrained % 60L
    val timeLabel = when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins} min"
    }

    StorySlideBanner(
        kicker = "${presentation.kickerPrefix} • Constância",
        headline = "${numFmt.format(summary.totalWorkouts)} treinos concluídos!",
        subtitle = "Cada sessão construiu o seu ritmo e fortaleceu o seu hábito ao longo do ano.",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
    ) {
        BiofitStatCard(
            title = "Tempo treinado",
            value = timeLabel,
            subtitle = "dedicados à sua saúde",
            highlight = true,
            modifier = Modifier.weight(1f),
        )
        BiofitStatCard(
            title = "Maior sequência",
            value = if (summary.longestWeeklyStreakInYear == 1) "1 sem." else "${summary.longestWeeklyStreakInYear} sem.",
            subtitle = "semanas seguidas no ano",
            highlight = false,
            modifier = Modifier.weight(1f),
        )
    }

    BiofitCard(contentPadding = BiofitSpacing.md) {
        summary.mostActiveMonthName?.let { month ->
            Text(
                text = "Mês mais ativo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$month (${summary.mostActiveMonthWorkouts} treinos)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (summary.mostActiveMonthName != null && summary.favoriteWeekdayName != null) {
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
        }
        summary.favoriteWeekdayName?.let { day ->
            Text(
                text = "Dia da semana favorito",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$day (${summary.favoriteWeekdayWorkouts} treinos)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun VolumeStoryCard(
    summary: YearReviewSummary,
    weightUnit: WeightUnit,
    presentation: YearReviewPresentation,
) {
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }
    val converted = weightUnit.fromKg(summary.totalVolumeKg)
    val volumeFormatted = if (converted >= 1000.0) {
        String.format(Locale("pt", "BR"), "%.1f mil %s", converted / 1000.0, weightUnit.symbol)
    } else {
        "${numFmt.format(converted.toLong())} ${weightUnit.symbol}"
    }

    StorySlideBanner(
        kicker = "${presentation.kickerPrefix} • Força & Volume",
        headline = if (summary.totalVolumeKg > 0.0) "$volumeFormatted levantados!" else "${numFmt.format(summary.totalWorkingSets)} séries válidas!",
        subtitle = summary.funVolumeComparison ?: "Força acumulada série após série ao longo de ${summary.year}.",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
    ) {
        BiofitStatCard(
            title = "Séries válidas",
            value = numFmt.format(summary.totalWorkingSets),
            subtitle = "aquecimentos não contam",
            highlight = true,
            modifier = Modifier.weight(1f),
        )
        BiofitStatCard(
            title = "Repetições",
            value = numFmt.format(summary.totalReps),
            subtitle = "executadas com foco",
            highlight = false,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HighlightsStoryCard(
    summary: YearReviewSummary,
    presentation: YearReviewPresentation,
) {
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }

    StorySlideBanner(
        kicker = "${presentation.kickerPrefix} • Destaques & Recordes",
        headline = if (summary.personalRecordsBrokenInYear > 0) {
            "${numFmt.format(summary.personalRecordsBrokenInYear)} recordes pessoais!"
        } else {
            "Seus exercícios favoritos"
        },
        subtitle = summary.topMuscleGroupName?.let {
            "Grupo muscular mais treinado: $it (${summary.topMuscleGroupSets} séries)"
        } ?: "Evolução sólida nos seus movimentos principais.",
    )

    if (summary.topExercises.isNotEmpty()) {
        BiofitCard(contentPadding = BiofitSpacing.md) {
            Text(
                text = "Top 3 exercícios mais feitos",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.sm))
            summary.topExercises.forEachIndexed { idx, ex ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${idx + 1}. ${ex.exerciseName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = "${ex.setsCount} séries",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (idx == 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (idx < summary.topExercises.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
            }
        }
    }

    summary.biggestProgressHighlight?.let { highlight ->
        BiofitCard(contentPadding = BiofitSpacing.md) {
            Text(
                text = "Maior destaque de evolução",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = highlight.exerciseName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "De ${highlight.startMetricFormatted} para ${highlight.bestMetricFormatted} (${highlight.improvementLabel})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun StepsAndRunStoryCard(
    summary: YearReviewSummary,
    presentation: YearReviewPresentation,
) {
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }
    val brDateFmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("pt", "BR")) }

    StorySlideBanner(
        kicker = "${presentation.kickerPrefix} • Passos & Corrida",
        headline = if (summary.totalStepsInYear > 0L) {
            "${numFmt.format(summary.totalStepsInYear)} passos!"
        } else {
            String.format(Locale("pt", "BR"), "%.1f km corridos!", summary.totalRunDistanceKm)
        },
        subtitle = "Movimento diário que fortalece o coração e a energia para o dia a dia.",
    )

    if (summary.totalStepsInYear > 0L) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitStatCard(
                title = "Total de passos",
                value = numFmt.format(summary.totalStepsInYear),
                subtitle = "acumulados em ${summary.year}",
                highlight = true,
                modifier = Modifier.weight(1f),
            )
            summary.bestStepDay?.let { best ->
                val dateLabel = try {
                    LocalDate.parse(best.dateIso).format(brDateFmt)
                } catch (_: Exception) {
                    best.dateIso
                }
                BiofitStatCard(
                    title = "Recorde em 1 dia",
                    value = numFmt.format(best.steps),
                    subtitle = dateLabel,
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (summary.totalRunsCount > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitStatCard(
                title = "Distância corrida",
                value = String.format(Locale("pt", "BR"), "%.1f km", summary.totalRunDistanceKm),
                subtitle = if (summary.totalRunsCount == 1) "1 corrida" else "${summary.totalRunsCount} corridas",
                highlight = true,
                modifier = Modifier.weight(1f),
            )
            BiofitStatCard(
                title = "Maior corrida",
                value = String.format(Locale("pt", "BR"), "%.1f km", summary.longestRunKm),
                subtitle = "melhor distância no ano",
                highlight = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CalisthenicsAndDeloadStoryCard(
    summary: YearReviewSummary,
    presentation: YearReviewPresentation,
) {
    StorySlideBanner(
        kicker = "${presentation.kickerPrefix} • Calistenia & Treino Inteligente",
        headline = "Domínio corporal e recuperação planejada",
        subtitle = "Evoluir com técnica e respeitar semanas de deload é sinal de treino inteligente.",
    )

    if (summary.completedCalisthenicsStepsCount > 0 || summary.deloadWeeksCount > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            if (summary.completedCalisthenicsStepsCount > 0) {
                BiofitStatCard(
                    title = "Degraus concluídos",
                    value = summary.completedCalisthenicsStepsCount.toString(),
                    subtitle = "nas escadas de calistenia",
                    highlight = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (summary.deloadWeeksCount > 0) {
                BiofitStatCard(
                    title = "Semanas de deload",
                    value = summary.deloadWeeksCount.toString(),
                    subtitle = "recuperação inteligente",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (summary.bestCalisthenicsMarks.isNotEmpty()) {
        BiofitCard(contentPadding = BiofitSpacing.md) {
            Text(
                text = "Melhores marcas de calistenia no ano",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            summary.bestCalisthenicsMarks.forEachIndexed { idx, mark ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = mark.exerciseName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = mark.formattedMark,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (idx < summary.bestCalisthenicsMarks.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun FinalSummaryStoryCard(
    summary: YearReviewSummary,
    weightUnit: WeightUnit,
    presentation: YearReviewPresentation,
    shareFeedback: String?,
    onSharePng: () -> Unit,
) {
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }
    val bannerKicker = if (presentation.mode == YearReviewMode.SO_FAR) {
        "O que foi feito até agora • ${summary.year}"
    } else {
        "Retrospectiva de ${summary.year}"
    }
    val bannerSubtitle = if (presentation.subtitle != null) {
        "${presentation.subtitle} Salve ou compartilhe seu resumo gerado 100% offline no celular."
    } else {
        "Salve ou compartilhe seu cartão de resumo gerado 100% offline no celular."
    }

    StorySlideBanner(
        kicker = bannerKicker,
        headline = "Parabéns pela jornada em ${summary.year}!",
        subtitle = bannerSubtitle,
    )

    BiofitCard(contentPadding = BiofitSpacing.md) {
        val lines = buildList {
            if (summary.totalWorkouts > 0) {
                val hours = summary.totalMinutesTrained / 60L
                val mins = summary.totalMinutesTrained % 60L
                val timeStr = if (hours > 0) "${hours}h ${mins}m" else "${mins} min"
                add("Treinos concluídos" to "${numFmt.format(summary.totalWorkouts)} ($timeStr)")
            }
            if (summary.totalVolumeKg > 0.0) {
                add("Volume levantado" to weightUnit.formatWithUnit(summary.totalVolumeKg))
            }
            if (summary.personalRecordsBrokenInYear > 0) {
                add("Recordes pessoais" to numFmt.format(summary.personalRecordsBrokenInYear))
            }
            if (summary.longestWeeklyStreakInYear > 0) {
                add("Maior sequência" to "${summary.longestWeeklyStreakInYear} sem.")
            }
            if (summary.totalStepsInYear > 0L) {
                add("Passos no ano" to numFmt.format(summary.totalStepsInYear))
            }
            if (summary.totalRunDistanceKm > 0.0) {
                add("Distância corrida" to String.format(Locale("pt", "BR"), "%.1f km", summary.totalRunDistanceKm))
            }
            if (summary.deloadWeeksCount > 0) {
                add("Semanas de deload" to summary.deloadWeeksCount.toString())
            }
        }

        lines.forEachIndexed { idx, (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (idx < lines.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        BiofitPrimaryButton(
            text = "Salvar / Compartilhar resumo (PNG)",
            onClick = onSharePng,
            modifier = Modifier.fillMaxWidth(),
        )

        if (shareFeedback != null) {
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = shareFeedback,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
