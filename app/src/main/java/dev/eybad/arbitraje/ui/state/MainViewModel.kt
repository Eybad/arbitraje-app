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
import dev.eybad.arbitraje.data.prefs.AppPreferences
import dev.eybad.arbitraje.data.prefs.AppTab
import dev.eybad.arbitraje.data.prefs.ListDensity
import dev.eybad.arbitraje.data.prefs.PreferencesRepository
import dev.eybad.arbitraje.data.prefs.StartupFilter
import dev.eybad.arbitraje.data.prefs.StartupTab
import dev.eybad.arbitraje.data.prefs.TabLayoutMode
import dev.eybad.arbitraje.data.prefs.ThemeMode
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaDraft
import dev.eybad.arbitraje.domain.StatsCalculator
import dev.eybad.arbitraje.domain.ValidationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
                    current.copy(
                        preferences = prefs,
                        activeTab = resolveValidTab(current.activeTab, prefs),
                    )
                }
            }
        }

        reloadAll()
    }

    fun todayIso(): String = LocalDate.now(clock).toString()

    fun yesterdayIso(): String = LocalDate.now(clock).minusDays(1).toString()

    fun selectTab(tab: AppTab) {
        _uiState.update { state ->
            state.copy(activeTab = resolveValidTab(tab, state.preferences))
        }
    }

    fun handleBack(): Boolean {
        val state = _uiState.value
        if (state.pendingImportPreview != null) {
            dismissImportPreview()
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
        if (state.showConceptosScreen) {
            closeConceptos()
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
        _uiState.update { it.copy(periodMode = mode) }
        reloadJornadasAndStats()
    }

    fun stepPeriod(delta: Int) {
        if (delta == 0) return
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
        reloadJornadasAndStats()
    }

    fun setNotaQuery(query: String) {
        _uiState.update { it.copy(notaQuery = query) }
        reloadJornadasAndStats()
    }

    fun toggleShowNonArbitrated() {
        _uiState.update { state ->
            val next = !state.showNonArbitrated
            state.copy(
                showNonArbitrated = next,
                estadoFilter = if (!next) null else state.estadoFilter,
            )
        }
        reloadJornadasAndStats()
    }

    fun clearFilters() {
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
                showNonArbitrated = true,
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
        val cached = _uiState.value.jornadas.firstOrNull { it.id == jornadaId }
            ?: _uiState.value.stats.mejoresJornadas.firstOrNull { it.id == jornadaId }
        return cached ?: repository.getJornadaById(jornadaId)
    }

    fun saveJornada(
        editId: Long?,
        draft: JornadaDraft,
        onError: (String) -> Unit = {},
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
                        snackbarMessage = if (editId == null) "Jornada registrada" else "Jornada actualizada",
                    )
                }
                reloadAll()
            } catch (e: ValidationException) {
                val msg = e.message ?: "Datos inválidos"
                onError(msg)
                showMessage(msg)
            } catch (e: IllegalArgumentException) {
                val msg = e.message ?: "No se pudo guardar la jornada"
                onError(msg)
                showMessage(msg)
            }
        }
    }

    fun deleteJornada(id: Long) {
        scope.launch {
            try {
                val deleted = withContext(ioDispatcher) {
                    backupManager.createLocalBackup()
                    repository.deleteJornada(id)
                }
                _uiState.update {
                    it.copy(
                        detailJornadaId = if (it.detailJornadaId == id) null else it.detailJornadaId,
                        snackbarMessage = if (deleted) {
                            "Jornada eliminada (respaldo local creado)"
                        } else {
                            "No se encontró la jornada"
                        },
                    )
                }
                reloadAll()
            } catch (e: Exception) {
                showMessage(e.message ?: "Error al eliminar la jornada")
            }
        }
    }

    fun openConceptos() {
        _uiState.update { it.copy(showConceptosScreen = true) }
    }

    fun closeConceptos() {
        _uiState.update { it.copy(showConceptosScreen = false) }
    }

    fun createConcepto(
        nombre: String,
        defaultMonto: Int,
        aliases: String?,
        onError: (String) -> Unit = {},
    ) {
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.createConcepto(nombre, defaultMonto, aliases)
                }
                reloadConceptosAndData("Concepto creado")
            } catch (e: ValidationException) {
                val msg = e.message ?: "Datos de concepto inválidos"
                onError(msg)
                showMessage(msg)
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo crear el concepto"
                onError(msg)
                showMessage(msg)
            }
        }
    }

    fun updateConcepto(
        id: Long,
        nombre: String,
        defaultMonto: Int,
        activo: Boolean,
        aliases: String?,
        onError: (String) -> Unit = {},
    ) {
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repository.updateConcepto(id, nombre, defaultMonto, activo, aliases)
                }
                reloadConceptosAndData("Concepto actualizado")
            } catch (e: ValidationException) {
                val msg = e.message ?: "Datos de concepto inválidos"
                onError(msg)
                showMessage(msg)
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo actualizar el concepto"
                onError(msg)
                showMessage(msg)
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

    fun updateCurrencySymbol(raw: String): Boolean = try {
        preferencesRepository.setCurrencySymbol(raw)
        true
    } catch (e: ValidationException) {
        showMessage(e.message ?: "Símbolo de moneda inválido")
        false
    }

    fun updateListDensity(density: ListDensity) = preferencesRepository.setListDensity(density)

    fun updateTabLayout(layout: TabLayoutMode) = preferencesRepository.setTabLayout(layout)

    fun moveTabOrder(index: Int, delta: Int) {
        val current = _uiState.value.preferences.tabOrder.toMutableList()
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val item = current.removeAt(index)
        current.add(target, item)
        preferencesRepository.setTabOrder(current)
    }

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
        _uiState.update { it.copy(showNonArbitrated = show) }
        reloadJornadasAndStats()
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
                _uiState.update { it.copy(pendingImportPreview = preview) }
            } catch (e: Exception) {
                showMessage(e.message ?: "No se pudo analizar el archivo")
            }
        }
    }

    fun dismissImportPreview() {
        val current = _uiState.value.pendingImportPreview
        if (current is ImportPreview.DatabasePreview) {
            current.details.tempFile.delete()
        }
        _uiState.update { it.copy(pendingImportPreview = null) }
    }

    fun confirmBundleImport(mode: ImportMode) {
        val preview = _uiState.value.pendingImportPreview as? ImportPreview.BundlePreview ?: return
        scope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    importCoordinator.applyBundle(preview, mode)
                }
                _uiState.update {
                    it.copy(
                        pendingImportPreview = null,
                        snackbarMessage = "Importadas ${result.insertedJornadas} jornadas" +
                            if (result.skippedDuplicates > 0) " (${result.skippedDuplicates} duplicadas omitidas)" else "",
                    )
                }
                reloadAll()
            } catch (e: Exception) {
                showMessage(e.message ?: "Error al importar datos")
            }
        }
    }

    fun confirmDatabaseRestore() {
        val preview = _uiState.value.pendingImportPreview as? ImportPreview.DatabasePreview ?: return
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    importCoordinator.applyDatabaseRestore(preview)
                }
                _uiState.update {
                    it.copy(
                        pendingImportPreview = null,
                        detailJornadaId = null,
                        editorTarget = null,
                        snackbarMessage = "Base de datos restaurada (respaldo local creado)",
                    )
                }
                reloadAll()
            } catch (e: Exception) {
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
                        snackbarMessage = "Respaldo restaurado: ${backupFile.name}",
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
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun reloadAll() {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            val filter = _uiState.value.activeFilter
            val loaded = withContext(ioDispatcher) {
                val jornadasDesc = repository.listJornadas(filter, ascending = false)
                val stats = StatsCalculator.compute(jornadasDesc)
                val conceptos = repository.listConceptos(onlyActive = false)
                val totalCount = repository.countAllJornadas()
                val backups = backupManager.listLocalBackups()
                LoadedSnapshot(jornadasDesc, stats, conceptos, totalCount, backups)
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    jornadas = loaded.jornadas,
                    stats = loaded.stats,
                    conceptos = loaded.conceptos,
                    totalJornadasInDb = loaded.totalCount,
                    localBackups = loaded.backups,
                )
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    private fun reloadJornadasAndStats() {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            val filter = _uiState.value.activeFilter
            val (jornadasDesc, stats) = withContext(ioDispatcher) {
                val list = repository.listJornadas(filter, ascending = false)
                list to StatsCalculator.compute(list)
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    jornadas = jornadasDesc,
                    stats = stats,
                )
            }
        }
    }

    private fun reloadConceptosAndData(message: String?) {
        scope.launch {
            val filter = _uiState.value.activeFilter
            val (jornadasDesc, stats, conceptos) = withContext(ioDispatcher) {
                val list = repository.listJornadas(filter, ascending = false)
                Triple(list, StatsCalculator.compute(list), repository.listConceptos(onlyActive = false))
            }
            _uiState.update {
                it.copy(
                    jornadas = jornadasDesc,
                    stats = stats,
                    conceptos = conceptos,
                    snackbarMessage = message ?: it.snackbarMessage,
                )
            }
        }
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

    private fun resolveValidTab(tab: AppTab, prefs: AppPreferences): AppTab {
        val allowed = prefs.tabOrder
        if (tab in allowed) return tab
        return when {
            tab == AppTab.DATA_SETTINGS && AppTab.SETTINGS in allowed -> AppTab.SETTINGS
            (tab == AppTab.DATA || tab == AppTab.SETTINGS) && AppTab.DATA_SETTINGS in allowed -> AppTab.DATA_SETTINGS
            else -> allowed.firstOrNull() ?: AppTab.JORNADAS
        }
    }

    private data class LoadedSnapshot(
        val jornadas: List<Jornada>,
        val stats: dev.eybad.arbitraje.domain.StatsSnapshot,
        val conceptos: List<dev.eybad.arbitraje.domain.ConceptoDescuento>,
        val totalCount: Int,
        val backups: List<dev.eybad.arbitraje.data.db.LocalBackupInfo>,
    )
}
