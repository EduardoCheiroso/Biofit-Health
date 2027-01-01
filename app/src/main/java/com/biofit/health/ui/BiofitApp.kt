package com.biofit.health.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.R
import com.biofit.health.data.AppSettingsState
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.entity.AppThemeMode
import com.biofit.health.timer.WorkoutTimerService
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.navigation.AppDestination
import com.biofit.health.ui.screens.BodyMeasurementsScreen
import com.biofit.health.ui.screens.CalendarScreen
import com.biofit.health.ui.screens.DashboardScreen
import com.biofit.health.ui.screens.DietScreen
import com.biofit.health.ui.screens.EvolutionScreen
import com.biofit.health.ui.screens.HelpScreen
import com.biofit.health.ui.screens.RecordsScreen
import com.biofit.health.ui.screens.RunningScreen
import com.biofit.health.ui.screens.SettingsScreen
import com.biofit.health.ui.screens.TimerScreen
import com.biofit.health.ui.screens.WorkoutHistoryEditorScreen
import com.biofit.health.ui.screens.WorkoutHistoryScreen
import com.biofit.health.ui.screens.WorkoutHubScreen
import com.biofit.health.ui.screens.YearReviewScreen
import com.biofit.health.ui.theme.BiofitSpacing
import com.biofit.health.ui.theme.BiofitThemePalette
import kotlinx.coroutines.launch

@Composable
fun BiofitApp(
    repository: BiofitRepository,
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    themePalette: BiofitThemePalette = BiofitThemePalette.DEFAULT,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSeeding by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        repository.ensureSeeded(context)
        isSeeding = false
    }

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.EVOLUCAO) }
    var editingHistorySessionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showingYearReview by rememberSaveable { mutableStateOf(false) }
    var autoResumedOnce by rememberSaveable { mutableStateOf(false) }
    val activeSession by repository.observeActiveSession()
        .collectAsStateWithLifecycle(initialValue = null)
    val timerSoundEnabled by repository.observeTimerSoundEnabled()
        .collectAsStateWithLifecycle(initialValue = true)
    val timerVibrationEnabled by repository.observeTimerVibrationEnabled()
        .collectAsStateWithLifecycle(initialValue = true)
    val appSettings by repository.observeAppSettings()
        .collectAsStateWithLifecycle(initialValue = AppSettingsState())

    val visiblePrimaryDestinations = remember(
        appSettings.moduleDietEnabled,
        appSettings.moduleRunningEnabled,
        appSettings.moduleCalendarEnabled,
    ) {
        AppDestination.primaryDestinations.filter { dest ->
            when (dest) {
                AppDestination.DIETA -> appSettings.moduleDietEnabled
                AppDestination.CORRIDA -> appSettings.moduleRunningEnabled
                AppDestination.CALENDARIO -> appSettings.moduleCalendarEnabled
                else -> true
            }
        }
    }

    LaunchedEffect(visiblePrimaryDestinations, currentDestination) {
        if (!currentDestination.isSecondary && currentDestination !in visiblePrimaryDestinations) {
            currentDestination = AppDestination.PAINEL
        }
    }

    LaunchedEffect(timerSoundEnabled, timerVibrationEnabled) {
        WorkoutTimerService.updateFeedbackPreferences(
            soundEnabled = timerSoundEnabled,
            vibrationEnabled = timerVibrationEnabled,
        )
    }

    LaunchedEffect(activeSession?.id) {
        if (activeSession != null && !autoResumedOnce) {
            autoResumedOnce = true
            currentDestination = AppDestination.TREINO_HOJE
        }
    }

    val onChangeThemeMode: (AppThemeMode) -> Unit = { next ->
        scope.launch { repository.setThemeMode(next) }
    }

    val configuration = LocalConfiguration.current
    val usePermanentDrawer = configuration.screenWidthDp >= 600 ||
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (usePermanentDrawer) {
        PermanentNavigationDrawer(
            drawerContent = {
                PermanentDrawerSheet(
                    modifier = Modifier.width(272.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface,
                    drawerContentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    DrawerMenuContent(
                        currentDestination = currentDestination,
                        primaryDestinations = visiblePrimaryDestinations,
                        themeMode = themeMode,
                        onSelectThemeMode = onChangeThemeMode,
                        onSelectDestination = {
                            editingHistorySessionId = null
                            showingYearReview = false
                            currentDestination = it
                        },
                    )
                }
            },
        ) {
            BiofitMainContent(
                currentDestination = currentDestination,
                editingHistorySessionId = editingHistorySessionId,
                showingYearReview = showingYearReview,
                repository = repository,
                isSeeding = isSeeding,
                hasActiveWorkout = activeSession != null,
                themeMode = themeMode,
                themePalette = themePalette,
                onCycleThemeMode = { onChangeThemeMode(themeMode.next()) },
                showMenuButton = false,
                onOpenMenu = {},
                onNavigateTo = {
                    editingHistorySessionId = null
                    showingYearReview = false
                    currentDestination = it
                },
                onOpenHistorySession = { editingHistorySessionId = it },
                onCloseHistorySession = { editingHistorySessionId = null },
                onOpenYearReview = { showingYearReview = true },
                onCloseYearReview = { showingYearReview = false },
            )
        }
    } else {
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(288.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface,
                    drawerContentColor = MaterialTheme.colorScheme.onSurface,
                    drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                ) {
                    DrawerMenuContent(
                        currentDestination = currentDestination,
                        primaryDestinations = visiblePrimaryDestinations,
                        themeMode = themeMode,
                        onSelectThemeMode = onChangeThemeMode,
                        onSelectDestination = { destination ->
                            editingHistorySessionId = null
                            showingYearReview = false
                            currentDestination = destination
                            scope.launch { drawerState.close() }
                        },
                    )
                }
            },
        ) {
            BiofitMainContent(
                currentDestination = currentDestination,
                editingHistorySessionId = editingHistorySessionId,
                showingYearReview = showingYearReview,
                repository = repository,
                isSeeding = isSeeding,
                hasActiveWorkout = activeSession != null,
                themeMode = themeMode,
                themePalette = themePalette,
                onCycleThemeMode = { onChangeThemeMode(themeMode.next()) },
                showMenuButton = true,
                onOpenMenu = { scope.launch { drawerState.open() } },
                onNavigateTo = {
                    editingHistorySessionId = null
                    showingYearReview = false
                    currentDestination = it
                },
                onOpenHistorySession = { editingHistorySessionId = it },
                onCloseHistorySession = { editingHistorySessionId = null },
                onOpenYearReview = { showingYearReview = true },
                onCloseYearReview = { showingYearReview = false },
            )
        }
    }
}

