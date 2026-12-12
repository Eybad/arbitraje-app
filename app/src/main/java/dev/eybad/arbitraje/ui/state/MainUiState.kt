package dev.eybad.arbitraje.ui.state

import dev.eybad.arbitraje.data.db.LocalBackupInfo
import dev.eybad.arbitraje.data.io.ImportPreview
import dev.eybad.arbitraje.data.prefs.AppPreferences
import dev.eybad.arbitraje.data.prefs.AppTab
import dev.eybad.arbitraje.domain.ConceptoDescuento
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.StatsCalculator
import dev.eybad.arbitraje.domain.StatsSnapshot
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

sealed class JornadaEditorTarget {
    data object Create : JornadaEditorTarget()
    data class Edit(val jornadaId: Long) : JornadaEditorTarget()
}

enum class PeriodFilterMode(val label: String) {
    CURRENT_MONTH("Mes"),
    CURRENT_YEAR("Año"),
    CUSTOM_RANGE("Rango"),
    ALL("Todo"),
}

data class MainUiState(
    val isLoading: Boolean = true,
    val preferences: AppPreferences = AppPreferences(),
    val activeTab: AppTab = AppTab.JORNADAS,
    val periodMode: PeriodFilterMode = PeriodFilterMode.CURRENT_MONTH,
    val selectedYear: Int = LocalDate.now().year,
    val selectedMonth: Int = LocalDate.now().monthValue,
    val customFrom: String? = null,
    val customTo: String? = null,
    val estadoFilter: Estado? = null,
    val notaQuery: String = "",
    val showNonArbitrated: Boolean = true,
    val jornadas: List<Jornada> = emptyList(),
    val stats: StatsSnapshot = StatsCalculator.compute(emptyList()),
    val conceptos: List<ConceptoDescuento> = emptyList(),
    val totalJornadasInDb: Int = 0,
    val localBackups: List<LocalBackupInfo> = emptyList(),
    val editorTarget: JornadaEditorTarget? = null,
    val detailJornadaId: Long? = null,
    val showConceptosScreen: Boolean = false,
    val pendingImportPreview: ImportPreview? = null,
    val snackbarMessage: String? = null,
) {
    val activeFilter: JornadaFilter
        get() {
            val (from, to) = when (periodMode) {
                PeriodFilterMode.CURRENT_MONTH -> {
                    val ym = YearMonth.of(selectedYear, selectedMonth)
                    ym.atDay(1).toString() to ym.atEndOfMonth().toString()
                }
                PeriodFilterMode.CURRENT_YEAR -> {
                    String.format(Locale.ROOT, "%04d-01-01", selectedYear) to
                        String.format(Locale.ROOT, "%04d-12-31", selectedYear)
                }
                PeriodFilterMode.CUSTOM_RANGE -> {
                    customFrom?.trim()?.takeIf { it.isNotEmpty() } to
                        customTo?.trim()?.takeIf { it.isNotEmpty() }
                }
                PeriodFilterMode.ALL -> null to null
            }

            val effectiveEstado = when {
                estadoFilter != null -> estadoFilter
                !showNonArbitrated -> Estado.ARBITRADO
                else -> null
            }

            return JornadaFilter(
                fechaDesde = from,
                fechaHasta = to,
                estado = effectiveEstado,
                textoNota = notaQuery.trim().takeIf { it.isNotEmpty() },
            )
        }

    val detailJornada: Jornada?
        get() {
            val id = detailJornadaId ?: return null
            return jornadas.firstOrNull { it.id == id }
                ?: stats.mejoresJornadas.firstOrNull { it.id == id }
        }

    val periodDisplayLabel: String
        get() = when (periodMode) {
            PeriodFilterMode.CURRENT_MONTH -> "${MONTH_SHORT_NAMES[selectedMonth - 1]} $selectedYear"
            PeriodFilterMode.CURRENT_YEAR -> selectedYear.toString()
            PeriodFilterMode.CUSTOM_RANGE -> {
                val from = customFrom?.takeIf { it.isNotBlank() }
                val to = customTo?.takeIf { it.isNotBlank() }
                when {
                    from != null && to != null -> "$from a $to"
                    from != null -> "Desde $from"
                    to != null -> "Hasta $to"
                    else -> "Rango"
                }
            }
            PeriodFilterMode.ALL -> "Todo"
        }

    val hasActiveSecondaryFilters: Boolean
        get() = estadoFilter != null ||
            notaQuery.isNotBlank() ||
            !showNonArbitrated ||
            periodMode == PeriodFilterMode.CUSTOM_RANGE

    companion object {
        private val MONTH_SHORT_NAMES = listOf(
            "Ene", "Feb", "Mar", "Abr", "May", "Jun",
            "Jul", "Ago", "Sep", "Oct", "Nov", "Dic",
        )
    }
}
