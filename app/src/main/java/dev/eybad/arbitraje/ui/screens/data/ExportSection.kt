package dev.eybad.arbitraje.ui.screens.data

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.io.ExportFormat
import dev.eybad.arbitraje.data.io.ExportNaming
import dev.eybad.arbitraje.data.io.ExportRequest
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.state.PeriodFilterMode
import java.time.YearMonth
import java.util.Locale

@Composable
fun ExportSection(
    selectedYear: Int,
    selectedMonth: Int,
    currencySymbol: String,
    onPrintPdf: (ExportRequest) -> Unit,
    onShareExport: (ExportFormat, ExportRequest) -> Unit,
    onSaveExport: (ExportFormat, ExportRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scopeMode by remember { mutableStateOf(PeriodFilterMode.ALL) }
    var customFrom by remember { mutableStateOf("") }
    var customTo by remember { mutableStateOf("") }
    var estadoFilter by remember { mutableStateOf<Estado?>(null) }
    var estadoMenuExpanded by remember { mutableStateOf(false) }
    var notaFilter by remember { mutableStateOf("") }
    var customPrefix by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingFileChoice by remember { mutableStateOf<Pair<ExportFormat, ExportRequest>?>(null) }

    val buildRequest: () -> ExportRequest? = {
        try {
            val (from, to) = when (scopeMode) {
                PeriodFilterMode.ALL -> null to null
                PeriodFilterMode.CURRENT_MONTH -> {
                    val ym = YearMonth.of(selectedYear, selectedMonth)
                    ym.atDay(1).toString() to ym.atEndOfMonth().toString()
                }
                PeriodFilterMode.CURRENT_YEAR -> {
                    String.format(Locale.ROOT, "%04d-01-01", selectedYear) to
                        String.format(Locale.ROOT, "%04d-12-31", selectedYear)
                }
                PeriodFilterMode.CUSTOM_RANGE -> {
                    val f = customFrom.trim().takeIf { it.isNotEmpty() }?.also { Validation.validateIsoDate(it) }
                    val t = customTo.trim().takeIf { it.isNotEmpty() }?.also { Validation.validateIsoDate(it) }
                    if (f != null && t != null && f > t) {
                        throw ValidationException("La fecha inicial no puede ser posterior a la final")
                    }
                    f to t
                }
            }
            val filter = JornadaFilter(
                fechaDesde = from,
                fechaHasta = to,
                estado = estadoFilter,
                textoNota = notaFilter.trim().takeIf { it.isNotEmpty() },
            )
            val cleanPrefix = customPrefix.trim().takeIf { it.isNotEmpty() }?.also {
                Validation.sanitizeFilePrefix(it)
            }
            val periodLabel = ExportNaming.suggestPeriodLabel(filter)
            errorMessage = null
            ExportRequest(
                filter = filter,
                prefijo = cleanPrefix,
                etiquetaPeriodo = periodLabel,
                currencySymbol = currencySymbol,
            )
        } catch (e: ValidationException) {
            errorMessage = e.message ?: "Filtros o prefijo inválidos"
            null
        }
    }

    val suggestedName = remember(scopeMode, selectedYear, selectedMonth, customFrom, customTo) {
        val (from, to) = when (scopeMode) {
            PeriodFilterMode.ALL -> null to null
            PeriodFilterMode.CURRENT_MONTH -> {
                val ym = YearMonth.of(selectedYear, selectedMonth)
                ym.atDay(1).toString() to ym.atEndOfMonth().toString()
            }
            PeriodFilterMode.CURRENT_YEAR -> {
                String.format(Locale.ROOT, "%04d-01-01", selectedYear) to
                    String.format(Locale.ROOT, "%04d-12-31", selectedYear)
            }
            PeriodFilterMode.CUSTOM_RANGE -> customFrom.trim().ifEmpty { null } to customTo.trim().ifEmpty { null }
        }
        val label = ExportNaming.suggestPeriodLabel(JornadaFilter(fechaDesde = from, fechaHasta = to))
        if (label != null) "arbitraje_$label" else "arbitraje"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Exportar reportes y respaldo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val scopes = listOf(
                    PeriodFilterMode.ALL to "Todo",
                    PeriodFilterMode.CURRENT_MONTH to "Mes",
                    PeriodFilterMode.CURRENT_YEAR to "Año",
                    PeriodFilterMode.CUSTOM_RANGE to "Rango",
                )
                for ((mode, label) in scopes) {
                    FilterChip(
                        selected = scopeMode == mode,
                        onClick = {
                            scopeMode = mode
                            errorMessage = null
                        },
                        label = { Text(label) },
                    )
                }
            }

            if (scopeMode == PeriodFilterMode.CUSTOM_RANGE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customFrom,
                        onValueChange = {
                            customFrom = it
                            errorMessage = null
                        },
                        label = { Text("Desde") },
                        placeholder = { Text("AAAA-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = customTo,
                        onValueChange = {
                            customTo = it
                            errorMessage = null
                        },
                        label = { Text("Hasta") },
                        placeholder = { Text("AAAA-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    FilterChip(
                        selected = estadoFilter != null,
                        onClick = { estadoMenuExpanded = true },
                        label = { Text(estadoFilter?.label ?: "Estado: Todos") },
                    )
                    DropdownMenu(
                        expanded = estadoMenuExpanded,
                        onDismissRequest = { estadoMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Todos los estados") },
                            onClick = {
                                estadoMenuExpanded = false
                                estadoFilter = null
                            },
                        )
                        for (estado in Estado.entries) {
                            DropdownMenuItem(
                                text = { Text(estado.label) },
                                onClick = {
                                    estadoMenuExpanded = false
                                    estadoFilter = estado
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notaFilter,
                    onValueChange = { notaFilter = it },
                    label = { Text("Filtro nota (opcional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = customPrefix,
                onValueChange = {
                    customPrefix = it
                    errorMessage = null
                },
                label = { Text("Prefijo de archivo (opcional)") },
                placeholder = { Text(suggestedName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = {
                    buildRequest()?.let { onPrintPdf(it) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppIcon(
                    resId = AppIcons.Print,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Imprimir / PDF")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        buildRequest()?.let { pendingFileChoice = ExportFormat.XLSX to it }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Exportar XLSX")
                }
                OutlinedButton(
                    onClick = {
                        buildRequest()?.let { pendingFileChoice = ExportFormat.JSON to it }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Exportar JSON")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        buildRequest()?.let { pendingFileChoice = ExportFormat.MARKDOWN to it }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Exportar Markdown")
                }
                OutlinedButton(
                    onClick = {
                        buildRequest()?.let { pendingFileChoice = ExportFormat.DB to it }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Respaldo .db")
                }
            }
        }
    }

    pendingFileChoice?.let { (format, request) ->
        AlertDialog(
            onDismissRequest = { pendingFileChoice = null },
            title = { Text(format.label) },
            text = {
                Text("¿Querés compartir el archivo directamente o guardarlo en el dispositivo?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingFileChoice = null
                        onShareExport(format, request)
                    },
                ) {
                    AppIcon(
                        resId = AppIcons.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Compartir")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingFileChoice = null
                        onSaveExport(format, request)
                    },
                ) {
                    AppIcon(
                        resId = AppIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Guardar en dispositivo")
                }
            },
        )
    }
}
