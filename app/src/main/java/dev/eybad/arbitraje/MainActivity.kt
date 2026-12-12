package dev.eybad.arbitraje

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import dev.eybad.arbitraje.data.io.ExportFormat
import dev.eybad.arbitraje.data.io.ExportNaming
import dev.eybad.arbitraje.data.io.ExportRequest
import dev.eybad.arbitraje.data.io.ImportSourceType
import dev.eybad.arbitraje.data.io.PdfPrintExporter
import dev.eybad.arbitraje.data.prefs.AppTab
import dev.eybad.arbitraje.data.prefs.StartupTab
import dev.eybad.arbitraje.data.prefs.TabLayoutMode
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.screens.data.DataHubScreen
import dev.eybad.arbitraje.ui.screens.data.ImportPreviewDialog
import dev.eybad.arbitraje.ui.screens.jornadas.JornadaDetailSheet
import dev.eybad.arbitraje.ui.screens.jornadas.JornadaEditorScreen
import dev.eybad.arbitraje.ui.screens.jornadas.JornadasScreen
import dev.eybad.arbitraje.ui.screens.settings.ConceptosScreen
import dev.eybad.arbitraje.ui.screens.settings.SettingsScreen
import dev.eybad.arbitraje.ui.screens.stats.StatsScreen
import dev.eybad.arbitraje.ui.state.JornadaEditorTarget
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.MainViewModel
import dev.eybad.arbitraje.ui.theme.ArbitrajeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class CreateExportDocumentArgs(
    val fileName: String,
    val mimeType: String,
)

private class CreateExportDocumentContract : ActivityResultContract<CreateExportDocumentArgs, Uri?>() {
    override fun createIntent(context: Context, input: CreateExportDocumentArgs): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = input.mimeType
            putExtra(Intent.EXTRA_TITLE, input.fileName)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer
    private lateinit var viewModel: MainViewModel
    private lateinit var pdfPrintExporter: PdfPrintExporter

    private var pendingImportSource: ImportSourceType? = null
    private var pendingSaveExport: Pair<ExportFormat, ExportRequest>? = null

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val sourceType = pendingImportSource ?: return@registerForActivityResult
        pendingImportSource = null
        if (uri == null) return@registerForActivityResult

        val displayName = resolveDisplayName(uri)
        val inputStream = try {
            contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            viewModel.showMessage(e.message ?: "No se pudo abrir el archivo seleccionado")
            null
        } ?: return@registerForActivityResult

