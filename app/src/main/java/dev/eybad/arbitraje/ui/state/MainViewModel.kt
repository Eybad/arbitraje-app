package dev.eybad.arbitraje.ui.state

import dev.eybad.arbitraje.data.db.ArbitrajeRepository
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.data.io.ExportFormat
import dev.eybad.arbitraje.data.io.ExportNaming
import dev.eybad.arbitraje.data.io.ExportRequest
import dev.eybad.arbitraje.data.io.HtmlReportRenderer
import dev.eybad.arbitraje.data.io.ImportCoordinator
import dev.eybad.arbitraje.data.io.ImportMode
import dev.eybad.arbitraje.data.io.ImportPreview
import dev.eybad.arbitraje.data.io.ImportSourceType
import dev.eybad.arbitraje.data.io.JsonCodec
import dev.eybad.arbitraje.data.io.MarkdownExporter
import dev.eybad.arbitraje.data.io.XlsxExporter
import dev.eybad.arbitraje.data.prefs.AppPalette
import dev.eybad.arbitraje.data.prefs.AppTab
import dev.eybad.arbitraje.data.prefs.CardStyle
import dev.eybad.arbitraje.data.prefs.ListDensity
import dev.eybad.arbitraje.data.prefs.MotionSpeed
import dev.eybad.arbitraje.data.prefs.PreferencesRepository
import dev.eybad.arbitraje.data.prefs.StartupFilter
import dev.eybad.arbitraje.data.prefs.StartupTab
import dev.eybad.arbitraje.data.prefs.ThemeMode
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaDraft
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.StatsCalculator
import dev.eybad.arbitraje.domain.StatsSnapshot
import dev.eybad.arbitraje.domain.StatsSummary
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.format.UiFormatters
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