@Composable
private fun DrawerMenuContent(
    currentDestination: AppDestination,
    primaryDestinations: List<AppDestination>,
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectDestination: (AppDestination) -> Unit,
) {
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
    )

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(vertical = BiofitSpacing.md),
    ) {
        Column(modifier = Modifier.padding(horizontal = BiofitSpacing.md)) {
            Text(
                text = "Biofit-Health",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Text(
                text = "Treino, dieta e corrida",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.md))

        primaryDestinations.forEach { destination ->
            NavigationDrawerItem(
                label = {
                    Text(
                        text = destination.title,
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                selected = currentDestination == destination,
                onClick = { onSelectDestination(destination) },
                icon = {
                    Icon(
                        painter = painterResource(id = destination.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = itemColors,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = BiofitSpacing.md, vertical = BiofitSpacing.sm),
            color = MaterialTheme.colorScheme.outline,
        )

        // Seletor rápido de tema (Sistema / Claro / Escuro)
        Column(modifier = Modifier.padding(horizontal = BiofitSpacing.sm)) {
            Text(
                text = "Aparência",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = BiofitSpacing.xs),
            )
            Spacer(modifier = Modifier.height(BiofitSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                AppThemeMode.entries.forEach { mode ->
                    BiofitTabPill(
                        label = mode.labelPt,
                        selected = themeMode == mode,
                        onClick = { onSelectThemeMode(mode) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(BiofitSpacing.sm))

        NavigationDrawerItem(
            label = {
                Text(
                    text = AppDestination.CONFIGURACOES.title,
                    style = MaterialTheme.typography.labelLarge,
                )
            },
            selected = currentDestination == AppDestination.CONFIGURACOES,
            onClick = { onSelectDestination(AppDestination.CONFIGURACOES) },
            icon = {
                Icon(
                    painter = painterResource(id = AppDestination.CONFIGURACOES.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            },
            shape = RoundedCornerShape(16.dp),
            colors = itemColors,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        Spacer(modifier = Modifier.height(BiofitSpacing.xs))

        NavigationDrawerItem(
            label = {
                Text(
                    text = AppDestination.AJUDA.title,
                    style = MaterialTheme.typography.labelLarge,
                )
            },
            selected = currentDestination == AppDestination.AJUDA,
            onClick = { onSelectDestination(AppDestination.AJUDA) },
            icon = {
                Icon(
                    painter = painterResource(id = AppDestination.AJUDA.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            },
            shape = RoundedCornerShape(16.dp),
            colors = itemColors,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BiofitMainContent(
    currentDestination: AppDestination,
    editingHistorySessionId: Long?,
    showingYearReview: Boolean,
    repository: BiofitRepository,
    isSeeding: Boolean,
    hasActiveWorkout: Boolean,
    themeMode: AppThemeMode,
    themePalette: BiofitThemePalette,
    onCycleThemeMode: () -> Unit,
    showMenuButton: Boolean,
    onOpenMenu: () -> Unit,
    onNavigateTo: (AppDestination) -> Unit,
    onOpenHistorySession: (Long) -> Unit,
    onCloseHistorySession: () -> Unit,
    onOpenYearReview: () -> Unit,
    onCloseYearReview: () -> Unit,
) {
    val themeIconRes = when (themeMode) {
        AppThemeMode.SYSTEM -> R.drawable.ic_theme_auto
        AppThemeMode.LIGHT -> R.drawable.ic_theme_light
        AppThemeMode.DARK -> R.drawable.ic_theme_dark
    }
    var yearReviewSelectedYear by rememberSaveable(showingYearReview) {
        mutableIntStateOf(java.time.LocalDate.now().year)
    }
    val yearReviewPresentation = remember(yearReviewSelectedYear) {
        com.biofit.health.data.YearReviewCalculator.resolvePresentation(yearReviewSelectedYear)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            editingHistorySessionId != null -> "Editar treino"
                            showingYearReview -> yearReviewPresentation.title
                            else -> currentDestination.title
                        },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    if (editingHistorySessionId != null) {
                        IconButton(
                            onClick = onCloseHistorySession,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_arrow_back),
                                contentDescription = "Voltar",
                            )
                        }
                    } else if (showingYearReview) {
                        IconButton(
                            onClick = onCloseYearReview,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_arrow_back),
                                contentDescription = "Voltar",
                            )
                        }
                    } else if (showMenuButton) {
                        IconButton(
                            onClick = onOpenMenu,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_menu),
                                contentDescription = "Abrir menu lateral",
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onCycleThemeMode,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = themeIconRes),
                            contentDescription = "Alternar tema (atual: ${themeMode.labelPt})",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when {
            editingHistorySessionId != null -> {
                WorkoutHistoryEditorScreen(
                    sessionId = editingHistorySessionId,
                    repository = repository,
                    onBack = onCloseHistorySession,
                    modifier = contentModifier,
                )
            }
            showingYearReview -> {
                YearReviewScreen(
                    repository = repository,
                    onClose = onCloseYearReview,
                    onSelectedYearChange = { yearReviewSelectedYear = it },
                    modifier = contentModifier,
                )
            }
            else -> {
                when (currentDestination) {
                    AppDestination.PAINEL -> DashboardScreen(
                        repository = repository,
                        hasActiveWorkout = hasActiveWorkout,
                        onNavigateToWorkout = { onNavigateTo(AppDestination.TREINO_HOJE) },
                        onOpenSessionHistory = onOpenHistorySession,
                        onOpenFullHistory = { onNavigateTo(AppDestination.HISTORICO) },
                        modifier = contentModifier,
                    )
                    AppDestination.EVOLUCAO -> EvolutionScreen(
                        repository = repository,
                        onStartWorkout = { onNavigateTo(AppDestination.TREINO_HOJE) },
                        onOpenBodyMeasurements = { onNavigateTo(AppDestination.MEDIDAS) },
                        onOpenFullHistory = { onNavigateTo(AppDestination.HISTORICO) },
                        onOpenYearReview = onOpenYearReview,
                        modifier = contentModifier,
                    )
                    AppDestination.TREINO_HOJE -> WorkoutHubScreen(
                        repository = repository,
                        isSeeding = isSeeding,
                        onOpenTimer = { onNavigateTo(AppDestination.CRONOMETRO) },
                        modifier = contentModifier,
                    )
                    AppDestination.RECORDES -> RecordsScreen(
                        repository = repository,
                        onOpenSession = onOpenHistorySession,
                        modifier = contentModifier,
                    )
                    AppDestination.MEDIDAS -> BodyMeasurementsScreen(
                        repository = repository,
                        modifier = contentModifier,
                    )
                    AppDestination.HISTORICO -> WorkoutHistoryScreen(
                        repository = repository,
                        onOpenSession = onOpenHistorySession,
                        onOpenYearReview = onOpenYearReview,
                        onStartWorkout = { onNavigateTo(AppDestination.TREINO_HOJE) },
                        modifier = contentModifier,
                    )
                    AppDestination.CRONOMETRO -> TimerScreen(
                        repository = repository,
                        hasActiveWorkout = hasActiveWorkout,
                        onBackToWorkout = { onNavigateTo(AppDestination.TREINO_HOJE) },
                        modifier = contentModifier,
                    )
                    AppDestination.DIETA -> DietScreen(
                        repository = repository,
                        isSeeding = isSeeding,
                        modifier = contentModifier,
                    )
                    AppDestination.CORRIDA -> RunningScreen(
                        repository = repository,
                        modifier = contentModifier,
                    )
                    AppDestination.CALENDARIO -> CalendarScreen(
                        repository = repository,
                        onOpenHistorySession = onOpenHistorySession,
                        modifier = contentModifier,
                    )
                    AppDestination.CONFIGURACOES -> SettingsScreen(
                        repository = repository,
                        themeMode = themeMode,
                        themePalette = themePalette,
                        onSelectThemeMode = { _ -> },
                        modifier = contentModifier,
                    )
                    AppDestination.AJUDA -> HelpScreen(modifier = contentModifier)
                }
            }
        }
    }
}