        viewModel.previewImport(sourceType, displayName, inputStream)
    }

    private val createDocumentLauncher = registerForActivityResult(
        CreateExportDocumentContract(),
    ) { uri ->
        val pending = pendingSaveExport ?: return@registerForActivityResult
        pendingSaveExport = null
        if (uri == null) return@registerForActivityResult

        val (format, request) = pending
        lifecycleScope.launch {
            try {
                val bytes = viewModel.generateExportBytes(format, request)
                withContext(Dispatchers.IO) {
                    val out = contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("No se pudo abrir el destino para escritura")
                    out.use { it.write(bytes) }
                }
                viewModel.showMessage("Archivo guardado correctamente")
            } catch (e: Exception) {
                viewModel.showMessage(e.message ?: "Error al guardar el archivo")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        container = (application as ArbitrajeApp).container
        viewModel = container.mainViewModel
        pdfPrintExporter = PdfPrintExporter(this)

        setContent {
            val state by viewModel.uiState.collectAsState()
            ArbitrajeTheme(preferences = state.preferences) {
                ArbitrajeRoot(
                    state = state,
                    viewModel = viewModel,
                    onPrintPdf = ::launchPdfPrint,
                    onShareExport = ::launchShareExport,
                    onSaveExport = ::launchSaveExport,
                    onPickImport = ::launchPickImport,
                    onShareBackup = ::launchShareBackup,
                )
            }
        }
    }

    private fun launchPdfPrint(request: ExportRequest) {
        lifecycleScope.launch {
            try {
                val html = viewModel.renderHtmlReport(request)
                val jobName = ExportNaming.buildBaseName(request.prefijo, request.etiquetaPeriodo)
                pdfPrintExporter.printHtml(jobName, html) { err ->
                    viewModel.showMessage(err)
                }
            } catch (e: Exception) {
                viewModel.showMessage(e.message ?: "Error al preparar el reporte PDF")
            }
        }
    }

    private fun launchShareExport(format: ExportFormat, request: ExportRequest) {
        lifecycleScope.launch {
            try {
                val baseName = ExportNaming.buildBaseName(request.prefijo, request.etiquetaPeriodo)
                val exportDir = container.backupManager.exportCacheDir.apply { mkdirs() }
                val destFile = File(exportDir, "$baseName.${format.extension}")
                viewModel.writeExportToFile(format, request, destFile)
                shareFile(destFile, format.mimeType, "Compartir ${format.label}")
            } catch (e: Exception) {
                viewModel.showMessage(e.message ?: "Error al exportar archivo")
            }
        }
    }

    private fun launchSaveExport(format: ExportFormat, request: ExportRequest) {
        try {
            val baseName = ExportNaming.buildBaseName(request.prefijo, request.etiquetaPeriodo)
            pendingSaveExport = format to request
            createDocumentLauncher.launch(
                CreateExportDocumentArgs(
                    fileName = "$baseName.${format.extension}",
                    mimeType = format.mimeType,
                ),
            )
        } catch (e: Exception) {
            pendingSaveExport = null
            viewModel.showMessage(e.message ?: "No se pudo abrir el selector de guardado")
        }
    }

    private fun launchPickImport(sourceType: ImportSourceType) {
        pendingImportSource = sourceType
        val mimeTypes = when (sourceType) {
            ImportSourceType.JSON -> arrayOf("application/json", "text/plain", "*/*")
            ImportSourceType.XLSX -> arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/octet-stream",
                "*/*",
            )
            ImportSourceType.SQLITE_DB -> arrayOf(
                "application/octet-stream",
                "application/x-sqlite3",
                "application/vnd.sqlite3",
                "*/*",
            )
        }
        openDocumentLauncher.launch(mimeTypes)
    }

    private fun launchShareBackup(backupFile: File) {
        lifecycleScope.launch {
            try {
                // Copy into cacheDir/exports so FileProvider exposes it through file_paths.xml.
                val sharedCopy = withContext(Dispatchers.IO) {
                    val exportDir = container.backupManager.exportCacheDir.apply { mkdirs() }
                    val target = File(exportDir, backupFile.name)
                    backupFile.copyTo(target, overwrite = true)
                    target
                }
                shareFile(sharedCopy, ExportFormat.DB.mimeType, "Compartir respaldo")
            } catch (e: Exception) {
                viewModel.showMessage(e.message ?: "Error al compartir el respaldo")
            }
        }
    }

    private fun shareFile(file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            this,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            file,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(sendIntent, chooserTitle))
    }

    private fun resolveDisplayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "archivo"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArbitrajeRoot(
    state: MainUiState,
    viewModel: MainViewModel,
    onPrintPdf: (ExportRequest) -> Unit,
    onShareExport: (ExportFormat, ExportRequest) -> Unit,
    onSaveExport: (ExportFormat, ExportRequest) -> Unit,
    onPickImport: (ImportSourceType) -> Unit,
    onShareBackup: (File) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    val homeTab = when (state.preferences.startupTab) {
        StartupTab.JORNADAS -> AppTab.JORNADAS
        StartupTab.STATS -> AppTab.STATS
    }
    val shouldInterceptBack = state.pendingImportPreview != null ||
        state.detailJornadaId != null ||
        state.editorTarget != null ||
        state.showConceptosScreen ||
        state.activeTab != homeTab

    BackHandler(enabled = shouldInterceptBack) {
        viewModel.handleBack()
    }

    when {
        state.editorTarget != null -> {
            val target = state.editorTarget
            val existing = remember(target, state.jornadas) {
                when (target) {
                    JornadaEditorTarget.Create -> null
                    is JornadaEditorTarget.Edit -> viewModel.findJornadaForEditor(target.jornadaId)
                }
            }
            JornadaEditorScreen(
                existingJornada = existing,
                conceptos = state.conceptos,
                preferences = state.preferences,
                todayIso = viewModel.todayIso(),
                yesterdayIso = viewModel.yesterdayIso(),
                onClose = viewModel::closeEditor,
                onSave = viewModel::saveJornada,
            )
        }
        state.showConceptosScreen -> {
            ConceptosScreen(
                conceptos = state.conceptos,
                currencySymbol = state.preferences.currencySymbol,
                onClose = viewModel::closeConceptos,
                onCreateConcepto = viewModel::createConcepto,
                onUpdateConcepto = viewModel::updateConcepto,
                onSwapOrder = viewModel::swapConceptoOrder,
            )
        }
        else -> {
            var overflowExpanded by remember { mutableStateOf(false) }
            val prefs = state.preferences

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = if (state.activeTab == AppTab.JORNADAS) {
                                    "Arbitraje"
                                } else {
                                    state.activeTab.label
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        actions = {
                            if (prefs.tabLayout == TabLayoutMode.SINGLE_SCREEN) {
                                Box {
                                    IconButton(onClick = { overflowExpanded = true }) {
                                        AppIcon(
                                            resId = AppIcons.More,
                                            contentDescription = "Secciones",
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = overflowExpanded,
                                        onDismissRequest = { overflowExpanded = false },
                                    ) {
                                        for (tab in prefs.tabOrder) {
                                            DropdownMenuItem(
                                                text = { Text(tab.label) },
                                                leadingIcon = {
                                                    AppIcon(
                                                        resId = iconForTab(tab),
                                                        contentDescription = null,
                                                    )
                                                },
                                                onClick = {
                                                    overflowExpanded = false
                                                    viewModel.selectTab(tab)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                },
                bottomBar = {
                    if (prefs.tabLayout != TabLayoutMode.SINGLE_SCREEN) {
                        NavigationBar {
                            for (tab in prefs.tabOrder) {
                                NavigationBarItem(
                                    selected = state.activeTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        AppIcon(
                                            resId = iconForTab(tab),
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (state.activeTab == AppTab.JORNADAS) {
                        FloatingActionButton(onClick = viewModel::openCreateEditor) {
                            AppIcon(
                                resId = AppIcons.Add,
                                contentDescription = "Nueva jornada",
                            )
                        }
                    }
                },
            ) { innerPadding ->
                val contentModifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)

                when (state.activeTab) {
                    AppTab.JORNADAS -> JornadasScreen(
                        state = state,
                        onSelectPeriodMode = viewModel::setPeriodMode,
                        onStepPeriod = viewModel::stepPeriod,
                        onSetCustomRange = viewModel::setCustomRange,
                        onSelectEstado = viewModel::setEstadoFilter,
                        onSetNotaQuery = viewModel::setNotaQuery,
                        onToggleShowNonArbitrated = viewModel::toggleShowNonArbitrated,
                        onClearFilters = viewModel::clearFilters,
                        onSelectJornada = viewModel::openDetail,
                        modifier = contentModifier,
                    )
                    AppTab.STATS -> StatsScreen(
                        state = state,
                        onSelectPeriodMode = viewModel::setPeriodMode,
                        onStepPeriod = viewModel::stepPeriod,
                        onSetCustomRange = viewModel::setCustomRange,
                        onOpenJornada = viewModel::openDetail,
                        modifier = contentModifier,
                    )
                    AppTab.DATA -> DataHubScreen(
                        state = state,
                        onPrintPdf = onPrintPdf,
                        onShareExport = onShareExport,
                        onSaveExport = onSaveExport,
                        onPickImport = onPickImport,
                        onRestoreBackup = viewModel::restoreLocalBackup,
                        onShareBackup = onShareBackup,
                        modifier = contentModifier,
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        state = state,
                        onOpenConceptos = viewModel::openConceptos,
                        onUpdateThemeMode = viewModel::updateThemeMode,
                        onUpdateUseDynamicColor = viewModel::updateUseDynamicColor,
                        onUpdatePalette = viewModel::updatePalette,
                        onUpdateCurrencySymbol = viewModel::updateCurrencySymbol,
                        onUpdateListDensity = viewModel::updateListDensity,
                        onUpdateTabLayout = viewModel::updateTabLayout,
                        onMoveTabOrder = viewModel::moveTabOrder,
                        onUpdateStartupTab = viewModel::updateStartupTab,
                        onUpdateStartupFilter = viewModel::updateStartupFilter,
                        onToggleFavoriteState = viewModel::toggleFavoriteState,
                        onUpdateShowAdvancedFields = viewModel::updateShowAdvancedFields,
                        onUpdateShowNonArbitratedDefault = viewModel::updateShowNonArbitratedDefault,
                        modifier = contentModifier,
                    )
                    AppTab.DATA_SETTINGS -> DataAndSettingsCombinedScreen(
                        state = state,
                        viewModel = viewModel,
                        onPrintPdf = onPrintPdf,
                        onShareExport = onShareExport,
                        onSaveExport = onSaveExport,
                        onPickImport = onPickImport,
                        onShareBackup = onShareBackup,
                        modifier = contentModifier,
                    )
                }
            }
        }
    }

    state.detailJornada?.let { jornada ->
        JornadaDetailSheet(
            jornada = jornada,
            currencySymbol = state.preferences.currencySymbol,
            onDismiss = viewModel::closeDetail,
            onEdit = viewModel::openEditEditor,
            onDelete = viewModel::deleteJornada,
        )
    }

    state.pendingImportPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            onConfirmBundle = viewModel::confirmBundleImport,
            onConfirmDatabase = viewModel::confirmDatabaseRestore,
            onDismiss = viewModel::dismissImportPreview,
        )
    }
}

@Composable
private fun DataAndSettingsCombinedScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onPrintPdf: (ExportRequest) -> Unit,
    onShareExport: (ExportFormat, ExportRequest) -> Unit,
    onSaveExport: (ExportFormat, ExportRequest) -> Unit,
    onPickImport: (ImportSourceType) -> Unit,
    onShareBackup: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSubSection by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedSubSection == 0,
                onClick = { selectedSubSection = 0 },
                label = { Text("Datos") },
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = selectedSubSection == 1,
                onClick = { selectedSubSection = 1 },
                label = { Text("Ajustes") },
                modifier = Modifier.weight(1f),
            )
        }

        if (selectedSubSection == 0) {
            DataHubScreen(
                state = state,
                onPrintPdf = onPrintPdf,
                onShareExport = onShareExport,
                onSaveExport = onSaveExport,
                onPickImport = onPickImport,
                onRestoreBackup = viewModel::restoreLocalBackup,
                onShareBackup = onShareBackup,
                modifier = Modifier.weight(1f),
            )
        } else {
            SettingsScreen(
                state = state,
                onOpenConceptos = viewModel::openConceptos,
                onUpdateThemeMode = viewModel::updateThemeMode,
                onUpdateUseDynamicColor = viewModel::updateUseDynamicColor,
                onUpdatePalette = viewModel::updatePalette,
                onUpdateCurrencySymbol = viewModel::updateCurrencySymbol,
                onUpdateListDensity = viewModel::updateListDensity,
                onUpdateTabLayout = viewModel::updateTabLayout,
                onMoveTabOrder = viewModel::moveTabOrder,
                onUpdateStartupTab = viewModel::updateStartupTab,
                onUpdateStartupFilter = viewModel::updateStartupFilter,
                onToggleFavoriteState = viewModel::toggleFavoriteState,
                onUpdateShowAdvancedFields = viewModel::updateShowAdvancedFields,
                onUpdateShowNonArbitratedDefault = viewModel::updateShowNonArbitratedDefault,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun iconForTab(tab: AppTab): Int = when (tab) {
    AppTab.JORNADAS -> AppIcons.List
    AppTab.STATS -> AppIcons.Stats
    AppTab.DATA_SETTINGS -> AppIcons.Settings
    AppTab.DATA -> AppIcons.Data
    AppTab.SETTINGS -> AppIcons.Settings
}
