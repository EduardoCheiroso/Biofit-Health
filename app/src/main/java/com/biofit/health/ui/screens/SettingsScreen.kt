package com.biofit.health.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.BuildConfig
import com.biofit.health.R
import com.biofit.health.backup.BiofitBackupSerializer
import com.biofit.health.backup.HevyImportSummary
import com.biofit.health.backup.ImportFileFormat
import com.biofit.health.backup.WeeklyBackupWorker
import com.biofit.health.data.AppSettingsState
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.entity.AppThemeMode
import com.biofit.health.data.entity.WeightUnit
import com.biofit.health.ui.components.BiofitCard
import com.biofit.health.ui.components.BiofitPrimaryButton
import com.biofit.health.ui.components.BiofitSecondaryButton
import com.biofit.health.ui.components.BiofitSectionHeader
import com.biofit.health.ui.components.BiofitTabPill
import com.biofit.health.ui.components.BiofitTextButton
import com.biofit.health.ui.theme.BiofitSpacing
import com.biofit.health.ui.theme.BiofitThemePalette
import com.biofit.health.ui.theme.LocalBiofitExtendedColors
import com.biofit.health.update.UpdateChecker
import com.biofit.health.update.UpdateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    repository: BiofitRepository,
    themeMode: AppThemeMode,
    themePalette: BiofitThemePalette = BiofitThemePalette.DEFAULT,
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by repository.observeAppSettings()
        .collectAsStateWithLifecycle(initialValue = AppSettingsState())
    val weightUnit by repository.observeWeightUnit()
        .collectAsStateWithLifecycle(initialValue = WeightUnit.KG)

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateFeedback by remember { mutableStateOf<String?>(null) }
    var updateFeedbackIsError by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<UpdateResult.UpdateAvailable?>(null) }

    val dateTimeFmt = remember {
        SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isIgnoringBatteryOpt by remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                isIgnoringBatteryOpt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 1. SAF: Exportar backup completo (.json)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            try {
                val json = withContext(Dispatchers.IO) { repository.exportFullBackupJson() }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
                statusMessage = "Backup completo exportado com sucesso."
            } catch (e: Exception) {
                statusMessage = "Erro ao exportar backup: ${e.message ?: "tente novamente"}."
            } finally {
                isBusy = false
            }
        }
    }

    // 2. SAF: Fluxo unificado Restaurar / Importar (detecta Backup JSON, CSV Biofit-Health ou CSV Hevy)
    val restoreOrImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (raw.isNullOrBlank()) {
                    statusMessage = "Arquivo vazio ou ilegível. Nenhum dado foi alterado."
                } else {
                    when (repository.detectImportFormat(raw)) {
                        ImportFileFormat.BIOFIT_BACKUP_JSON -> {
                            // Valida integridade antes de abrir o diálogo de confirmação
                            withContext(Dispatchers.Default) {
                                BiofitBackupSerializer.fromJsonString(raw)
                            }
                            pendingRestoreJson = raw
                        }
                        ImportFileFormat.BIOFIT_CSV -> {
                            val summary = withContext(Dispatchers.IO) {
                                repository.ensureSeeded(context)
                                repository.importBiofitCsv(raw)
                            }
                            statusMessage = formatCsvImportMessage("CSV do Biofit-Health", summary)
                        }
                        ImportFileFormat.HEVY_CSV -> {
                            val summary = withContext(Dispatchers.IO) {
                                repository.ensureSeeded(context)
                                repository.importHevyCsv(raw)
                            }
                            statusMessage = formatCsvImportMessage("Hevy", summary)
                        }
                        ImportFileFormat.UNKNOWN -> {
                            statusMessage = "Formato de arquivo não reconhecido (dados preservados). " +
                                "Formatos aceitos: Backup completo (.json), CSV do Biofit-Health (.csv) ou CSV do Hevy (.csv)."
                        }
                    }
                }
            } catch (e: Exception) {
                statusMessage = "Importação cancelada (dados preservados): ${e.message ?: "arquivo inválido"}."
            } finally {
                isBusy = false
            }
        }
    }

    // 3. SAF: Escolher pasta persistente para backup automático semanal
    val pickBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            } catch (_: SecurityException) {
                // Alguns provedores não suportam permissão persistente; segue com aviso se falhar depois
            }
            repository.setAutoBackupFolderUri(treeUri.toString())
            WeeklyBackupWorker.scheduleWeekly(context)
            statusMessage = "Pasta configurada! Backup semanal ativado (mantém as 4 últimas cópias)."
        }
    }

    // 4. SAF: Exportar histórico de treinos em CSV
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            try {
                val csv = withContext(Dispatchers.IO) { repository.exportWorkoutsToCsv() }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }
                statusMessage = "Histórico de treinos exportado em CSV com sucesso."
            } catch (e: Exception) {
                statusMessage = "Erro ao exportar CSV: ${e.message ?: "tente novamente"}."
            } finally {
                isBusy = false
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = BiofitSpacing.sm),
        contentPadding = PaddingValues(top = BiofitSpacing.xs, bottom = BiofitSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.md),
    ) {
        if (!statusMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(BiofitSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        BiofitTextButton(
                            text = "Fechar",
                            onClick = { statusMessage = null },
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        // 1. Backup, Restauração e Importação (unificado) + Backup Automático Semanal
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Backup, Restauração e Importação",
                    subtitle = "Salve seus dados offline em backup completo (.json), exporte treinos em planilha (.csv) ou importe arquivos automaticamente",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                BiofitPrimaryButton(
                    text = "Restaurar / Importar",
                    enabled = !isBusy,
                    onClick = {
                        restoreOrImportLauncher.launch(
                            arrayOf(
                                "application/json",
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "*/*",
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Aceita backup completo (.json), CSV do Biofit-Health e importação de treinos do Hevy (.csv). O formato é detectado automaticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = BiofitSpacing.sm, vertical = BiofitSpacing.xs),
                    )
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = "Fazer backup",
                        enabled = !isBusy,
                        tonal = true,
                        onClick = {
                            exportBackupLauncher.launch("biofit-backup-${LocalDate.now()}.json")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitSecondaryButton(
                        text = "Exportar CSV",
                        enabled = !isBusy,
                        onClick = {
                            exportCsvLauncher.launch("biofit-treinos-${LocalDate.now()}.csv")
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = BiofitSpacing.sm),
                    color = MaterialTheme.colorScheme.outline,
                )

                Text(
                    text = "Backup automático semanal (4 últimas cópias)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))

                val lastBackupLabel = settings.lastAutoBackupAt?.let {
                    "Último backup automático: ${dateTimeFmt.format(Date(it))}"
                } ?: "Nenhum backup automático realizado ainda."

                Text(
                    text = if (settings.autoBackupFolderUri != null) {
                        "Pasta configurada • $lastBackupLabel"
                    } else {
                        "Escolha uma pasta no aparelho para salvar cópias semanais automaticamente."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!settings.lastAutoBackupError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Aviso de falha: ${settings.lastAutoBackupError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(BiofitSpacing.xs),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitSecondaryButton(
                        text = if (settings.autoBackupFolderUri == null) "Escolher pasta" else "Trocar pasta",
                        enabled = !isBusy,
                        onClick = { pickBackupFolderLauncher.launch(null) },
                        modifier = Modifier.weight(1f),
                    )
                    if (settings.autoBackupFolderUri != null) {
                        BiofitSecondaryButton(
                            text = "Rodar agora",
                            enabled = !isBusy,
                            tonal = true,
                            onClick = {
                                val folder = settings.autoBackupFolderUri ?: return@BiofitSecondaryButton
                                scope.launch {
                                    isBusy = true
                                    val res = withContext(Dispatchers.IO) {
                                        WeeklyBackupWorker.runBackupIntoFolder(
                                            context = context,
                                            repository = repository,
                                            folderUri = Uri.parse(folder),
                                            notifyOnFailure = false,
                                        )
                                    }
                                    statusMessage = if (res is androidx.work.ListenableWorker.Result.Success) {
                                        "Backup semanal salvo na pasta escolhida (mantendo as 4 últimas cópias)."
                                    } else {
                                        "Falha ao salvar backup na pasta escolhida. Tente selecionar a pasta novamente."
                                    }
                                    isBusy = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (settings.autoBackupFolderUri != null) {
                    BiofitTextButton(
                        text = "Desativar backup automático",
                        onClick = {
                            scope.launch {
                                WeeklyBackupWorker.cancelWeekly(context)
                                repository.setAutoBackupFolderUri(null)
                                statusMessage = "Backup automático semanal desativado."
                            }
                        },
                        contentColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // 2. Módulos opcionais no menu lateral
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Módulos no menu",
                    subtitle = "Oculte abas que não usa (nenhum dado é apagado)",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                SettingsToggleRow(
                    title = "Dieta",
                    subtitle = "Tabela TACO, receitas e planner de refeições",
                    checked = settings.moduleDietEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { repository.setModuleDietEnabled(enabled) }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Corrida e passos",
                    subtitle = "GPS offline, passos do dia e planner de corridas",
                    checked = settings.moduleRunningEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { repository.setModuleRunningEnabled(enabled) }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Calendário",
                    subtitle = "Visão de mês/semana, deload, agenda e .ics",
                    checked = settings.moduleCalendarEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { repository.setModuleCalendarEnabled(enabled) }
                    },
                )
            }
        }

        // 4. Cartões do Painel
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Cartões do Painel",
                    subtitle = "Escolha o que exibir na tela Painel",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                SettingsToggleRow(
                    title = "Sequência de semanas",
                    subtitle = "Contador de semanas seguidas treinando",
                    checked = settings.dashboardShowStreak,
                    onCheckedChange = { show ->
                        scope.launch { repository.setDashboardShowStreak(show) }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Treinos da semana",
                    subtitle = "Resumo dos dias treinados na semana atual",
                    checked = settings.dashboardShowWeeklyWorkouts,
                    onCheckedChange = { show ->
                        scope.launch { repository.setDashboardShowWeeklyWorkouts(show) }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Histórico recente",
                    subtitle = "Lista de treinos concluídos para consulta rápida",
                    checked = settings.dashboardShowRecentHistory,
                    onCheckedChange = { show ->
                        scope.launch { repository.setDashboardShowRecentHistory(show) }
                    },
                )
            }
        }

        // 5. Unidades, Tema e Tela Acesa durante o treino
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Treino, Unidades e Aparência",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                Text(
                    text = "Unidade de carga (armazenado sempre em kg)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    BiofitTabPill(
                        label = "Quilos (kg)",
                        selected = weightUnit == WeightUnit.KG,
                        onClick = { scope.launch { repository.setWeightUnit(WeightUnit.KG) } },
                        modifier = Modifier.weight(1f),
                    )
                    BiofitTabPill(
                        label = "Libras (lb)",
                        selected = weightUnit == WeightUnit.LB,
                        onClick = { scope.launch { repository.setWeightUnit(WeightUnit.LB) } },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                Text(
                    text = "Tema do aplicativo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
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
                            onClick = {
                                scope.launch { repository.setThemeMode(mode) }
                                onSelectThemeMode(mode)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                Text(
                    text = "Paleta de cores",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                ThemePaletteSelector(
                    selectedPalette = themePalette,
                    onSelectPalette = { palette ->
                        scope.launch { repository.setThemePalette(palette) }
                    },
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = BiofitSpacing.sm),
                    color = MaterialTheme.colorScheme.outline,
                )

                SettingsToggleRow(
                    title = "Manter tela acesa durante o treino",
                    subtitle = "Evita que a tela apague enquanto você anota séries em Treino de hoje",
                    checked = settings.keepScreenOnDuringWorkout,
                    onCheckedChange = { keepOn ->
                        scope.launch { repository.setKeepScreenOnDuringWorkout(keepOn) }
                    },
                )
            }
        }

        // 6. Bateria e segundo plano (Cronômetro + GPS com tela apagada)
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Bateria e segundo plano",
                    subtitle = "Cronômetro e GPS rodam em serviço em primeiro plano com notificação",
                    badgeText = if (isIgnoringBatteryOpt) "Liberado" else "Atenção",
                    badgeHighlighted = !isIgnoringBatteryOpt,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                Text(
                    text = if (isIgnoringBatteryOpt) {
                        "O Biofit-Health já está liberado da economia de bateria. Cronômetro e GPS têm máxima estabilidade com a tela apagada."
                    } else {
                        "Alguns celulares encerram o cronômetro ou o GPS após alguns minutos com a tela apagada. Para evitar isso, toque abaixo e selecione: Bateria → Sem restrições."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.sm))
                BiofitSecondaryButton(
                    text = "Abrir configurações de bateria do app",
                    tonal = !isIgnoringBatteryOpt,
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "Abra Configurações → Apps → Biofit-Health → Bateria.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 7. Atualizações e Versão (verificação estritamente manual)
        item {
            BiofitCard(contentPadding = BiofitSpacing.md) {
                BiofitSectionHeader(
                    title = "Atualizações e Versão",
                    subtitle = "Versão instalada: v${BuildConfig.VERSION_NAME}",
                )
                Spacer(modifier = Modifier.height(BiofitSpacing.xs))

                if (BuildConfig.ENABLE_GITHUB_UPDATE_CHECK) {
                    Text(
                        text = "O Biofit-Health é offline-first e nunca acessa a internet sozinho. Toque abaixo apenas quando quiser consultar se há uma versão mais nova no GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(BiofitSpacing.sm))

                    BiofitSecondaryButton(
                        text = if (isCheckingUpdate) "Verificando..." else "Verificar atualizações",
                        enabled = !isCheckingUpdate,
                        tonal = true,
                        onClick = {
                            scope.launch {
                                isCheckingUpdate = true
                                updateFeedback = null
                                updateFeedbackIsError = false
                                when (val result = UpdateChecker.checkForUpdates()) {
                                    is UpdateResult.UpdateAvailable -> {
                                        availableUpdate = result
                                        updateFeedback = "Nova versão disponível: v${result.latestVersion}."
                                        updateFeedbackIsError = false
                                    }
                                    is UpdateResult.UpToDate -> {
                                        updateFeedback = "Você já está usando a versão mais recente (v${result.latestVersion})."
                                        updateFeedbackIsError = false
                                    }
                                    is UpdateResult.Error -> {
                                        updateFeedback = result.message
                                        updateFeedbackIsError = true
                                    }
                                }
                                isCheckingUpdate = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (isCheckingUpdate) {
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Consultando GitHub Releases...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!updateFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(BiofitSpacing.xs))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (updateFeedbackIsError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = updateFeedback.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (updateFeedbackIsError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(
                                    horizontal = BiofitSpacing.sm,
                                    vertical = BiofitSpacing.xs,
                                ),
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Verificação via GitHub desativada nesta compilação. As atualizações são gerenciadas pela loja de aplicativos (ex.: F-Droid).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // Diálogo de nova atualização disponível
    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = {
                Text(
                    text = "Nova atualização disponível",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
                ) {
                    Text(
                        text = "Instalada: v${update.currentVersion}  →  Disponível: v${update.latestVersion}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = update.releaseNotes.ifBlank {
                            "Sem notas adicionais para esta versão."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Baixar atualização",
                    onClick = {
                        availableUpdate = null
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "Não foi possível abrir o navegador para ${update.releaseUrl}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(
                    text = "Depois",
                    onClick = { availableUpdate = null },
                )
            },
        )
    }

    // Diálogo de confirmação antes de restaurar backup
    pendingRestoreJson?.let { rawJson ->
        AlertDialog(
            onDismissRequest = { pendingRestoreJson = null },
            title = { Text("Restaurar backup completo?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Os dados atuais de treinos, rotinas, dieta, corridas, calendário, dor/descanso e preferências serão substituídos pelo arquivo selecionado (após validação de integridade).",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                BiofitPrimaryButton(
                    text = "Restaurar agora",
                    onClick = {
                        pendingRestoreJson = null
                        scope.launch {
                            isBusy = true
                            try {
                                withContext(Dispatchers.IO) {
                                    repository.restoreFullBackupJson(rawJson)
                                }
                                statusMessage = "Backup restaurado com sucesso! Todos os seus registros foram recuperados."
                            } catch (e: Exception) {
                                statusMessage = "Restauração cancelada (dados preservados): ${e.message ?: "arquivo inválido"}."
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                )
            },
            dismissButton = {
                BiofitTextButton(
                    text = "Cancelar",
                    onClick = { pendingRestoreJson = null },
                )
            },
        )
    }
}

private fun formatCsvImportMessage(
    sourceLabel: String,
    summary: HevyImportSummary,
): String {
    val extras = buildList {
        if (summary.createdRoutines > 0) {
            add("${summary.createdRoutines} rotina(s) criada(s)")
        }
        if (summary.skippedDuplicateSessions > 0) {
            add("${summary.skippedDuplicateSessions} duplicado(s)")
        }
        if (summary.skippedIncompatibleItems > 0) {
            add("${summary.skippedIncompatibleItems} item(ns) incompatível(is) ignorado(s)")
        }
    }
    return "Importação ($sourceLabel) concluída: ${summary.importedSessions} treino(s), " +
        "${summary.importedSets} série(s), ${summary.createdExercises} exercício(s) criado(s)" +
        if (extras.isNotEmpty()) {
            " (${extras.joinToString(", ")})."
        } else {
            "."
        }
}

@Composable
private fun ThemePaletteSelector(
    selectedPalette: BiofitThemePalette,
    onSelectPalette: (BiofitThemePalette) -> Unit,
) {
    val isDark = LocalBiofitExtendedColors.current.isDark
    val rows = remember { BiofitThemePalette.entries.chunked(2) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
    ) {
        rows.forEach { rowPalettes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BiofitSpacing.xs),
            ) {
                rowPalettes.forEach { palette ->
                    val isSelected = palette == selectedPalette
                    val previewTokens = palette.tokens(isDark)
                    Surface(
                        onClick = { onSelectPalette(palette) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics {
                                selected = isSelected
                                role = Role.RadioButton
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(previewTokens.primary)
                                    .border(
                                        width = 2.dp,
                                        color = previewTokens.primaryContainer,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_check),
                                        contentDescription = "Selecionada",
                                        tint = previewTokens.onPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = palette.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (rowPalettes.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = BiofitSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(BiofitSpacing.xs))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}