class MainViewModel(
    private val repository: ArbitrajeRepository,
    private val backupManager: BackupManager,
    private val preferencesRepository: PreferencesRepository,
    private val importCoordinator: ImportCoordinator,
    mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private var reloadJob: Job? = null
    private var listReloadJob: Job? = null
    private val snackbarIdCounter = AtomicLong(0L)

    private val _uiState: MutableStateFlow<MainUiState>
    val uiState: StateFlow<MainUiState>

    init {
        val initialPrefs = preferencesRepository.preferences.value
        val today = LocalDate.now(clock)
        _uiState = MutableStateFlow(
            MainUiState(
                isLoading = true,
                preferences = initialPrefs,
                activeTab = mapStartupTab(initialPrefs.startupTab),
                periodMode = mapStartupFilter(initialPrefs.startupFilter),
                selectedYear = today.year,
                selectedMonth = today.monthValue,
                showNonArbitrated = initialPrefs.showNonArbitratedDefault,
            ),
        )
        uiState = _uiState.asStateFlow()

        scope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update { current ->
                    current.copy(preferences = prefs)
                }
            }
        }

        reloadAll()
    }

    fun todayIso(): String = LocalDate.now(clock).toString()

    fun yesterdayIso(): String = LocalDate.now(clock).minusDays(1).toString()

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun openSettings() {
        _uiState.update { it.copy(settingsDestination = SettingsDestination.ROOT) }
    }

    fun navigateSettings(destination: SettingsDestination) {
        _uiState.update { it.copy(settingsDestination = destination) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(settingsDestination = null) }
    }

    fun openConceptos() {
        _uiState.update { it.copy(settingsDestination = SettingsDestination.CONCEPTOS) }
    }

    fun closeConceptos() {
        _uiState.update { state ->
            val next = if (state.settingsDestination == SettingsDestination.CONCEPTOS) {
                SettingsDestination.ROOT
            } else {
                state.settingsDestination
            }
            state.copy(settingsDestination = next)
        }
    }

    fun handleBack(): Boolean {
        val state = _uiState.value
        if (state.pendingImportPreview != null) {
            if (!state.isImportBusy) {
                dismissImportPreview()
            }
            return true
        }
        if (state.detailJornadaId != null) {
            closeDetail()
            return true
        }
        if (state.editorTarget != null) {
            closeEditor()
            return true
        }
        val settingsDest = state.settingsDestination
        if (settingsDest != null) {
            val nextDest = if (settingsDest == SettingsDestination.ROOT) null else SettingsDestination.ROOT
            _uiState.update { it.copy(settingsDestination = nextDest) }
            return true
        }
        val homeTab = mapStartupTab(state.preferences.startupTab)
        if (state.activeTab != homeTab) {
            selectTab(homeTab)
            return true
        }
        return false
    }

    fun setPeriodMode(mode: PeriodFilterMode) {
        if (_uiState.value.periodMode == mode) return
        _uiState.update { it.copy(periodMode = mode) }
        reloadJornadasAndStats()
    }

    fun stepPeriod(delta: Int) {
        if (delta == 0) return
        val currentMode = _uiState.value.periodMode
        if (currentMode != PeriodFilterMode.CURRENT_MONTH && currentMode != PeriodFilterMode.CURRENT_YEAR) {
            return
        }
        _uiState.update { state ->
            when (state.periodMode) {
                PeriodFilterMode.CURRENT_MONTH -> {
                    val next = YearMonth.of(state.selectedYear, state.selectedMonth)
                        .plusMonths(delta.toLong())
                    state.copy(selectedYear = next.year, selectedMonth = next.monthValue)
                }
                PeriodFilterMode.CURRENT_YEAR -> {
                    state.copy(selectedYear = state.selectedYear + delta)
                }
                PeriodFilterMode.CUSTOM_RANGE, PeriodFilterMode.ALL -> state
            }
        }
        reloadJornadasAndStats()
    }

    fun jumpToToday() {
        val today = LocalDate.now(clock)
        val current = _uiState.value
        if (current.selectedYear == today.year && current.selectedMonth == today.monthValue) {
            return
        }
        _uiState.update {
            it.copy(
                selectedYear = today.year,
                selectedMonth = today.monthValue,
            )
        }
        reloadJornadasAndStats()
    }

    fun setCustomRange(from: String?, to: String?) {
        _uiState.update {
            it.copy(
                periodMode = PeriodFilterMode.CUSTOM_RANGE,
                customFrom = from?.trim()?.takeIf { value -> value.isNotEmpty() },
                customTo = to?.trim()?.takeIf { value -> value.isNotEmpty() },
            )
        }
        reloadJornadasAndStats()
    }

    fun setEstadoFilter(estado: Estado?) {
        _uiState.update {
            it.copy(
                estadoFilter = estado,
                showNonArbitrated = if (estado != null && estado != Estado.ARBITRADO) true else it.showNonArbitrated,
            )
        }
        reloadJornadasListOnly()
    }

    fun drillDownToEstado(estado: Estado) {
        _uiState.update {
            it.copy(
                activeTab = AppTab.JORNADAS,
                estadoFilter = estado,
                notaQuery = "",
                // Explicit state filter must remain visible even if non-arbitrated default is off.
                showNonArbitrated = if (estado != Estado.ARBITRADO) true else it.showNonArbitrated,
            )
        }
        reloadJornadasListOnly()
    }

    fun setNotaQuery(query: String) {
        if (_uiState.value.notaQuery == query) return
        _uiState.update { it.copy(notaQuery = query) }
        reloadJornadasListOnly(debounceMs = if (query.isEmpty()) 0L else SEARCH_DEBOUNCE_MS)
    }

    fun toggleShowNonArbitrated() {
        _uiState.update { state ->
            val next = !state.showNonArbitrated
            state.copy(
                showNonArbitrated = next,
                estadoFilter = if (!next) null else state.estadoFilter,
            )
        }
        reloadJornadasListOnly()
    }

    fun clearFilters() {
        val previous = _uiState.value
        val hadFilters = previous.hasActiveSecondaryFilters
        val snapshot = UndoAction.RestoreFilters(
            periodMode = previous.periodMode,
            customFrom = previous.customFrom,
            customTo = previous.customTo,
            estadoFilter = previous.estadoFilter,
            notaQuery = previous.notaQuery,
            showNonArbitrated = previous.showNonArbitrated,
        )
        _uiState.update { state ->
            val nextPeriod = if (state.periodMode == PeriodFilterMode.CUSTOM_RANGE) {
                mapStartupFilter(state.preferences.startupFilter)
            } else {
                state.periodMode
            }
            state.copy(
                periodMode = nextPeriod,
                customFrom = null,
                customTo = null,
                estadoFilter = null,
                notaQuery = "",
                showNonArbitrated = state.preferences.showNonArbitratedDefault,
                snackbarEvent = if (hadFilters) {
                    buildSnackbar("Filtros limpiados", actionLabel = "Deshacer", undoAction = snapshot)
                } else {
                    state.snackbarEvent
                },
            )
        }
        reloadJornadasAndStats()
    }

    fun openCreateEditor() {
        _uiState.update {
            it.copy(
                editorTarget = JornadaEditorTarget.Create,
                detailJornadaId = null,
            )
        }
    }

    fun openEditEditor(jornadaId: Long) {
        _uiState.update {
            it.copy(
                editorTarget = JornadaEditorTarget.Edit(jornadaId),
                detailJornadaId = null,
            )
        }
    }

    fun openDuplicateEditor(jornadaId: Long) {
        _uiState.update {
            it.copy(
                editorTarget = JornadaEditorTarget.Duplicate(jornadaId),
                detailJornadaId = null,
            )
        }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editorTarget = null) }
    }

    fun openDetail(jornadaId: Long) {
        _uiState.update { it.copy(detailJornadaId = jornadaId) }
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailJornadaId = null) }
    }

    fun findJornadaForEditor(jornadaId: Long): Jornada? {
        val state = _uiState.value
        val cached = state.jornadas.firstOrNull { it.id == jornadaId }
            ?: state.periodJornadas.firstOrNull { it.id == jornadaId }
            ?: state.stats.mejoresJornadas.firstOrNull { it.id == jornadaId }
        return cached ?: repository.getJornadaById(jornadaId)
    }

    fun saveJornada(
        editId: Long?,
        draft: JornadaDraft,
        onError: ((String) -> Unit)? = null,
    ) {
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    if (editId == null) {
                        repository.createJornada(draft)
                    } else {
                        repository.updateJornada(editId, draft)
                    }
                }
                _uiState.update {
                    it.copy(
                        editorTarget = null,
                        detailJornadaId = null,
                        snackbarEvent = buildSnackbar(
                            if (editId == null) "Jornada registrada" else "Jornada actualizada",
                        ),
                    )
                }
                reloadAll()
            } catch (e: ValidationException) {
                val msg = e.message ?: "Datos inválidos"
                if (onError != null) onError(msg) else showMessage(msg)
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo guardar la jornada"
                if (onError != null) onError(msg) else showMessage(msg)
            }
        }
    }

    fun deleteJornada(id: Long) {
        scope.launch {
            try {
                val (deleted, snapshot) = withContext(ioDispatcher) {
                    val existing = repository.getJornadaById(id)
                    if (existing != null) {
                        backupManager.createLocalBackup()
                    }
                    val removed = repository.deleteJornada(id)
                    removed to existing
                }
                _uiState.update {
                    val event = when {
                        deleted && snapshot != null -> buildSnackbar(
                            message = "Jornada eliminada",
                            actionLabel = "Deshacer",
                            undoAction = UndoAction.RestoreJornada(snapshot),
                        )
                        deleted -> buildSnackbar("Jornada eliminada (respaldo local creado)")
                        else -> buildSnackbar("No se encontró la jornada")
                    }
                    it.copy(
                        detailJornadaId = if (it.detailJornadaId == id) null else it.detailJornadaId,
                        snackbarEvent = event,
                    )
                }
                reloadAll()
            } catch (e: Exception) {
                showMessage(e.message ?: "Error al eliminar la jornada")
            }
        }
    }

    fun createConcepto(
        nombre: String,
        defaultMonto: Int,
        aliases: String?,
        onSuccess: () -> Unit = {},
        onError: ((String) -> Unit)? = null,
    ) {
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.createConcepto(nombre, defaultMonto, aliases)
                }
                onSuccess()
                reloadConceptosAndData(buildSnackbar("Concepto creado"))
            } catch (e: ValidationException) {
                val msg = e.message ?: "Datos de concepto inválidos"
                if (onError != null) onError(msg) else showMessage(msg)
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo crear el concepto"
                if (onError != null) onError(msg) else showMessage(msg)
            }
        }
    }

    fun updateConcepto(
        id: Long,
        nombre: String,
        defaultMonto: Int,
        activo: Boolean,
        aliases: String?,
        onSuccess: () -> Unit = {},
        onError: ((String) -> Unit)? = null,
    ) {
        val previous = _uiState.value.conceptos.firstOrNull { it.id == id }
        val wasDeactivated = previous != null && previous.activo && !activo
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.updateConcepto(id, nombre, defaultMonto, activo, aliases)
                }
                onSuccess()
                val event = if (wasDeactivated && previous != null) {
                    buildSnackbar(
                        message = "Concepto desactivado",
                        actionLabel = "Deshacer",
                        undoAction = UndoAction.ReactivateConcepto(previous),
                    )
                } else {
                    buildSnackbar("Concepto actualizado")
                }
                reloadConceptosAndData(event)
            } catch (e: ValidationException) {
                val msg = e.message ?: "Datos de concepto inválidos"
                if (onError != null) onError(msg) else showMessage(msg)
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo actualizar el concepto"
                if (onError != null) onError(msg) else showMessage(msg)
            }
        }
    }

    fun swapConceptoOrder(idA: Long, idB: Long) {
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.swapConceptoOrder(idA, idB)
                }
                reloadConceptosAndData(null)
            } catch (e: Exception) {
                showMessage(e.message ?: "No se pudo reordenar")
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) = preferencesRepository.setThemeMode(mode)

    fun updateUseDynamicColor(enabled: Boolean) = preferencesRepository.setUseDynamicColor(enabled)

    fun updatePalette(palette: AppPalette) = preferencesRepository.setPalette(palette)

    fun updateOledDarkBackground(enabled: Boolean) = preferencesRepository.setOledDarkBackground(enabled)

    fun updateCardStyle(style: CardStyle) = preferencesRepository.setCardStyle(style)

    fun updateMotionSpeed(speed: MotionSpeed) = preferencesRepository.setMotionSpeed(speed)

    fun updateHapticsEnabled(enabled: Boolean) = preferencesRepository.setHapticsEnabled(enabled)

    fun updateShowChartAverageLine(show: Boolean) = preferencesRepository.setShowChartAverageLine(show)

    fun updateCurrencySymbol(raw: String): Boolean = try {
        preferencesRepository.setCurrencySymbol(raw)
        showMessage("Moneda actualizada")
        true
    } catch (e: ValidationException) {
        showMessage(e.message ?: "Símbolo de moneda inválido")
        false
    }

    fun updateListDensity(density: ListDensity) = preferencesRepository.setListDensity(density)

    fun updateStartupTab(tab: StartupTab) = preferencesRepository.setStartupTab(tab)

    fun updateStartupFilter(filter: StartupFilter) = preferencesRepository.setStartupFilter(filter)

    fun toggleFavoriteState(estado: Estado) {
        val current = LinkedHashSet(_uiState.value.preferences.favoriteStates)
        if (estado in current) {
            if (current.size <= 1) {
                showMessage("Debe quedar al menos un estado favorito")
                return
            }
            current.remove(estado)
        } else {
            current.add(estado)
        }
        try {
            preferencesRepository.setFavoriteStates(current)
        } catch (e: ValidationException) {
            showMessage(e.message ?: "No se pudo actualizar favoritos")
        }
    }

    fun updateShowAdvancedFields(show: Boolean) = preferencesRepository.setShowAdvancedFields(show)

    fun updateShowNonArbitratedDefault(show: Boolean) {
        preferencesRepository.setShowNonArbitratedDefault(show)
        _uiState.update { state ->
            state.copy(
                showNonArbitrated = show,
                estadoFilter = if (!show && state.estadoFilter != Estado.ARBITRADO) null else state.estadoFilter,
            )
        }
        reloadJornadasListOnly()
    }

    fun previewImport(
        sourceType: ImportSourceType,
        sourceName: String,
        inputStream: InputStream,
    ) {
        scope.launch {
            try {
                val preview = withContext(ioDispatcher) {
                    inputStream.use { stream ->
                        when (sourceType) {
                            ImportSourceType.JSON -> importCoordinator.previewJson(sourceName, stream)
                            ImportSourceType.XLSX -> importCoordinator.previewXlsx(sourceName, stream)
                            ImportSourceType.SQLITE_DB -> importCoordinator.previewDatabase(sourceName, stream)
                        }
                    }
                }
                _uiState.update { it.copy(pendingImportPreview = preview, isImportBusy = false) }
            } catch (e: Exception) {
                showMessage(e.message ?: "No se pudo analizar el archivo")
            }
        }
    }

    fun previewLocalBackup(backupFile: File) {
        scope.launch {
            try {
                val preview = withContext(ioDispatcher) {
                    FileInputStream(backupFile).use { stream ->
                        importCoordinator.previewDatabase(backupFile.name, stream)
                    }
                }
                _uiState.update { it.copy(pendingImportPreview = preview, isImportBusy = false) }
            } catch (e: Exception) {
                showMessage(e.message ?: "No se pudo leer el respaldo local")
            }
        }
    }

    fun dismissImportPreview() {
        val current = _uiState.value.pendingImportPreview
        _uiState.update { it.copy(pendingImportPreview = null, isImportBusy = false) }
        if (current is ImportPreview.DatabasePreview) {
            scope.launch(ioDispatcher) {
                val tempFile = current.details.tempFile
                tempFile.delete()
                File("${tempFile.absolutePath}-wal").delete()
                File("${tempFile.absolutePath}-shm").delete()
            }
        }
    }

    fun confirmBundleImport(mode: ImportMode) {
        val state = _uiState.value
        if (state.isImportBusy) return
        val preview = state.pendingImportPreview as? ImportPreview.BundlePreview ?: return
        _uiState.update { it.copy(isImportBusy = true) }
        scope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    importCoordinator.applyBundle(preview, mode)
                }
                _uiState.update {
                    it.copy(
                        pendingImportPreview = null,
                        isImportBusy = false,
                        snackbarEvent = buildSnackbar(
                            "Importadas ${result.insertedJornadas} jornadas" +
                                if (result.skippedDuplicates > 0) " (${result.skippedDuplicates} duplicadas omitidas)" else "",
                        ),
                    )
                }
                reloadAll()
            } catch (e: Exception) {
                _uiState.update { it.copy(isImportBusy = false) }
                showMessage(e.message ?: "Error al importar datos")
            }
        }
    }

    fun confirmDatabaseRestore() {
        val state = _uiState.value
        if (state.isImportBusy) return
        val preview = state.pendingImportPreview as? ImportPreview.DatabasePreview ?: return
        _uiState.update { it.copy(isImportBusy = true) }
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    importCoordinator.applyDatabaseRestore(preview)
                }
                _uiState.update {
                    it.copy(
                        pendingImportPreview = null,
                        isImportBusy = false,
                        detailJornadaId = null,
                        editorTarget = null,
                        snackbarEvent = buildSnackbar("Base de datos restaurada (respaldo local creado)"),
                    )
                }
                reloadAll()
            } catch (e: Exception) {
                _uiState.update { it.copy(isImportBusy = false) }
                showMessage(e.message ?: "Error al restaurar la base de datos")
            }
        }
    }

    fun restoreLocalBackup(backupFile: File) {
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    val preview = FileInputStream(backupFile).use { stream ->
                        importCoordinator.previewDatabase(backupFile.name, stream)
                    }
                    importCoordinator.applyDatabaseRestore(preview)
                }
                _uiState.update {
                    it.copy(
                        detailJornadaId = null,
                        editorTarget = null,
                        snackbarEvent = buildSnackbar("Respaldo restaurado: ${backupFile.name}"),
                    )
                }
                reloadAll()
            } catch (e: Exception) {
                showMessage(e.message ?: "Error al restaurar el respaldo")
            }
        }
    }

    fun refreshBackups() {
        scope.launch {
            val backups = withContext(ioDispatcher) { backupManager.listLocalBackups() }
            _uiState.update { it.copy(localBackups = backups) }
        }
    }

    fun buildCurrentPeriodExportRequest(): ExportRequest {
        val state = _uiState.value
        val filter = state.periodFilter
        return ExportRequest(
            filter = filter,
            prefijo = null,
            etiquetaPeriodo = ExportNaming.suggestPeriodLabel(filter),
            currencySymbol = state.preferences.currencySymbol,
        )
    }

    suspend fun generateExportBytes(
        format: ExportFormat,
        request: ExportRequest,
    ): ByteArray = withContext(ioDispatcher) {
        val jornadas = repository.listJornadas(request.filter, ascending = true)
        val stats = StatsCalculator.compute(jornadas)
        when (format) {
            ExportFormat.JSON -> JsonCodec.encode(jornadas).toByteArray(StandardCharsets.UTF_8)
            ExportFormat.MARKDOWN -> MarkdownExporter.render(
                jornadas = jornadas,
                stats = stats,
                filter = request.filter,
                currencySymbol = request.currencySymbol,
            ).toByteArray(StandardCharsets.UTF_8)
            ExportFormat.XLSX -> {
                val out = ByteArrayOutputStream()
                XlsxExporter.export(jornadas, stats, request.currencySymbol, out)
                out.toByteArray()
            }
            ExportFormat.PDF -> HtmlReportRenderer.render(
                jornadas = jornadas,
                stats = stats,
                filter = request.filter,
                currencySymbol = request.currencySymbol,
            ).toByteArray(StandardCharsets.UTF_8)
            ExportFormat.DB -> {
                val temp = File.createTempFile("arbitraje_export_", ".db", backupManager.exportCacheDir.apply { mkdirs() })
                try {
                    backupManager.exportDatabaseTo(temp)
                    temp.readBytes()
                } finally {
                    temp.delete()
                }
            }
        }
    }

    suspend fun writeExportToFile(
        format: ExportFormat,
        request: ExportRequest,
        destFile: File,
    ): File = withContext(ioDispatcher) {
        if (format == ExportFormat.DB) {
            backupManager.exportDatabaseTo(destFile)
            return@withContext destFile
        }
        val bytes = generateExportBytes(format, request)
        ExportNaming.writeAtomically(destFile) { out ->
            out.write(bytes)
        }
        destFile
    }

    suspend fun renderHtmlReport(request: ExportRequest): String = withContext(ioDispatcher) {
        val jornadas = repository.listJornadas(request.filter, ascending = true)
        val stats = StatsCalculator.compute(jornadas)
        HtmlReportRenderer.render(
            jornadas = jornadas,
            stats = stats,
            filter = request.filter,
            currencySymbol = request.currencySymbol,
        )
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarEvent = buildSnackbar(message)) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarEvent = null) }
    }

    fun performUndo(action: UndoAction) {
        when (action) {
            is UndoAction.RestoreJornada -> {
                scope.launch {
                    try {
                        withContext(ioDispatcher) {
                            repository.restoreJornada(action.jornada)
                        }
                        _uiState.update {
                            it.copy(snackbarEvent = buildSnackbar("Jornada restaurada"))
                        }
                        reloadAll()
                    } catch (e: Exception) {
                        showMessage(e.message ?: "No se pudo restaurar la jornada")
                    }
                }
            }
            is UndoAction.RestoreFilters -> {
                _uiState.update {
                    it.copy(
                        periodMode = action.periodMode,
                        customFrom = action.customFrom,
                        customTo = action.customTo,
                        estadoFilter = action.estadoFilter,
                        notaQuery = action.notaQuery,
                        showNonArbitrated = action.showNonArbitrated,
                        snackbarEvent = null,
                    )
                }
                reloadJornadasAndStats()
            }
            is UndoAction.ReactivateConcepto -> {
                val c = action.concepto
                scope.launch {
                    try {
                        withContext(ioDispatcher) {
                            repository.updateConcepto(c.id, c.nombre, c.defaultMonto, true, c.aliases)
                        }
                        reloadConceptosAndData(buildSnackbar("Concepto reactivado"))
                    } catch (e: Exception) {
                        showMessage(e.message ?: "No se pudo reactivar el concepto")
                    }
                }
            }
        }
    }

    private fun buildSnackbar(
        message: String,
        actionLabel: String? = null,
        undoAction: UndoAction? = null,
    ): SnackbarEvent = SnackbarEvent(
        id = snackbarIdCounter.incrementAndGet(),
        message = message,
        actionLabel = actionLabel,
        undoAction = undoAction,
    )

    fun reloadAll() {
        reloadJob?.cancel()
        listReloadJob?.cancel()
        reloadJob = scope.launch {
            val state = _uiState.value
            val loaded = withContext(ioDispatcher) {
                val data = loadFilteredData(state)
                val conceptos = repository.listConceptos(onlyActive = false)
                val totalCount = repository.countAllJornadas()
                val backups = backupManager.listLocalBackups()
                val lastArbitrated = repository
                    .listJornadas(JornadaFilter(estado = Estado.ARBITRADO), ascending = false)
                    .firstOrNull()
                LoadedSnapshot(data, conceptos, totalCount, backups, lastArbitrated)
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    jornadas = loaded.data.jornadas,
                    jornadasSummary = loaded.data.jornadasSummary,
                    periodJornadas = loaded.data.periodJornadas,
                    stats = loaded.data.stats,
                    sixMonthAverageNeto = loaded.data.sixMonthAverageNeto,
                    previousPeriodComparison = loaded.data.previousPeriodComparison,
                    conceptos = loaded.conceptos,
                    totalJornadasInDb = loaded.totalCount,
                    localBackups = loaded.backups,
                    lastArbitratedJornada = loaded.lastArbitrated,
                )
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    private fun reloadJornadasListOnly(debounceMs: Long = 0L) {
        listReloadJob?.cancel()
        listReloadJob = scope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            val filter = _uiState.value.activeFilter
            val (jornadasDesc, jornadasSummary) = withContext(ioDispatcher) {
                val list = repository.listJornadas(filter, ascending = false)
                val summary = StatsCalculator.summarize(StatsCalculator.filterValidMonetary(list))
                list to summary
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    jornadas = jornadasDesc,
                    jornadasSummary = jornadasSummary,
                )
            }
        }
    }

    private fun reloadJornadasAndStats() {
        reloadJob?.cancel()
        listReloadJob?.cancel()
        reloadJob = scope.launch {
            val state = _uiState.value
            val data = withContext(ioDispatcher) { loadFilteredData(state) }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    jornadas = data.jornadas,
                    jornadasSummary = data.jornadasSummary,
                    periodJornadas = data.periodJornadas,
                    stats = data.stats,
                    sixMonthAverageNeto = data.sixMonthAverageNeto,
                    previousPeriodComparison = data.previousPeriodComparison,
                )
            }
        }
    }

    private fun reloadConceptosAndData(event: SnackbarEvent?) {
        reloadJob?.cancel()
        listReloadJob?.cancel()
        reloadJob = scope.launch {
            val state = _uiState.value
            val (data, conceptos, lastArbitrated) = withContext(ioDispatcher) {
                val loadedData = loadFilteredData(state)
                val conceptosList = repository.listConceptos(onlyActive = false)
                val lastArb = repository
                    .listJornadas(JornadaFilter(estado = Estado.ARBITRADO), ascending = false)
                    .firstOrNull()
                Triple(loadedData, conceptosList, lastArb)
            }
            _uiState.update {
                it.copy(
                    jornadas = data.jornadas,
                    jornadasSummary = data.jornadasSummary,
                    periodJornadas = data.periodJornadas,
                    stats = data.stats,
                    sixMonthAverageNeto = data.sixMonthAverageNeto,
                    previousPeriodComparison = data.previousPeriodComparison,
                    conceptos = conceptos,
                    lastArbitratedJornada = lastArbitrated,
                    snackbarEvent = event ?: it.snackbarEvent,
                )
            }
        }
    }

    private fun loadFilteredData(state: MainUiState): FilteredData {
        val activeFilter = state.activeFilter
        val periodFilter = state.periodFilter
        val jornadasDesc = repository.listJornadas(activeFilter, ascending = false)
        val jornadasSummary = StatsCalculator.summarize(StatsCalculator.filterValidMonetary(jornadasDesc))
        val periodJornadas = if (activeFilter == periodFilter) {
            jornadasDesc
        } else {
            repository.listJornadas(periodFilter, ascending = false)
        }
        val stats = StatsCalculator.compute(periodJornadas)
        val (sixMonthAvg, previousComparison) = when (state.periodMode) {
            PeriodFilterMode.CURRENT_MONTH -> computeMonthlyHistoryComparisons(state.selectedYear, state.selectedMonth)
            PeriodFilterMode.CURRENT_YEAR -> null to computePreviousYearComparison(state.selectedYear)
            PeriodFilterMode.CUSTOM_RANGE,
            PeriodFilterMode.ALL,
            -> null to null
        }
        return FilteredData(
            jornadas = jornadasDesc,
            jornadasSummary = jornadasSummary,
            periodJornadas = periodJornadas,
            stats = stats,
            sixMonthAverageNeto = sixMonthAvg,
            previousPeriodComparison = previousComparison,
        )
    }

    private fun computeMonthlyHistoryComparisons(
        year: Int,
        month: Int,
    ): Pair<Int?, PreviousPeriodComparison?> {
        val selectedYm = YearMonth.of(year, month)
        val fromYm = selectedYm.minusMonths(6)
        val prevYm = selectedYm.minusMonths(1)
        val history = repository.listJornadas(
            JornadaFilter(
                fechaDesde = fromYm.atDay(1).toString(),
                fechaHasta = prevYm.atEndOfMonth().toString(),
                estado = Estado.ARBITRADO,
            ),
            ascending = true,
        )
        val monthly = StatsCalculator.byMonth(StatsCalculator.filterValidMonetary(history))
        if (monthly.isEmpty()) return null to null
        val sixMonthAvg = (monthly.sumOf { it.neto }.toDouble() / monthly.size.toDouble()).roundToInt()
        val prevPeriodKey = prevYm.toString()
        val prevMonthRow = monthly.firstOrNull { it.periodo == prevPeriodKey }
        val prevComparison = prevMonthRow
            ?.takeIf { it.neto > 0 }
            ?.let {
                PreviousPeriodComparison(
                    label = UiFormatters.formatPeriodShort(prevPeriodKey),
                    previousNeto = it.neto,
                )
            }
        return sixMonthAvg to prevComparison
    }

    private fun computePreviousYearComparison(year: Int): PreviousPeriodComparison? {
        val prevYear = year - 1
        val prevJornadas = repository.listJornadas(
            JornadaFilter(
                fechaDesde = String.format(Locale.ROOT, "%04d-01-01", prevYear),
                fechaHasta = String.format(Locale.ROOT, "%04d-12-31", prevYear),
                estado = Estado.ARBITRADO,
            ),
            ascending = true,
        )
        val prevSummary = StatsCalculator.summarize(StatsCalculator.filterValidMonetary(prevJornadas))
        if (prevSummary.jornadas == 0 || prevSummary.neto <= 0) return null
        return PreviousPeriodComparison(
            label = prevYear.toString(),
            previousNeto = prevSummary.neto,
        )
    }

    private fun mapStartupTab(tab: StartupTab): AppTab = when (tab) {
        StartupTab.JORNADAS -> AppTab.JORNADAS
        StartupTab.STATS -> AppTab.STATS
    }

    private fun mapStartupFilter(filter: StartupFilter): PeriodFilterMode = when (filter) {
        StartupFilter.CURRENT_MONTH -> PeriodFilterMode.CURRENT_MONTH
        StartupFilter.CURRENT_YEAR -> PeriodFilterMode.CURRENT_YEAR
        StartupFilter.ALL -> PeriodFilterMode.ALL
    }

    private data class FilteredData(
        val jornadas: List<Jornada>,
        val jornadasSummary: StatsSummary,
        val periodJornadas: List<Jornada>,
        val stats: StatsSnapshot,
        val sixMonthAverageNeto: Int?,
        val previousPeriodComparison: PreviousPeriodComparison?,
    )

    private data class LoadedSnapshot(
        val data: FilteredData,
        val conceptos: List<dev.eybad.arbitraje.domain.ConceptoDescuento>,
        val totalCount: Int,
        val backups: List<dev.eybad.arbitraje.data.db.LocalBackupInfo>,
        val lastArbitrated: Jornada?,
    )

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 200L
    }
}
