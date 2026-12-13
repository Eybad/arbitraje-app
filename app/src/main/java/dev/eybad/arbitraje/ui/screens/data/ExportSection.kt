package dev.eybad.arbitraje.ui.screens.data

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import dev.eybad.arbitraje.ui.components.EstadoColorDot
import dev.eybad.arbitraje.ui.components.IsoDatePickerDialog
import dev.eybad.arbitraje.ui.components.SectionCard
import dev.eybad.arbitraje.ui.components.TonalSegmentedControl
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.theme.LocalMotionSpec
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

private enum class ExportScopeMode(val label: String) {
    ALL("Todo"),
    MONTH("Mes"),
    YEAR("Año"),
    RANGE("Rango"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSection(
    state: MainUiState,
    onPrintPdf: (ExportRequest) -> Unit,
    onShareExport: (ExportFormat, ExportRequest) -> Unit,
    onSaveExport: (ExportFormat, ExportRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scopeModeName by rememberSaveable { mutableStateOf(ExportScopeMode.ALL.name) }
    val scopeMode = ExportScopeMode.entries.firstOrNull { it.name == scopeModeName } ?: ExportScopeMode.ALL
    var customFrom by rememberSaveable { mutableStateOf("") }
    var customTo by rememberSaveable { mutableStateOf("") }
    var estadoFilterName by rememberSaveable { mutableStateOf<String?>(null) }
    val estadoFilter = estadoFilterName?.let { Estado.fromStorage(it) }
    var estadoMenuExpanded by remember { mutableStateOf(false) }
    var notaFilter by rememberSaveable { mutableStateOf("") }
    var customPrefix by rememberSaveable { mutableStateOf("") }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingFileChoice by remember { mutableStateOf<Pair<ExportFormat, ExportRequest>?>(null) }
    var pickingDateField by remember { mutableStateOf<Int?>(null) }
    val motion = LocalMotionSpec.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (advancedExpanded) 180f else 0f,
        animationSpec = if (motion.enabled) tween(motion.fastMs, easing = FastOutSlowInEasing) else snap(),
        label = "export_advanced_chevron",
    )

    val activeMonthIso = remember(state.selectedYear, state.selectedMonth) {
        String.format(Locale.ROOT, "%04d-%02d", state.selectedYear, state.selectedMonth)
    }

    val advancedActiveCount = (if (estadoFilter != null) 1 else 0) +
        (if (notaFilter.isNotBlank()) 1 else 0) +
        (if (customPrefix.isNotBlank()) 1 else 0)

    fun buildRequest(): ExportRequest? {
        return try {
            val (from, to) = when (scopeMode) {
                ExportScopeMode.ALL -> null to null
                ExportScopeMode.MONTH -> {
                    val ym = YearMonth.of(state.selectedYear, state.selectedMonth)
                    ym.atDay(1).toString() to ym.atEndOfMonth().toString()
                }
                ExportScopeMode.YEAR -> {
                    String.format(Locale.ROOT, "%04d-01-01", state.selectedYear) to
                        String.format(Locale.ROOT, "%04d-12-31", state.selectedYear)
                }
                ExportScopeMode.RANGE -> {
                    val f = customFrom.trim().takeIf { it.isNotEmpty() }?.also {
                        Validation.validateIsoDate(it)
                    }
                    val t = customTo.trim().takeIf { it.isNotEmpty() }?.also {
                        Validation.validateIsoDate(it)
                    }
                    if (f != null && t != null && f > t) {
                        throw ValidationException("La fecha inicial no puede ser posterior a la final")
                    }
                    f to t
                }
            }

            val cleanPrefix = customPrefix.trim().takeIf { it.isNotEmpty() }?.let {
                Validation.sanitizeFilePrefix(it)
            }
            val filter = JornadaFilter(
                fechaDesde = from,
                fechaHasta = to,
                estado = estadoFilter,
                textoNota = notaFilter.trim().takeIf { it.isNotEmpty() },
            )
            errorMessage = null
            ExportRequest(
                filter = filter,
                prefijo = cleanPrefix,
                etiquetaPeriodo = ExportNaming.suggestPeriodLabel(filter),
                currencySymbol = state.preferences.currencySymbol,
            )
        } catch (e: ValidationException) {
            errorMessage = e.message ?: "Revisá los filtros de exportación"
            null
        }
    }

    val suggestedBase = remember(scopeMode, state.selectedYear, state.selectedMonth, customFrom, customTo) {
        val sampleFilter = when (scopeMode) {
            ExportScopeMode.ALL -> JornadaFilter()
            ExportScopeMode.MONTH -> {
                val ym = YearMonth.of(state.selectedYear, state.selectedMonth)
                JornadaFilter(ym.atDay(1).toString(), ym.atEndOfMonth().toString())
            }
            ExportScopeMode.YEAR -> JornadaFilter(
                String.format(Locale.ROOT, "%04d-01-01", state.selectedYear),
                String.format(Locale.ROOT, "%04d-12-31", state.selectedYear),
            )
            ExportScopeMode.RANGE -> JornadaFilter(
                customFrom.trim().takeIf { it.isNotEmpty() },
                customTo.trim().takeIf { it.isNotEmpty() },
            )
        }
        ExportNaming.buildBaseName(null, ExportNaming.suggestPeriodLabel(sampleFilter))
    }

    SectionCard(
        modifier = modifier,
        title = "Exportar reportes",
        subtitle = when (scopeMode) {
            ExportScopeMode.ALL -> "Todas las jornadas registradas"
            ExportScopeMode.MONTH -> "Período activo: ${UiFormatters.formatPeriodFull(activeMonthIso)}"
            ExportScopeMode.YEAR -> "Año activo: ${state.selectedYear}"
            ExportScopeMode.RANGE -> "Rango personalizado de fechas"
        },
    ) {
        TonalSegmentedControl(
            options = ExportScopeMode.entries,
            selectedOption = scopeMode,
            optionLabel = { it.label },
            onSelect = { mode ->
                scopeModeName = mode.name
                errorMessage = null
            },
        )

        AnimatedVisibility(
            visible = scopeMode == ExportScopeMode.RANGE,
            enter = if (motion.enabled) {
                expandVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(motion.fastMs))
            } else {
                fadeIn(tween(0))
            },
            exit = if (motion.enabled) {
                shrinkVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                    fadeOut(tween(motion.fastMs))
            } else {
                fadeOut(tween(0))
            },
        ) {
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
                    isError = errorMessage != null,
                    trailingIcon = {
                        IconButton(onClick = { pickingDateField = 0 }) {
                            AppIcon(
                                resId = AppIcons.Calendar,
                                contentDescription = "Elegir fecha inicial",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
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
                    isError = errorMessage != null,
                    trailingIcon = {
                        IconButton(onClick = { pickingDateField = 1 }) {
                            AppIcon(
                                resId = AppIcons.Calendar,
                                contentDescription = "Elegir fecha final",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { advancedExpanded = !advancedExpanded }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (advancedActiveCount > 0) {
                    "Opciones avanzadas ($advancedActiveCount)"
                } else {
                    "Opciones avanzadas (estado, nota, prefijo)"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            AppIcon(
                resId = AppIcons.ExpandMore,
                contentDescription = if (advancedExpanded) "Ocultar opciones" else "Mostrar opciones",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(chevronRotation),
            )
        }

        AnimatedVisibility(
            visible = advancedExpanded,
            enter = if (motion.enabled) {
                expandVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(motion.fastMs))
            } else {
                fadeIn(tween(0))
            },
            exit = if (motion.enabled) {
                shrinkVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                    fadeOut(tween(motion.fastMs))
            } else {
                fadeOut(tween(0))
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { estadoMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        if (estadoFilter != null) {
                            EstadoColorDot(estado = estadoFilter)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = estadoFilter?.let { "Estado: ${it.label}" } ?: "Estado: Todos",
                            modifier = Modifier.weight(1f),
                        )
                        AppIcon(
                            resId = if (estadoMenuExpanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = estadoMenuExpanded,
                        onDismissRequest = { estadoMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Todos los estados") },
                            onClick = {
                                estadoMenuExpanded = false
                                estadoFilterName = null
                            },
                        )
                        for (estado in Estado.entries) {
                            DropdownMenuItem(
                                text = { Text(estado.label) },
                                leadingIcon = { EstadoColorDot(estado = estado) },
                                onClick = {
                                    estadoMenuExpanded = false
                                    estadoFilterName = estado.name
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notaFilter,
                    onValueChange = { notaFilter = it },
                    label = { Text("Filtro por nota (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = customPrefix,
                    onValueChange = {
                        customPrefix = it
                        errorMessage = null
                    },
                    label = { Text("Prefijo de archivo (opcional)") },
                    placeholder = { Text(suggestedBase) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Button(
            onClick = { buildRequest()?.let(onPrintPdf) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            AppIcon(
                resId = AppIcons.Print,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Imprimir / PDF", maxLines = 1)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExportFormatButton(
                label = "XLSX",
                iconRes = AppIcons.Table,
                onClick = { buildRequest()?.let { pendingFileChoice = ExportFormat.XLSX to it } },
                modifier = Modifier.weight(1f),
            )
            ExportFormatButton(
                label = "JSON",
                iconRes = AppIcons.Code,
                onClick = { buildRequest()?.let { pendingFileChoice = ExportFormat.JSON to it } },
                modifier = Modifier.weight(1f),
            )
            ExportFormatButton(
                label = "MD",
                iconRes = AppIcons.Document,
                onClick = { buildRequest()?.let { pendingFileChoice = ExportFormat.MARKDOWN to it } },
                modifier = Modifier.weight(1f),
            )
        }
    }

    pendingFileChoice?.let { (format, request) ->
        ExportDestinationDialog(
            format = format,
            request = request,
            onShare = {
                pendingFileChoice = null
                onShareExport(format, request)
            },
            onSave = {
                pendingFileChoice = null
                onSaveExport(format, request)
            },
            onDismiss = { pendingFileChoice = null },
        )
    }

    val fallbackIso = LocalDate.now().toString()
    when (pickingDateField) {
        0 -> IsoDatePickerDialog(
            initialIsoDate = customFrom,
            fallbackIsoDate = fallbackIso,
            onSelectDate = {
                customFrom = it
                errorMessage = null
            },
            onDismiss = { pickingDateField = null },
        )
        1 -> IsoDatePickerDialog(
            initialIsoDate = customTo,
            fallbackIsoDate = customFrom.ifBlank { fallbackIso },
            onSelectDate = {
                customTo = it
                errorMessage = null
            },
            onDismiss = { pickingDateField = null },
        )
    }
}

@Composable
private fun ExportFormatButton(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        AppIcon(
            resId = iconRes,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExportDestinationDialog(
    format: ExportFormat,
    request: ExportRequest,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fileName = "${ExportNaming.buildBaseName(request.prefijo, request.etiquetaPeriodo)}.${format.extension}"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exportar ${format.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Archivo: $fileName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AppIcon(
                        resId = AppIcons.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Compartir")
                }
                OutlinedButton(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AppIcon(
                        resId = AppIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Guardar en dispositivo")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}
