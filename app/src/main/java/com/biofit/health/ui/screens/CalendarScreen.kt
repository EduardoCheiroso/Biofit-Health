package com.biofit.health.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.calendar.CalendarLogic
import com.biofit.health.calendar.integration.AndroidCalendarIntegration
import com.biofit.health.calendar.integration.toExternalEvent
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.dao.CompletedSessionSummary
import com.biofit.health.data.dao.RoutineSummary
import com.biofit.health.data.entity.CalendarEventEntity
import com.biofit.health.data.entity.CalendarEventType
import com.biofit.health.data.entity.CalendarRecurrence
import com.biofit.health.data.entity.MealPlanEntryEntity
import com.biofit.health.data.entity.RunPlanEntryEntity
import com.biofit.health.data.entity.RunSessionEntity
import com.biofit.health.data.entity.RunTrainingType
import com.biofit.health.running.RunMetricsCalculator
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.components.BiofitTextField
import com.biofit.health.ui.theme.BiofitSpacing
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ptBrLocale = Locale("pt", "BR")
private val weekDayHeaderLabels = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

@Composable
fun CalendarScreen(
    repository: BiofitRepository,
    onOpenHistorySession: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val calendarEvents by repository.observeCalendarEvents()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val deloadWeeks by repository.observeDeloadWeeks()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val completedWorkouts by repository.observeCompletedSessionsSummary()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val runSessions by repository.observeRunSessions()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val runPlans by repository.observeAllRunPlanEntries()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val mealPlans by repository.observeAllMealPlanEntries()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val routines by repository.observeActiveRoutines()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val today = remember { LocalDate.now() }
    // 0 = Mês, 1 = Semana
    var viewMode by rememberSaveable { mutableIntStateOf(0) }
    var selectedDateIso by rememberSaveable { mutableStateOf(today.toString()) }
    var visibleMonthIso by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }

    val selectedDate = remember(selectedDateIso) { LocalDate.parse(selectedDateIso) }
    val visibleMonth = remember(visibleMonthIso) { YearMonth.parse(visibleMonthIso) }

    val deloadWeekKeys = remember(deloadWeeks) { deloadWeeks.map { it.weekStartIso }.toSet() }
    val selectedWeekMonday = remember(selectedDate) { CalendarLogic.weekStartMonday(selectedDate) }
    val isSelectedWeekDeload = remember(selectedDate, deloadWeekKeys) {
        CalendarLogic.isDateInDeloadWeek(selectedDate, deloadWeekKeys)
    }

    // Indexação rápida por data ISO (YYYY-MM-DD)
    val zoneId = remember { ZoneId.systemDefault() }
    val eventsByDate = remember(calendarEvents) { calendarEvents.groupBy { it.dateIso } }
    val workoutsByDate = remember(completedWorkouts) {
        completedWorkouts.groupBy {
            Instant.ofEpochMilli(it.startedAt).atZone(zoneId).toLocalDate().toString()
        }
    }
    val runsByDate = remember(runSessions) {
        runSessions.groupBy {
            Instant.ofEpochMilli(it.startedAt).atZone(zoneId).toLocalDate().toString()
        }
    }
    val runPlansByDayOfWeek = remember(runPlans) { runPlans.groupBy { it.dayOfWeek } }
    val mealsByDayOfWeek = remember(mealPlans) { mealPlans.groupBy { it.dayOfWeek } }

    // Estado dos diálogos
    var showCreateEventDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var movingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var repeatingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var deletingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }

    // Exportação .ics via Storage Access Framework (zero permissões)
    var pendingIcsContent by remember { mutableStateOf<String?>(null) }
    val icsExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        val content = pendingIcsContent
        pendingIcsContent = null
        if (uri != null && content != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Arquivo .ics exportado com sucesso.", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Não foi possível salvar o arquivo .ics.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val startIcsExport: (String, List<CalendarEventEntity>) -> Unit = { suggestedFileName, eventsToExport ->
        if (eventsToExport.isEmpty()) {
            Toast.makeText(context, "Nenhum item planejado para exportar neste período.", Toast.LENGTH_SHORT).show()
        } else {
            pendingIcsContent = AndroidCalendarIntegration.exportToIcs(
                eventsToExport.map { it.toExternalEvent() }
            )
            icsExportLauncher.launch(suggestedFileName)
        }
    }

    val selectedDayEvents = eventsByDate[selectedDateIso].orEmpty()
    val selectedDayWorkouts = workoutsByDate[selectedDateIso].orEmpty()
    val selectedDayRuns = runsByDate[selectedDateIso].orEmpty()
    val selectedDayRunPlans = runPlansByDayOfWeek[selectedDate.dayOfWeek.value].orEmpty()
    val selectedDayMeals = mealsByDayOfWeek[selectedDate.dayOfWeek.value].orEmpty()

    val monthTitleFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", ptBrLocale) }
    val shortDateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM", ptBrLocale) }
    val fullDayFormatter = remember { DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", ptBrLocale) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm),
        contentPadding = PaddingValues(top = BiofitSpacing.xs, bottom = BiofitSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm),
    ) {
        // 1. Alternância Mês / Semana
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                BiofitTabPill(
                    label = "Mês",
                    selected = viewMode == 0,
                    onClick = { viewMode = 0 },
                    modifier = Modifier.weight(1f),
                )
                BiofitTabPill(
                    label = "Semana",
                    selected = viewMode == 1,
                    onClick = { viewMode = 1 },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 2. Cartão de navegação do período + grade Mês ou faixa Semana
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                val periodLabel = if (viewMode == 0) {
                    visibleMonth.atDay(1).format(monthTitleFormatter)
                        .replaceFirstChar { it.titlecase(ptBrLocale) }
                } else {
                    val weekEnd = selectedWeekMonday.plusDays(6)
                    "${selectedWeekMonday.format(shortDateFormatter)} – ${weekEnd.format(shortDateFormatter)}"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = {
                            if (viewMode == 0) {
                                val prev = visibleMonth.minusMonths(1)
                                visibleMonthIso = prev.toString()
                                selectedDateIso = prev.atDay(1).toString()
                            } else {
                                val prevWeek = selectedDate.minusWeeks(1)
                                selectedDateIso = prevWeek.toString()
                                visibleMonthIso = YearMonth.from(prevWeek).toString()
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_chevron_left),
                            contentDescription = "Período anterior",
                        )
                    }

                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    IconButton(
                        onClick = {
                            if (viewMode == 0) {
                                val next = visibleMonth.plusMonths(1)
                                visibleMonthIso = next.toString()
                                selectedDateIso = next.atDay(1).toString()
                            } else {
                                val nextWeek = selectedDate.plusWeeks(1)
                                selectedDateIso = nextWeek.toString()
                                visibleMonthIso = YearMonth.from(nextWeek).toString()
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_chevron_right),
                            contentDescription = "Próximo período",
                        )
                    }
                }

                // Cabeçalho Seg..Dom
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekDayHeaderLabels.forEach { dayLabel ->
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                val gridDates = remember(viewMode, visibleMonth, selectedDate) {
                    if (viewMode == 0) {
                        CalendarLogic.buildMonthGridDates(visibleMonth)
                    } else {
                        CalendarLogic.buildWeekDates(selectedDate)
                    }
                }

                gridDates.chunked(7).forEach { weekRow ->
                    val rowInDeload = CalendarLogic.isDateInDeloadWeek(weekRow.first(), deloadWeekKeys)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (rowInDeload) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            )
                            .padding(vertical = 2.dp),
                    ) {
                        weekRow.forEach { date ->
                            val iso = date.toString()
                            val isCurrentMonth = viewMode == 1 || YearMonth.from(date) == visibleMonth
                            val isSelected = iso == selectedDateIso
                            val isToday = date == today
                            val hasPlanned = !eventsByDate[iso].isNullOrEmpty()
                            val hasDone = !workoutsByDate[iso].isNullOrEmpty() || !runsByDate[iso].isNullOrEmpty()

                            CalendarDayCell(
                                dayNumber = date.dayOfMonth,
                                isCurrentMonth = isCurrentMonth,
                                isSelected = isSelected,
                                isToday = isToday,
                                hasPlanned = hasPlanned,
                                hasDone = hasDone,
                                onClick = {
                                    selectedDateIso = iso
                                    visibleMonthIso = YearMonth.from(date).toString()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "Hoje",
                        onClick = {
                            selectedDateIso = today.toString()
                            visibleMonthIso = YearMonth.from(today).toString()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = if (viewMode == 0) "Exportar mês (.ics)" else "Exportar semana (.ics)",
                        onClick = {
                            val periodSet = gridDates.map { it.toString() }.toSet()
                            val periodEvents = calendarEvents.filter { it.dateIso in periodSet }
                            val fileName = if (viewMode == 0) {
                                "biofit-$visibleMonthIso.ics"
                            } else {
                                "biofit-semana-$selectedWeekMonday.ics"
                            }
                            startIcsExport(fileName, periodEvents)
                        },
                        tonal = true,
                        modifier = Modifier.weight(1.4f),
                    )
                }
            }
        }

        // 3. Cartão de Semana de Deload (periodização / recuperação)
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = if (isSelectedWeekDeload) "Semana de Deload ativa" else "Periodização da semana",
                    subtitle = if (isSelectedWeekDeload) {
                        "Semana de ${selectedWeekMonday.format(shortDateFormatter)}: volume e carga reduzidos para recuperação muscular e articular."
                    } else {
                        "Semana iniciada em ${selectedWeekMonday.format(shortDateFormatter)} • carga normal."
                    },
                    badgeText = if (isSelectedWeekDeload) "Deload" else null,
                    badgeHighlighted = isSelectedWeekDeload,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                BiofitSecondaryButton(
                    text = if (isSelectedWeekDeload) "Remover marcação de Deload" else "Marcar semana como Deload",
                    onClick = {
                        scope.launch {
                            repository.setDeloadWeek(
                                weekStartDate = selectedWeekMonday,
                                enabled = !isSelectedWeekDeload,
                            )
                        }
                    },
                    tonal = !isSelectedWeekDeload,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 4. Cabeçalho do dia selecionado + botão Novo item
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedDate.format(fullDayFormatter)
                            .replaceFirstChar { it.titlecase(ptBrLocale) },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Treinos, corridas e refeições do dia",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(BiofitSpacing.xs))
                BiofitPrimaryButton(
                    text = "Novo item",
                    onClick = { showCreateEventDialog = true },
                    leadingIconRes = R.drawable.ic_add,
                )
            }
        }

        // 5. Itens planejados no Calendário para o dia selecionado
        if (selectedDayEvents.isNotEmpty()) {
            items(selectedDayEvents, key = { "cal_${it.id}" }) { event ->
                PlannedCalendarEventCard(
                    event = event,
                    onToggleCompleted = { checked ->
                        scope.launch { repository.toggleCalendarEventCompleted(event.id, checked) }
                    },
                    onAddToExternalAgenda = {
                        val opened = AndroidCalendarIntegration.openExternalCalendarInsert(
                            context = context,
                            event = event.toExternalEvent(),
                        )
                        if (!opened) {
                            Toast.makeText(
                                context,
                                "Nenhum aplicativo de agenda encontrado neste aparelho.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onExportIcs = {
                        startIcsExport("biofit-${event.dateIso}-${event.id}.ics", listOf(event))
                    },
                    onMove = { movingEvent = event },
                    onRepeat = { repeatingEvent = event },
                    onEdit = { editingEvent = event },
                    onDelete = { deletingEvent = event },
                )
            }
        }

        // 6. Treinos concluídos neste dia
        if (selectedDayWorkouts.isNotEmpty()) {
            item {
                BiofitCard(contentPadding = BiofitSpacing.md) {
                    BiofitSectionHeader(
                        title = "Treinos concluídos",
                        badgeText = selectedDayWorkouts.size.toString(),
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    selectedDayWorkouts.forEach { session ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenHistorySession(session.id) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.routineNameSnapshot,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${session.exerciseCount} exercícios • ${session.workingSetCount} séries válidas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "Abrir",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // 7. Corridas concluídas e corridas do planner semanal neste dia
        if (selectedDayRuns.isNotEmpty() || selectedDayRunPlans.isNotEmpty()) {
            item {
                BiofitCard(contentPadding = BiofitSpacing.md) {
                    BiofitSectionHeader(
                        title = "Corridas do dia",
                        subtitle = "${selectedDayRuns.size} feita(s) • ${selectedDayRunPlans.size} no planner semanal",
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    selectedDayRuns.forEach { run ->
                        Text(
                            text = "Feita: ${RunMetricsCalculator.formatDistanceKm(run.distanceMeters)} km • " +
                                "${RunMetricsCalculator.formatDuration(run.durationSeconds)} • " +
                                RunMetricsCalculator.formatPace(run.avgPaceSecondsPerKm),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    selectedDayRunPlans.forEach { plan ->
                        val typeLabel = RunTrainingType.fromName(plan.runType).labelPt
                        val status = if (plan.isCompleted) "Concluída" else "Planejada"
                        Text(
                            text = "$status ($typeLabel): ${plan.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // 8. Resumo da Dieta planejada para o dia da semana
        if (selectedDayMeals.isNotEmpty()) {
            item {
                val totalKcal = selectedDayMeals.sumOf { it.kcalTotal }.toInt()
                val consumedCount = selectedDayMeals.count { it.isConsumed }
                BiofitCard(contentPadding = BiofitSpacing.md) {
                    BiofitSectionHeader(
                        title = "Dieta planejada",
                        subtitle = "$consumedCount de ${selectedDayMeals.size} itens marcados • ~$totalKcal kcal",
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    selectedDayMeals.take(4).forEach { meal ->
                        Text(
                            text = "• ${meal.mealSlotName}: ${meal.itemNameSnapshot} (${meal.kcalTotal.toInt()} kcal)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selectedDayMeals.size > 4) {
                        Text(
                            text = "+ ${selectedDayMeals.size - 4} item(ns) na tela Dieta",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Estado vazio se não houver nada no dia selecionado
        if (selectedDayEvents.isEmpty() &&
            selectedDayWorkouts.isEmpty() &&
            selectedDayRuns.isEmpty() &&
            selectedDayRunPlans.isEmpty() &&
            selectedDayMeals.isEmpty()
        ) {
            item {
                BiofitEmptyState(
                    title = "Dia livre no calendário",
                    description = "Crie um treino, corrida ou refeição planejada e adicione ao Google Agenda ou exporte em .ics quando quiser.",
                    iconRes = R.drawable.ic_calendar,
                    actionLabel = "Planejar item",
                    onActionClick = { showCreateEventDialog = true },
                )
            }
        }
    }

    // Diálogo Criar / Editar evento
    if (showCreateEventDialog || editingEvent != null) {
        CalendarEventEditorDialog(
            initialDate = editingEvent?.let { LocalDate.parse(it.dateIso) } ?: selectedDate,
            existing = editingEvent,
            routines = routines,
            onDismiss = {
                showCreateEventDialog = false
                editingEvent = null
            },
            onSave = { type, title, desc, date, startMin, durationMin, linkedRoutineId, recurrence ->
                scope.launch {
                    val current = editingEvent
                    if (current == null) {
                        repository.createCalendarEvent(
                            type = type,
                            title = title,
                            description = desc,
                            date = date,
                            startMinuteOfDay = startMin,
                            durationMinutes = durationMin,
                            linkedRoutineId = linkedRoutineId,
                            recurrence = recurrence,
                        )
                    } else {
                        repository.updateCalendarEvent(
                            current.copy(
                                type = type.name,
                                title = title,
                                description = desc,
                                dateIso = date.toString(),
                                startMinuteOfDay = startMin,
                                durationMinutes = durationMin,
                                linkedRoutineId = linkedRoutineId,
                                recurrenceRule = recurrence.name,
                            )
                        )
                    }
                    selectedDateIso = date.toString()
                    visibleMonthIso = YearMonth.from(date).toString()
                    showCreateEventDialog = false
                    editingEvent = null
                }
            },
        )
    }

    // Diálogo Mover evento (mantendo eventUid fixo)
    movingEvent?.let { event ->
        MoveCalendarEventDialog(
            event = event,
            onDismiss = { movingEvent = null },
            onConfirmMove = { newDate, newMinute ->
                scope.launch {
                    repository.moveCalendarEvent(event.id, newDate, newMinute)
                    selectedDateIso = newDate.toString()
                    visibleMonthIso = YearMonth.from(newDate).toString()
                    movingEvent = null
                }
            },
        )
    }

    // Diálogo Repetir evento semanalmente
    repeatingEvent?.let { event ->
        RepeatCalendarEventDialog(
            event = event,
            onDismiss = { repeatingEvent = null },
            onConfirmRepeat = { weeks ->
                scope.launch {
                    repository.repeatCalendarEventWeekly(event.id, weeks)
                    repeatingEvent = null
                    Toast.makeText(
                        context,
                        "Evento repetido para as próximas $weeks semana(s).",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    // Confirmação de exclusão
    deletingEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { deletingEvent = null },
            title = { Text("Excluir item do calendário?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Remover \"${event.title}\" de ${event.dateIso}?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Excluir",
                    onClick = {
                        scope.launch {
                            repository.deleteCalendarEvent(event.id)
                            deletingEvent = null
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(
                    text = "Cancelar",
                    onClick = { deletingEvent = null },
                )
            },
        )
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isCurrentMonth: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    hasPlanned: Boolean,
    hasDone: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        isCurrentMonth -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .padding(2.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = if (isToday && !isSelected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (hasPlanned) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.primary
                            )
                    )
                }
                if (hasDone) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun PlannedCalendarEventCard(
    event: CalendarEventEntity,
    onToggleCompleted: (Boolean) -> Unit,
    onAddToExternalAgenda: () -> Unit,
    onExportIcs: () -> Unit,
    onMove: () -> Unit,
    onRepeat: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val type = CalendarEventType.fromName(event.type)
    val recurrence = CalendarRecurrence.fromName(event.recurrenceRule)
    val timeLabel = CalendarLogic.formatMinuteOfDay(event.startMinuteOfDay)

    BiofitCard(contentPadding = BiofitSpacing.md) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = event.isCompleted,
                onCheckedChange = onToggleCompleted,
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary,
                    checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
            Spacer(modifier = Modifier.width(BiofitSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = type.labelPt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = if (event.startMinuteOfDay != null) {
                                "$timeLabel (${event.durationMinutes} min)"
                            } else {
                                timeLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (recurrence == CalendarRecurrence.WEEKLY) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "Semanal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (event.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                )

                if (event.description.isNotBlank()) {
                    Text(
                        text = event.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        // Integração externa isolada: Google Agenda (ACTION_INSERT) + Exportação .ics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
        ) {
            BiofitSecondaryButton(
                text = "Adicionar à agenda",
                onClick = onAddToExternalAgenda,
                tonal = true,
                leadingIconRes = R.drawable.ic_calendar,
                modifier = Modifier.weight(1.4f),
            )
            BiofitSecondaryButton(
                text = ".ics",
                onClick = onExportIcs,
                modifier = Modifier.weight(0.6f),
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Ações: Mover, Repetir, Editar, Excluir
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.End,
        ) {
            BiofitTextButton(text = "Mover", onClick = onMove)
            BiofitTextButton(text = "Repetir", onClick = onRepeat)
            BiofitTextButton(text = "Editar", onClick = onEdit)
            BiofitTextButton(
                text = "Excluir",
                onClick = onDelete,
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun CalendarEventEditorDialog(
    initialDate: LocalDate,
    existing: CalendarEventEntity?,
    routines: List<RoutineSummary>,
    onDismiss: () -> Unit,
    onSave: (CalendarEventType, String, String, LocalDate, Int?, Int, Long?, CalendarRecurrence) -> Unit,
) {
    var selectedType by remember {
        mutableStateOf(CalendarEventType.fromName(existing?.type))
    }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var dateText by remember { mutableStateOf(initialDate.toString()) }
    var timeText by remember {
        mutableStateOf(
            existing?.startMinuteOfDay?.let { CalendarLogic.formatMinuteOfDay(it) }.orEmpty()
        )
    }
    var durationText by remember {
        mutableStateOf((existing?.durationMinutes ?: 60).toString())
    }
    var selectedRoutineId by remember { mutableStateOf(existing?.linkedRoutineId) }
    var recurrence by remember {
        mutableStateOf(CalendarRecurrence.fromName(existing?.recurrenceRule))
    }

    val parsedDate = remember(dateText) {
        runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Novo item no calendário" else "Editar item",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                Text(
                    text = "Tipo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CalendarEventType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                // Atalho opcional de rotina quando o tipo é Treino
                if (selectedType == CalendarEventType.WORKOUT && routines.isNotEmpty()) {
                    Text(
                        text = "Vincular rotina (opcional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        routines.forEach { routine ->
                            FilterChip(
                                selected = selectedRoutineId == routine.id,
                                onClick = {
                                    if (selectedRoutineId == routine.id) {
                                        selectedRoutineId = null
                                    } else {
                                        selectedRoutineId = routine.id
                                        if (title.isBlank()) title = routine.name
                                    }
                                },
                                label = { Text(routine.name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }
                }

                BiofitTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Título",
                    placeholder = "Ex.: Treino A, Rodagem 5 km...",
                )

                BiofitTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = "Data (AAAA-MM-DD)",
                    placeholder = initialDate.toString(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = "Hora (opcional)",
                        placeholder = "07:30",
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTextField(
                        value = durationText,
                        onValueChange = { input -> durationText = input.filter { it.isDigit() } },
                        label = "Duração (min)",
                        placeholder = "60",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CalendarRecurrence.entries.forEach { rec ->
                        FilterChip(
                            selected = recurrence == rec,
                            onClick = { recurrence = rec },
                            label = { Text(rec.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                BiofitTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Descrição (opcional)",
                    placeholder = "Observações para o treino ou agenda...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Salvar",
                enabled = parsedDate != null,
                onClick = {
                    val date = parsedDate ?: return@BiofitPrimaryButton
                    val startMin = CalendarLogic.parseTimeToMinuteOfDay(timeText)
                    val durMin = durationText.trim().toIntOrNull()?.coerceIn(5, 720) ?: 60
                    onSave(
                        selectedType,
                        title,
                        description,
                        date,
                        startMin,
                        durMin,
                        selectedRoutineId,
                        recurrence,
                    )
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
private fun MoveCalendarEventDialog(
    event: CalendarEventEntity,
    onDismiss: () -> Unit,
    onConfirmMove: (LocalDate, Int?) -> Unit,
) {
    val currentDate = remember(event.dateIso) { LocalDate.parse(event.dateIso) }
    var targetDate by remember { mutableStateOf(currentDate) }
    var timeText by remember {
        mutableStateOf(event.startMinuteOfDay?.let { CalendarLogic.formatMinuteOfDay(it) }.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mover item", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm)) {
                Text(
                    text = "Escolha a nova data para \"${event.title}\". O ID fixo do evento é mantido.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "-1 dia",
                        onClick = { targetDate = targetDate.minusDays(1) },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = "+1 dia",
                        onClick = { targetDate = targetDate.plusDays(1) },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = "+1 sem",
                        onClick = { targetDate = targetDate.plusWeeks(1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = "Nova data: $targetDate",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                BiofitTextField(
                    value = timeText,
                    onValueChange = { timeText = it },
                    label = "Horário (HH:MM ou vazio = dia todo)",
                    placeholder = "07:30",
                )
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Mover",
                onClick = {
                    onConfirmMove(targetDate, CalendarLogic.parseTimeToMinuteOfDay(timeText))
                },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}

@Composable
private fun RepeatCalendarEventDialog(
    event: CalendarEventEntity,
    onDismiss: () -> Unit,
    onConfirmRepeat: (Int) -> Unit,
) {
    var selectedWeeks by remember { mutableIntStateOf(4) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repetir semanalmente", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BiofitSpacing.sm)) {
                Text(
                    text = "Criar cópias de \"${event.title}\" no mesmo dia da semana nas próximas semanas:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs)) {
                    listOf(1, 2, 4, 8).forEach { weeks ->
                        FilterChip(
                            selected = selectedWeeks == weeks,
                            onClick = { selectedWeeks = weeks },
                            label = { Text("$weeks sem") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            BiofitPrimaryButton(
                text = "Repetir",
                onClick = { onConfirmRepeat(selectedWeeks) },
            )
        },
        dismissButton = {
            BiofitTextButton(text = "Cancelar", onClick = onDismiss)
        },
    )
}
