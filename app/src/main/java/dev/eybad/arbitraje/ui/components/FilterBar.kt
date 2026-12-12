package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.state.PeriodFilterMode

@Composable
fun FilterBar(
    periodMode: PeriodFilterMode,
    periodDisplayLabel: String,
    customFrom: String?,
    customTo: String?,
    estadoFilter: Estado?,
    notaQuery: String,
    showNonArbitrated: Boolean,
    hasActiveSecondaryFilters: Boolean,
    onSelectPeriodMode: (PeriodFilterMode) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetCustomRange: (String?, String?) -> Unit,
    onSelectEstado: (Estado?) -> Unit,
    onSetNotaQuery: (String) -> Unit,
    onToggleShowNonArbitrated: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var estadoMenuExpanded by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (mode in PeriodFilterMode.entries) {
                FilterChip(
                    selected = periodMode == mode,
                    onClick = {
                        if (mode == PeriodFilterMode.CUSTOM_RANGE) {
                            showRangeDialog = true
                        } else {
                            onSelectPeriodMode(mode)
                        }
                    },
                    label = {
                        Text(
                            text = if (mode == PeriodFilterMode.CUSTOM_RANGE && periodMode == mode) {
                                periodDisplayLabel
                            } else {
                                mode.label
                            },
                        )
                    },
                )
            }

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
                            onSelectEstado(null)
                        },
                    )
                    for (estado in Estado.entries) {
                        DropdownMenuItem(
                            text = { Text(estado.label) },
                            onClick = {
                                estadoMenuExpanded = false
                                onSelectEstado(estado)
                            },
                        )
                    }
                }
            }

            FilterChip(
                selected = notaQuery.isNotBlank(),
                onClick = { showSearchDialog = true },
                leadingIcon = {
                    AppIcon(
                        resId = AppIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = if (notaQuery.isNotBlank()) "Nota: $notaQuery" else "Buscar nota",
                    )
                },
            )

            if (estadoFilter == null) {
                FilterChip(
                    selected = !showNonArbitrated,
                    onClick = onToggleShowNonArbitrated,
                    label = { Text("Solo arbitrados") },
                )
            }

            if (hasActiveSecondaryFilters) {
                AssistChip(
                    onClick = onClearFilters,
                    leadingIcon = {
                        AppIcon(
                            resId = AppIcons.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Limpiar") },
                )
            }
        }

        if (periodMode == PeriodFilterMode.CURRENT_MONTH || periodMode == PeriodFilterMode.CURRENT_YEAR) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onStepPeriod(-1) }) {
                    AppIcon(
                        resId = AppIcons.ChevronLeft,
                        contentDescription = "Período anterior",
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = periodDisplayLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = { onStepPeriod(1) }) {
                    AppIcon(
                        resId = AppIcons.ChevronRight,
                        contentDescription = "Período siguiente",
                    )
                }
            }
        }
    }

    if (showSearchDialog) {
        var draftQuery by remember(notaQuery) { mutableStateOf(notaQuery) }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Buscar en nota") },
            text = {
                OutlinedTextField(
                    value = draftQuery,
                    onValueChange = { draftQuery = it },
                    label = { Text("Texto a buscar") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetNotaQuery(draftQuery.trim())
                        showSearchDialog = false
                    },
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onSetNotaQuery("")
                        showSearchDialog = false
                    },
                ) {
                    Text("Limpiar")
                }
            },
        )
    }

    if (showRangeDialog) {
        var fromText by remember(customFrom) { mutableStateOf(customFrom.orEmpty()) }
        var toText by remember(customTo) { mutableStateOf(customTo.orEmpty()) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            title = { Text("Rango de fechas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromText,
                        onValueChange = {
                            fromText = it
                            errorMessage = null
                        },
                        label = { Text("Desde (AAAA-MM-DD)") },
                        placeholder = { Text("2026-01-01") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = toText,
                        onValueChange = {
                            toText = it
                            errorMessage = null
                        },
                        label = { Text("Hasta (AAAA-MM-DD)") },
                        placeholder = { Text("2026-12-31") },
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
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        try {
                            val cleanFrom = fromText.trim().takeIf { it.isNotEmpty() }?.also {
                                Validation.validateIsoDate(it)
                            }
                            val cleanTo = toText.trim().takeIf { it.isNotEmpty() }?.also {
                                Validation.validateIsoDate(it)
                            }
                            if (cleanFrom != null && cleanTo != null && cleanFrom > cleanTo) {
                                errorMessage = "La fecha inicial no puede ser posterior a la final"
                                return@TextButton
                            }
                            onSetCustomRange(cleanFrom, cleanTo)
                            showRangeDialog = false
                        } catch (e: ValidationException) {
                            errorMessage = e.message ?: "Formato de fecha inválido"
                        }
                    },
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRangeDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}
