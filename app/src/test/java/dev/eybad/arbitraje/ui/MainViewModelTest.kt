package dev.eybad.arbitraje.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.eybad.arbitraje.data.db.ArbitrajeDatabaseHelper
import dev.eybad.arbitraje.data.db.ArbitrajeRepository
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.data.io.ImportCoordinator
import dev.eybad.arbitraje.data.io.SqliteDbRestorer
import dev.eybad.arbitraje.data.prefs.AppTab
import dev.eybad.arbitraje.data.prefs.PreferencesRepository
import dev.eybad.arbitraje.data.prefs.StartupFilter
import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.DescuentoDraft
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.JornadaDraft
import dev.eybad.arbitraje.ui.state.JornadaEditorTarget
import dev.eybad.arbitraje.ui.state.MainViewModel
import dev.eybad.arbitraje.ui.state.PeriodFilterMode
import dev.eybad.arbitraje.ui.state.SettingsDestination
import dev.eybad.arbitraje.ui.state.UndoAction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MainViewModelTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2026-05-15T12:00:00Z"),
        ZoneOffset.UTC,
    )

    private data class TestHarness(
        val helper: ArbitrajeDatabaseHelper,
        val repository: ArbitrajeRepository,
        val backupManager: BackupManager,
        val prefsRepository: PreferencesRepository,
        val viewModel: MainViewModel,
    ) {
        fun close() {
            viewModel.close()
            repository.close()
        }
    }

    private fun createHarness(
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        startupFilter: StartupFilter = StartupFilter.CURRENT_MONTH,
        seed: (ArbitrajeRepository) -> Unit = {},
    ): TestHarness {
        val dbName = "test_vm_${UUID.randomUUID()}.db"
        val helper = ArbitrajeDatabaseHelper(context, dbName)
        val repository = ArbitrajeRepository(helper)
        val backupManager = BackupManager(context, helper)
        backupManager.backupsDir.deleteRecursively()
        val prefsRepository = PreferencesRepository(context)
        prefsRepository.resetDefaults()
        prefsRepository.setStartupFilter(startupFilter)
        seed(repository)

        val restorer = SqliteDbRestorer(context, dbName)
        val importCoordinator = ImportCoordinator(
            repository = repository,
            backupManager = backupManager,
            dbRestorer = restorer,
            onDatabaseReplaced = {},
        )
        val viewModel = MainViewModel(
            repository = repository,
            backupManager = backupManager,
            preferencesRepository = prefsRepository,
            importCoordinator = importCoordinator,
            mainDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            clock = fixedClock,
        )
        return TestHarness(helper, repository, backupManager, prefsRepository, viewModel)
    }

    @Test
    fun initialLoadRespectsStartupFilterCurrentMonth() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(
            dispatcher = dispatcher,
            startupFilter = StartupFilter.CURRENT_MONTH,
            seed = { repo ->
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-10",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 200,
                        nota = "Mayo",
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-04-20",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 1.0,
                        bruto = 100,
                        nota = "Abril",
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()

            val state = harness.viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals(PeriodFilterMode.CURRENT_MONTH, state.periodMode)
            assertEquals(2026, state.selectedYear)
            assertEquals(5, state.selectedMonth)
            assertEquals(1, state.jornadas.size)
            assertEquals("2026-05-10", state.jornadas.first().fecha)
            assertEquals(2, state.totalJornadasInDb)
            assertEquals(200, state.stats.resumen.neto)

            harness.viewModel.setPeriodMode(PeriodFilterMode.ALL)
            advanceUntilIdle()
            assertEquals(2, harness.viewModel.uiState.value.jornadas.size)
            assertEquals(300, harness.viewModel.uiState.value.stats.resumen.neto)
        } finally {
            harness.close()
        }
    }

    @Test
    fun fastCreateWithDefaultDescuentosUpdatesJornadasAndStats() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher = dispatcher)
        try {
            advanceUntilIdle()
            val asesoria = harness.viewModel.uiState.value.conceptos
                .first { it.nombre == "Asesoría" }
            assertEquals(10, asesoria.defaultMonto)

            harness.viewModel.openCreateEditor()
            harness.viewModel.saveJornada(
                editId = null,
                draft = JornadaDraft(
                    fecha = harness.viewModel.todayIso(),
                    estado = Estado.ARBITRADO,
                    partidosTotal = 2.5,
                    bruto = 200,
                    nota = "Liga Municipal",
                    descuentos = listOf(
                        DescuentoDraft(conceptoId = asesoria.id, monto = asesoria.defaultMonto),
                    ),
                ),
            )
            advanceUntilIdle()

            val state = harness.viewModel.uiState.value
            assertNull(state.editorTarget)
            assertEquals(1, state.jornadas.size)
            val created = state.jornadas.first()
            assertEquals("2026-05-15", created.fecha)
            assertEquals(200, created.bruto)
            assertEquals(10, created.totalDescuentos)
            assertEquals(190, created.neto)
            assertEquals(1, state.stats.resumen.jornadas)
            assertEquals(190, state.stats.resumen.neto)
            assertEquals(10, state.stats.resumen.descuentos)
        } finally {
            harness.close()
        }
    }

    @Test
    fun editingArbitradoToLluviaClearsDescuentosAndBrutoAtomically() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var createdId = 0L
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                val asesoria = repo.listConceptos().first { it.nombre == "Asesoría" }
                createdId = repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-12",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 180,
                        descuentos = listOf(
                            DescuentoDraft(conceptoId = asesoria.id, monto = 10),
                        ),
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            assertEquals(170, harness.viewModel.uiState.value.stats.resumen.neto)

            harness.viewModel.openEditEditor(createdId)
            harness.viewModel.saveJornada(
                editId = createdId,
                draft = JornadaDraft(
                    fecha = "2026-05-12",
                    estado = Estado.LLUVIA,
                    partidosTotal = null,
                    bruto = null,
                    nota = "Suspendido por lluvia",
                    descuentos = emptyList(),
                ),
            )
            advanceUntilIdle()

            val state = harness.viewModel.uiState.value
            val updated = state.jornadas.first { it.id == createdId }
            assertEquals(Estado.LLUVIA, updated.estado)
            assertNull(updated.bruto)
            assertTrue(updated.descuentos.isEmpty())
            assertEquals(0, state.stats.resumen.jornadas)
            assertEquals(0, state.stats.resumen.neto)

            val reloaded = harness.repository.getJornadaById(createdId)!!
            assertEquals(Estado.LLUVIA, reloaded.estado)
            assertNull(reloaded.bruto)
            assertTrue(reloaded.descuentos.isEmpty())
        } finally {
            harness.close()
        }
    }

    @Test
    fun deletingJornadaCreatesLocalBackupAndRemovesJornada() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var createdId = 0L
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                createdId = repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-14",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 1.0,
                        bruto = 120,
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            assertEquals(0, harness.viewModel.uiState.value.localBackups.size)
            assertEquals(1, harness.viewModel.uiState.value.jornadas.size)

            harness.viewModel.openDetail(createdId)
            harness.viewModel.deleteJornada(createdId)
            advanceUntilIdle()

            val state = harness.viewModel.uiState.value
            assertNull(state.detailJornadaId)
            assertTrue(state.jornadas.isEmpty())
            assertEquals(0, state.totalJornadasInDb)
            assertEquals(1, state.localBackups.size)
            assertTrue(state.localBackups.first().file.isFile)
        } finally {
            harness.close()
        }
    }

    @Test
    fun handleBackFollowsExactPriorityOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher = dispatcher)
        try {
            advanceUntilIdle()
            harness.viewModel.selectTab(AppTab.STATS)
            harness.viewModel.openConceptos()
            harness.viewModel.openCreateEditor()
            harness.viewModel.openDetail(99L)

            assertTrue(harness.viewModel.handleBack())
            assertNull(harness.viewModel.uiState.value.detailJornadaId)

            assertTrue(harness.viewModel.handleBack())
            assertNull(harness.viewModel.uiState.value.editorTarget)

            assertTrue(harness.viewModel.handleBack())
            assertFalse(harness.viewModel.uiState.value.showConceptosScreen)
            assertEquals(SettingsDestination.ROOT, harness.viewModel.uiState.value.settingsDestination)

            assertTrue(harness.viewModel.handleBack())
            assertNull(harness.viewModel.uiState.value.settingsDestination)

            assertTrue(harness.viewModel.handleBack())
            assertEquals(AppTab.JORNADAS, harness.viewModel.uiState.value.activeTab)

            assertFalse(harness.viewModel.handleBack())
        } finally {
            harness.close()
        }
    }

    @Test
    fun secondaryFiltersApplyToJornadasWithoutPollutingPeriodStats() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-10",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 200,
                        nota = "Final",
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-11",
                        estado = Estado.LLUVIA,
                        nota = "Lluvia fuerte",
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            harness.viewModel.setEstadoFilter(Estado.LLUVIA)
            advanceUntilIdle()

            val state = harness.viewModel.uiState.value
            assertEquals(1, state.jornadas.size)
            assertEquals(Estado.LLUVIA, state.jornadas.first().estado)
            assertEquals(0, state.jornadasSummary.neto)
            assertEquals(2, state.periodJornadas.size)
            assertEquals(200, state.stats.resumen.neto)
            assertEquals(2, state.stats.conteoPorEstado.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun sixMonthAverageAndJumpToTodayWorkAsExpected() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-10",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 200,
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-04-12",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 3.0,
                        bruto = 300,
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-03-14",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 5.0,
                        bruto = 500,
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            val state = harness.viewModel.uiState.value
            assertEquals(400, state.sixMonthAverageNeto)
            assertEquals("2026-05-10", state.lastArbitratedJornada?.fecha)

            harness.viewModel.stepPeriod(-2)
            advanceUntilIdle()
            assertEquals(3, harness.viewModel.uiState.value.selectedMonth)

            harness.viewModel.jumpToToday()
            advanceUntilIdle()
            assertEquals(2026, harness.viewModel.uiState.value.selectedYear)
            assertEquals(5, harness.viewModel.uiState.value.selectedMonth)
        } finally {
            harness.close()
        }
    }

    @Test
    fun createConceptoInvokesOnSuccessAndDoesNotEmitGhostSnackbarOnInlineError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher = dispatcher)
        try {
            advanceUntilIdle()
            var succeeded = false
            var capturedError: String? = null

            harness.viewModel.createConcepto(
                nombre = "Asesoría",
                defaultMonto = 10,
                aliases = null,
                onSuccess = { succeeded = true },
                onError = { capturedError = it },
            )
            advanceUntilIdle()
            assertFalse(succeeded)
            assertTrue(!capturedError.isNullOrBlank())
            assertNull(harness.viewModel.uiState.value.snackbarMessage)

            capturedError = null
            harness.viewModel.createConcepto(
                nombre = "Arbitraje Extra",
                defaultMonto = 15,
                aliases = "extra",
                onSuccess = { succeeded = true },
                onError = { capturedError = it },
            )
            advanceUntilIdle()
            assertTrue(succeeded)
            assertNull(capturedError)
            assertEquals("Concepto creado", harness.viewModel.uiState.value.snackbarMessage)
        } finally {
            harness.close()
        }
    }

    @Test
    fun drillDownToNonArbitratedEstadoShowsMatchesEvenWhenNonArbitratedIsOff() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-10",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 200,
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-11",
                        estado = Estado.LLUVIA,
                        nota = "Tormenta",
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            harness.viewModel.toggleShowNonArbitrated()
            advanceUntilIdle()
            assertFalse(harness.viewModel.uiState.value.showNonArbitrated)
            assertEquals(1, harness.viewModel.uiState.value.jornadas.size)

            harness.viewModel.selectTab(AppTab.STATS)
            harness.viewModel.drillDownToEstado(Estado.LLUVIA)
            advanceUntilIdle()

            val state = harness.viewModel.uiState.value
            assertEquals(AppTab.JORNADAS, state.activeTab)
            assertEquals(Estado.LLUVIA, state.estadoFilter)
            assertTrue(state.showNonArbitrated)
            assertEquals(1, state.jornadas.size)
            assertEquals(Estado.LLUVIA, state.jornadas.first().estado)
        } finally {
            harness.close()
        }
    }

    @Test
    fun undoDeleteJornadaRestoresFullRecordWithoutDuplicateBackup() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var createdId = 0L
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                val concepto = repo.listConceptos().first()
                createdId = repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-12",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 3.0,
                        rolesDetalle = "2c+1a",
                        bruto = 300,
                        certeza = Certeza.PROBABLE,
                        nota = "Final regional",
                        descuentos = listOf(
                            DescuentoDraft(
                                conceptoId = concepto.id,
                                monto = 25,
                                nota = "Cuota fija",
                            ),
                        ),
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            harness.viewModel.deleteJornada(createdId)
            advanceUntilIdle()

            val afterDelete = harness.viewModel.uiState.value
            assertEquals(0, afterDelete.totalJornadasInDb)
            val backupsAfterDelete = harness.backupManager.listLocalBackups().size
            assertEquals(1, backupsAfterDelete)
            val undoAction = afterDelete.snackbarEvent?.undoAction
            assertTrue(undoAction is UndoAction.RestoreJornada)

            harness.viewModel.performUndo(undoAction!!)
            advanceUntilIdle()

            val afterUndo = harness.viewModel.uiState.value
            assertEquals(1, afterUndo.totalJornadasInDb)
            assertEquals(backupsAfterDelete, harness.backupManager.listLocalBackups().size)
            val restored = afterUndo.jornadas.first()
            assertEquals("2026-05-12", restored.fecha)
            assertEquals(300, restored.bruto)
            assertEquals("2c+1a", restored.rolesDetalle)
            assertEquals(Certeza.PROBABLE, restored.certeza)
            assertEquals("Final regional", restored.nota)
            assertEquals(1, restored.descuentos.size)
            assertEquals(25, restored.descuentos.first().monto)
            assertEquals("Cuota fija", restored.descuentos.first().nota)
        } finally {
            harness.close()
        }
    }

    @Test
    fun undoClearFiltersAndUndoDeactivateConceptoRestorePreviousState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher = dispatcher)
        try {
            advanceUntilIdle()
            harness.viewModel.setEstadoFilter(Estado.LLUVIA)
            harness.viewModel.setNotaQuery("cancha")
            advanceUntilIdle()

            harness.viewModel.clearFilters()
            advanceUntilIdle()
            val filterUndo = harness.viewModel.uiState.value.snackbarEvent?.undoAction
            assertTrue(filterUndo is UndoAction.RestoreFilters)
            assertNull(harness.viewModel.uiState.value.estadoFilter)

            harness.viewModel.performUndo(filterUndo!!)
            advanceUntilIdle()
            assertEquals(Estado.LLUVIA, harness.viewModel.uiState.value.estadoFilter)
            assertEquals("cancha", harness.viewModel.uiState.value.notaQuery)

            val activeConcepto = harness.viewModel.uiState.value.conceptos.first { it.activo }
            harness.viewModel.updateConcepto(
                id = activeConcepto.id,
                nombre = activeConcepto.nombre,
                defaultMonto = activeConcepto.defaultMonto,
                activo = false,
                aliases = activeConcepto.aliases,
            )
            advanceUntilIdle()
            val conceptoUndo = harness.viewModel.uiState.value.snackbarEvent?.undoAction
            assertTrue(conceptoUndo is UndoAction.ReactivateConcepto)
            assertFalse(harness.viewModel.uiState.value.conceptos.first { it.id == activeConcepto.id }.activo)

            harness.viewModel.performUndo(conceptoUndo!!)
            advanceUntilIdle()
            assertTrue(harness.viewModel.uiState.value.conceptos.first { it.id == activeConcepto.id }.activo)
        } finally {
            harness.close()
        }
    }

    @Test
    fun notaQueryDebouncesReloadsAndPreservesPeriodStats() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-10",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 200,
                        nota = "Torneo Apertura",
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-11",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 1.0,
                        bruto = 100,
                        nota = "Amistoso",
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            assertEquals(2, harness.viewModel.uiState.value.jornadas.size)
            assertEquals(300, harness.viewModel.uiState.value.stats.resumen.neto)

            harness.viewModel.setNotaQuery("Tor")
            advanceTimeBy(100L)
            assertEquals(2, harness.viewModel.uiState.value.jornadas.size)

            harness.viewModel.setNotaQuery("Apertura")
            advanceUntilIdle()

            val filtered = harness.viewModel.uiState.value
            assertEquals(1, filtered.jornadas.size)
            assertEquals("Torneo Apertura", filtered.jornadas.first().nota)
            assertEquals(200, filtered.jornadasSummary.neto)
            assertEquals(300, filtered.stats.resumen.neto)

            harness.viewModel.setNotaQuery("")
            advanceUntilIdle()
            assertEquals(2, harness.viewModel.uiState.value.jornadas.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun updateConceptoWithNullErrorCallbackSurfacesErrorInSnackbar() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher = dispatcher)
        try {
            advanceUntilIdle()
            val concepto = harness.viewModel.uiState.value.conceptos.first()
            harness.viewModel.updateConcepto(
                id = concepto.id,
                nombre = "",
                defaultMonto = concepto.defaultMonto,
                activo = concepto.activo,
                aliases = concepto.aliases,
                onError = null,
            )
            advanceUntilIdle()

            assertTrue(!harness.viewModel.uiState.value.snackbarMessage.isNullOrBlank())
        } finally {
            harness.close()
        }
    }

    @Test
    fun openDuplicateEditorTargetsSourceAndClearsDetail() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(dispatcher = dispatcher)
        try {
            advanceUntilIdle()
            harness.viewModel.openDetail(42L)
            assertEquals(42L, harness.viewModel.uiState.value.detailJornadaId)

            harness.viewModel.openDuplicateEditor(42L)
            val state = harness.viewModel.uiState.value
            assertNull(state.detailJornadaId)
            assertEquals(JornadaEditorTarget.Duplicate(42L), state.editorTarget)
        } finally {
            harness.close()
        }
    }

    @Test
    fun previousPeriodComparisonComputesPreviousMonthAndPreviousYear() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val harness = createHarness(
            dispatcher = dispatcher,
            seed = { repo ->
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-05-10",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 300,
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2026-04-12",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 2.0,
                        bruto = 200,
                    ),
                )
                repo.createJornada(
                    JornadaDraft(
                        fecha = "2025-11-08",
                        estado = Estado.ARBITRADO,
                        partidosTotal = 4.0,
                        bruto = 400,
                    ),
                )
            },
        )
        try {
            advanceUntilIdle()
            val monthComp = harness.viewModel.uiState.value.previousPeriodComparison
            assertEquals("Abr", monthComp?.label)
            assertEquals(200, monthComp?.previousNeto)

            harness.viewModel.setPeriodMode(PeriodFilterMode.CURRENT_YEAR)
            advanceUntilIdle()
            val yearComp = harness.viewModel.uiState.value.previousPeriodComparison
            assertEquals("2025", yearComp?.label)
            assertEquals(400, yearComp?.previousNeto)

            harness.viewModel.setPeriodMode(PeriodFilterMode.ALL)
            advanceUntilIdle()
            assertNull(harness.viewModel.uiState.value.previousPeriodComparison)
        } finally {
            harness.close()
        }
    }
}
