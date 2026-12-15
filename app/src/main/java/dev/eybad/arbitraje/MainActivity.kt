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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.screens.data.DataHubScreen
import dev.eybad.arbitraje.ui.screens.data.ExportDestinationDialog
import dev.eybad.arbitraje.ui.screens.data.ImportPreviewDialog
import dev.eybad.arbitraje.ui.screens.jornadas.JornadaDetailSheet
import dev.eybad.arbitraje.ui.screens.jornadas.JornadaEditorScreen
import dev.eybad.arbitraje.ui.screens.jornadas.JornadasScreen
import dev.eybad.arbitraje.ui.screens.settings.ConceptosScreen
import dev.eybad.arbitraje.ui.screens.settings.SettingsAboutScreen
import dev.eybad.arbitraje.ui.screens.settings.SettingsAppearanceScreen
import dev.eybad.arbitraje.ui.screens.settings.SettingsDefaultsScreen
import dev.eybad.arbitraje.ui.screens.settings.SettingsRootScreen
import dev.eybad.arbitraje.ui.screens.stats.StatsScreen
import dev.eybad.arbitraje.ui.state.JornadaEditorTarget
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.MainViewModel
import dev.eybad.arbitraje.ui.state.SettingsDestination
import dev.eybad.arbitraje.ui.theme.ArbitrajeTheme
import dev.eybad.arbitraje.ui.theme.LocalMotionSpec
import dev.eybad.arbitraje.ui.theme.rememberAppHaptics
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
    val coroutineScope = rememberCoroutineScope()
    val jornadasListState = rememberLazyListState()
    val statsListState = rememberLazyListState()
    val motion = LocalMotionSpec.current
    val haptics = rememberAppHaptics()

    val fabExpanded by remember {
        derivedStateOf {
            jornadasListState.firstVisibleItemIndex == 0 &&
                jornadasListState.firstVisibleItemScrollOffset < 40
        }
    }

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var quickExportMenuExpanded by remember { mutableStateOf(false) }
    var pendingQuickExport by remember { mutableStateOf<Pair<ExportFormat, ExportRequest>?>(null) }

    LaunchedEffect(state.activeTab) {
        if (state.activeTab != AppTab.JORNADAS) {
            searchActive = false
        }
    }

    val snackbarOwnedByOverlay = state.settingsDestination == SettingsDestination.CONCEPTOS ||
        state.editorTarget != null

    LaunchedEffect(state.snackbarEvent?.id, snackbarOwnedByOverlay) {
        if (snackbarOwnedByOverlay) return@LaunchedEffect
        val event = state.snackbarEvent ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = event.message,
            actionLabel = event.actionLabel,
            withDismissAction = event.actionLabel != null,
            duration = if (event.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && event.undoAction != null) {
            viewModel.performUndo(event.undoAction)
        } else {
            viewModel.clearSnackbar()
        }
    }

    val homeTab = when (state.preferences.startupTab) {
        StartupTab.JORNADAS -> AppTab.JORNADAS
        StartupTab.STATS -> AppTab.STATS
    }
    val shouldInterceptBack = searchActive ||
        state.pendingImportPreview != null ||
        state.detailJornadaId != null ||
        state.editorTarget != null ||
        state.settingsDestination != null ||
        state.activeTab != homeTab

    BackHandler(enabled = shouldInterceptBack) {
        if (searchActive) {
            searchActive = false
        } else {
            viewModel.handleBack()
        }
    }

    val rootLayer = when {
        state.editorTarget != null -> RootLayer.EDITOR
        state.settingsDestination == SettingsDestination.CONCEPTOS -> RootLayer.CONCEPTOS
        state.settingsDestination != null -> RootLayer.SETTINGS
        else -> RootLayer.MAIN
    }

    AnimatedContent(
        targetState = rootLayer,
        transitionSpec = {
            if (!motion.enabled) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                fadeIn(tween(motion.fastMs, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(motion.fastMs, easing = FastOutSlowInEasing))
            }
        },
        label = "root_layer_transition",
    ) { layer ->
        when (layer) {
            RootLayer.EDITOR -> {
                val target = state.editorTarget
                if (target != null) {
                    val existing = remember(target, state.jornadas, state.periodJornadas) {
                        when (target) {
                            JornadaEditorTarget.Create -> null
                            is JornadaEditorTarget.Edit -> viewModel.findJornadaForEditor(target.jornadaId)
                            is JornadaEditorTarget.Duplicate -> null
                        }
                    }
                    val template = remember(target, state.jornadas, state.periodJornadas) {
                        when (target) {
                            is JornadaEditorTarget.Duplicate -> viewModel.findJornadaForEditor(target.sourceJornadaId)
                            JornadaEditorTarget.Create,
                            is JornadaEditorTarget.Edit,
                            -> null
                        }
                    }
                    JornadaEditorScreen(
                        existingJornada = existing,
                        templateJornada = template,
                        conceptos = state.conceptos,
                        preferences = state.preferences,
                        todayIso = viewModel.todayIso(),
                        yesterdayIso = viewModel.yesterdayIso(),
                        lastArbitratedJornada = state.lastArbitratedJornada,
                        onClose = viewModel::closeEditor,
                        onSave = viewModel::saveJornada,
                    )
                }
            }
            RootLayer.CONCEPTOS -> {
                ConceptosScreen(
                    conceptos = state.conceptos,
                    currencySymbol = state.preferences.currencySymbol,
                    onClose = { viewModel.handleBack() },
                    onCreateConcepto = { nombre, defaultMonto, aliases, onErr ->
                        viewModel.createConcepto(nombre, defaultMonto, aliases, onError = onErr)
                    },
                    onUpdateConcepto = { id, nombre, defaultMonto, activo, aliases, onErr ->
                        viewModel.updateConcepto(id, nombre, defaultMonto, activo, aliases, onError = onErr)
                    },
                    onCreateConceptoWithResult = viewModel::createConcepto,
                    onUpdateConceptoWithResult = viewModel::updateConcepto,
                    onSwapOrder = viewModel::swapConceptoOrder,
                    snackbarEvent = state.snackbarEvent,
                    onPerformUndo = viewModel::performUndo,
                    onClearSnackbar = viewModel::clearSnackbar,
                )
            }
            RootLayer.SETTINGS -> {
                val destination = state.settingsDestination ?: SettingsDestination.ROOT
                val settingsScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(settingsScrollBehavior.nestedScrollConnection),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            scrollBehavior = settingsScrollBehavior,
                            title = {
                                Text(
                                    text = destination.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = { viewModel.handleBack() }) {
                                    AppIcon(
                                        resId = AppIcons.Back,
                                        contentDescription = "Volver",
                                    )
                                }
                            },
                        )
                    },
                ) { innerPadding ->
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)

                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = {
                            if (!motion.enabled) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                val enteringSub = targetState != SettingsDestination.ROOT
                                val dir = if (enteringSub) 1 else -1
                                (slideInHorizontally(tween(motion.fastMs, easing = FastOutSlowInEasing)) {
                                    (it / 10) * dir
                                } + fadeIn(tween(motion.fastMs))) togetherWith
                                    (slideOutHorizontally(tween(motion.fastMs, easing = FastOutSlowInEasing)) {
                                        -(it / 10) * dir
                                    } + fadeOut(tween(motion.fastMs)))
                            }
                        },
                        label = "settings_destination_transition",
                    ) { currentDest ->
                        when (currentDest) {
                            SettingsDestination.ROOT -> SettingsRootScreen(
                                state = state,
                                onNavigate = viewModel::navigateSettings,
                                modifier = contentModifier,
                            )
                            SettingsDestination.DATA_BACKUPS -> DataHubScreen(
                                state = state,
                                onPrintPdf = onPrintPdf,
                                onShareExport = onShareExport,
                                onSaveExport = onSaveExport,
                                onPickImport = onPickImport,
                                onRestoreBackup = viewModel::restoreLocalBackup,
                                onPreviewLocalBackup = viewModel::previewLocalBackup,
                                onShareBackup = onShareBackup,
                                modifier = contentModifier,
                            )
                            SettingsDestination.DEFAULTS -> SettingsDefaultsScreen(
                                state = state,
                                onUpdateCurrencySymbol = viewModel::updateCurrencySymbol,
                                onUpdateStartupTab = viewModel::updateStartupTab,
                                onUpdateStartupFilter = viewModel::updateStartupFilter,
                                onToggleFavoriteState = viewModel::toggleFavoriteState,
                                onUpdateShowAdvancedFields = viewModel::updateShowAdvancedFields,
                                onUpdateShowNonArbitratedDefault = viewModel::updateShowNonArbitratedDefault,
                                modifier = contentModifier,
                            )
                            SettingsDestination.APPEARANCE -> SettingsAppearanceScreen(
                                state = state,
                                onUpdateThemeMode = viewModel::updateThemeMode,
                                onUpdateUseDynamicColor = viewModel::updateUseDynamicColor,
                                onUpdatePalette = viewModel::updatePalette,
                                onUpdateOledDarkBackground = viewModel::updateOledDarkBackground,
                                onUpdateListDensity = viewModel::updateListDensity,
                                onUpdateCardStyle = viewModel::updateCardStyle,
                                onUpdateShowChartAverageLine = viewModel::updateShowChartAverageLine,
                                onUpdateMotionSpeed = viewModel::updateMotionSpeed,
                                onUpdateHapticsEnabled = viewModel::updateHapticsEnabled,
                                modifier = contentModifier,
                            )
                            SettingsDestination.ABOUT -> SettingsAboutScreen(
                                state = state,
                                modifier = contentModifier,
                            )
                            SettingsDestination.CONCEPTOS -> Unit
                        }
                    }
                }
            }
            RootLayer.MAIN -> {
                val tabs = AppTab.entries
                val pagerState = rememberPagerState(
                    initialPage = tabs.indexOf(state.activeTab).coerceAtLeast(0),
                    pageCount = { tabs.size },
                )
                val currentActiveTab by rememberUpdatedState(state.activeTab)
                var lastSyncedFromPager by remember { mutableStateOf<AppTab?>(null) }
                val visualTab by remember(pagerState, tabs) {
                    derivedStateOf {
                        tabs.getOrElse(pagerState.targetPage) { currentActiveTab }
                    }
                }

                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.settledPage }
                        .collect { page ->
                            val targetTab = tabs.getOrNull(page) ?: return@collect
                            if (targetTab != currentActiveTab) {
                                lastSyncedFromPager = targetTab
                                viewModel.selectTab(targetTab)
                            }
                        }
                }

                LaunchedEffect(state.activeTab) {
                    if (lastSyncedFromPager == state.activeTab) {
                        lastSyncedFromPager = null
                        return@LaunchedEffect
                    }
                    lastSyncedFromPager = null
                    val targetPage = tabs.indexOf(state.activeTab)
                    if (
                        targetPage >= 0 &&
                        (pagerState.currentPage != targetPage || pagerState.currentPageOffsetFraction != 0f)
                    ) {
                        if (motion.enabled) {
                            pagerState.animateScrollToPage(
                                page = targetPage,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        } else {
                            pagerState.scrollToPage(targetPage)
                        }
                    }
                }

                val mainScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
                Scaffold(
                    modifier = Modifier.nestedScroll(mainScrollBehavior.nestedScrollConnection),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        AnimatedContent(
                            targetState = visualTab == AppTab.JORNADAS && searchActive,
                            transitionSpec = {
                                if (!motion.enabled) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    fadeIn(tween(motion.fastMs)) togetherWith fadeOut(tween(motion.fastMs))
                                }
                            },
                            label = "top_bar_search_transition",
                        ) { isSearching ->
                            if (isSearching) {
                                SearchTopAppBar(
                                    query = state.notaQuery,
                                    onQueryChange = viewModel::setNotaQuery,
                                    onClose = { searchActive = false },
                                )
                            } else {
                                TopAppBar(
                                    scrollBehavior = mainScrollBehavior,
                                    title = {
                                        Text(
                                            text = if (visualTab == AppTab.JORNADAS) {
                                                "Arbitraje"
                                            } else {
                                                visualTab.label
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    actions = {
                                        if (visualTab == AppTab.JORNADAS) {
                                            IconButton(onClick = { searchActive = true }) {
                                                AppIcon(
                                                    resId = AppIcons.Search,
                                                    contentDescription = "Buscar en notas",
                                                    tint = if (state.notaQuery.isNotBlank()) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                            }
                                        } else {
                                            Box {
                                                IconButton(onClick = { quickExportMenuExpanded = true }) {
                                                    AppIcon(
                                                        resId = AppIcons.Share,
                                                        contentDescription = "Exportar período",
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = quickExportMenuExpanded,
                                                    onDismissRequest = { quickExportMenuExpanded = false },
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("Imprimir / PDF") },
                                                        leadingIcon = { AppIcon(AppIcons.Print, null) },
                                                        onClick = {
                                                            quickExportMenuExpanded = false
                                                            onPrintPdf(viewModel.buildCurrentPeriodExportRequest())
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Exportar XLSX") },
                                                        leadingIcon = { AppIcon(AppIcons.Table, null) },
                                                        onClick = {
                                                            quickExportMenuExpanded = false
                                                            pendingQuickExport = ExportFormat.XLSX to
                                                                viewModel.buildCurrentPeriodExportRequest()
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Exportar JSON") },
                                                        leadingIcon = { AppIcon(AppIcons.Code, null) },
                                                        onClick = {
                                                            quickExportMenuExpanded = false
                                                            pendingQuickExport = ExportFormat.JSON to
                                                                viewModel.buildCurrentPeriodExportRequest()
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Exportar Markdown") },
                                                        leadingIcon = { AppIcon(AppIcons.Document, null) },
                                                        onClick = {
                                                            quickExportMenuExpanded = false
                                                            pendingQuickExport = ExportFormat.MARKDOWN to
                                                                viewModel.buildCurrentPeriodExportRequest()
                                                        },
                                                    )
                                                }
                                            }
                                        }

                                        IconButton(onClick = viewModel::openSettings) {
                                            AppIcon(
                                                resId = AppIcons.Settings,
                                                contentDescription = "Ajustes",
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    },
                    bottomBar = {
                        SlidingNavigationBar(
                            tabs = tabs,
                            positionProvider = {
                                (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                    .coerceIn(0f, (tabs.lastIndex).coerceAtLeast(0).toFloat())
                            },
                            selectedTab = visualTab,
                            onTabClick = { tab, alreadySelected ->
                                haptics.lightTap()
                                if (alreadySelected) {
                                    coroutineScope.launch {
                                        when (tab) {
                                            AppTab.JORNADAS -> jornadasListState.animateScrollToItem(0)
                                            AppTab.STATS -> statsListState.animateScrollToItem(0)
                                        }
                                    }
                                } else {
                                    lastSyncedFromPager = null
                                    val targetPage = tabs.indexOf(tab)
                                    viewModel.selectTab(tab)
                                    if (state.activeTab == tab && targetPage >= 0) {
                                        coroutineScope.launch {
                                            if (motion.enabled) {
                                                pagerState.animateScrollToPage(
                                                    page = targetPage,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = Spring.StiffnessMediumLow,
                                                    ),
                                                )
                                            } else {
                                                pagerState.scrollToPage(targetPage)
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    },
                    floatingActionButton = {
                        AnimatedVisibility(
                            visible = visualTab == AppTab.JORNADAS,
                            enter = if (motion.enabled) {
                                scaleIn(tween(motion.fastMs, easing = FastOutSlowInEasing), initialScale = 0.85f) +
                                    fadeIn(tween(motion.fastMs))
                            } else {
                                fadeIn(tween(0))
                            },
                            exit = if (motion.enabled) {
                                scaleOut(tween(motion.fastMs), targetScale = 0.85f) +
                                    fadeOut(tween(motion.fastMs))
                            } else {
                                fadeOut(tween(0))
                            },
                        ) {
                            ExtendedFloatingActionButton(
                                onClick = {
                                    haptics.lightTap()
                                    viewModel.openCreateEditor()
                                },
                                expanded = fabExpanded,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                icon = {
                                    AppIcon(
                                        resId = AppIcons.Add,
                                        contentDescription = "Nueva jornada",
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Nueva",
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    },
                ) { innerPadding ->
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) { page ->
                        val pageModifier = Modifier.fillMaxSize()
                        when (tabs[page]) {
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
                                onOpenStats = { viewModel.selectTab(AppTab.STATS) },
                                listState = jornadasListState,
                                summary = state.jornadasSummary,
                                todayIso = viewModel.todayIso(),
                                onJumpToToday = viewModel::jumpToToday,
                                modifier = pageModifier,
                            )
                            AppTab.STATS -> StatsScreen(
                                state = state,
                                onSelectPeriodMode = viewModel::setPeriodMode,
                                onStepPeriod = viewModel::stepPeriod,
                                onSetCustomRange = viewModel::setCustomRange,
                                onOpenJornada = viewModel::openDetail,
                                onDrillDownEstado = viewModel::drillDownToEstado,
                                listState = statsListState,
                                periodJornadas = state.periodJornadas,
                                sixMonthAverageNeto = state.sixMonthAverageNeto,
                                todayIso = viewModel.todayIso(),
                                onJumpToToday = viewModel::jumpToToday,
                                modifier = pageModifier,
                            )
                        }
                    }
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
            onDuplicate = viewModel::openDuplicateEditor,
        )
    }

    state.pendingImportPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            currentJornadasCount = state.totalJornadasInDb,
            isBusy = state.isImportBusy,
            onConfirmBundle = viewModel::confirmBundleImport,
            onConfirmDatabase = viewModel::confirmDatabaseRestore,
            onDismiss = viewModel::dismissImportPreview,
        )
    }

    pendingQuickExport?.let { (format, request) ->
        ExportDestinationDialog(
            format = format,
            request = request,
            onShare = {
                pendingQuickExport = null
                onShareExport(format, request)
            },
            onSave = {
                pendingQuickExport = null
                onSaveExport(format, request)
            },
            onDismiss = { pendingQuickExport = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopAppBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                AppIcon(
                    resId = AppIcons.Back,
                    contentDescription = "Cerrar búsqueda",
                )
            }
        },
        title = {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar en notas…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { keyboardController?.hide() },
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    AppIcon(
                        resId = AppIcons.Close,
                        contentDescription = "Limpiar búsqueda",
                    )
                }
            }
        },
    )
}

@Composable
private fun SlidingNavigationBar(
    tabs: List<AppTab>,
    positionProvider: () -> Float,
    selectedTab: AppTab,
    onTabClick: (tab: AppTab, alreadySelected: Boolean) -> Unit,
) {
    val motion = LocalMotionSpec.current
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val activeIconColor = MaterialTheme.colorScheme.onSecondaryContainer
    val inactiveIconColor = MaterialTheme.colorScheme.onSurfaceVariant
    val activeLabelColor = MaterialTheme.colorScheme.onSurface
    val inactiveLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = NavigationBarDefaults.containerColor,
        tonalElevation = NavigationBarDefaults.Elevation,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .height(80.dp)
                .drawBehind {
                    if (tabs.isEmpty()) return@drawBehind
                    val slotWidth = size.width / tabs.size.toFloat()
                    val pillWidth = 64.dp.toPx()
                    val pillHeight = 32.dp.toPx()
                    val pillTop = 12.dp.toPx()
                    val position = positionProvider()
                    val centerX = slotWidth * (position + 0.5f)
                    val left = centerX - pillWidth / 2f
                    val radius = pillHeight / 2f
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(left, pillTop),
                        size = Size(pillWidth, pillHeight),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                },
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (tab in tabs) {
                    val isSelected = selectedTab == tab
                    val iconTint by animateColorAsState(
                        targetValue = if (isSelected) activeIconColor else inactiveIconColor,
                        animationSpec = tween(durationMillis = if (motion.enabled) motion.fastMs else 0),
                        label = "nav_icon_tint_${tab.name}",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) activeLabelColor else inactiveLabelColor,
                        animationSpec = tween(durationMillis = if (motion.enabled) motion.fastMs else 0),
                        label = "nav_label_color_${tab.name}",
                    )
                    val interactionSource = remember(tab) { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = false, radius = 36.dp),
                                role = Role.Tab,
                                onClick = { onTabClick(tab, isSelected) },
                            )
                            .padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top,
                    ) {
                        Box(
                            modifier = Modifier.size(width = 64.dp, height = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppIcon(
                                resId = iconForTab(tab),
                                contentDescription = tab.label,
                                tint = iconTint,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private enum class RootLayer {
    MAIN,
    SETTINGS,
    CONCEPTOS,
    EDITOR,
}

private fun iconForTab(tab: AppTab): Int = when (tab) {
    AppTab.JORNADAS -> AppIcons.List
    AppTab.STATS -> AppIcons.Stats
}
