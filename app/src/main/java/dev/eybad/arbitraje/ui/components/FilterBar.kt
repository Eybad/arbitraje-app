package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.ui.state.PeriodFilterMode
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    todayIso: String = LocalDate.now().toString(),
    onJumpToToday: (() -> Unit)? = null,
) {
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }

    val activeAttributeCount = (if (estadoFilter != null) 1 else 0) +
        (if (estadoFilter == null && !showNonArbitrated) 1 else 0)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            PeriodFilterMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = periodMode == mode,
                    onClick = {
                        if (mode == PeriodFilterMode.CUSTOM_RANGE) {
                            showRangeDialog = true
                        } else {
                            onSelectPeriodMode(mode)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = PeriodFilterMode.entries.size,
                    ),
                    icon = {},
                ) {
                    Text(
                        text = mode.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (periodMode) {
                PeriodFilterMode.CURRENT_MONTH, PeriodFilterMode.CURRENT_YEAR -> {
                    PeriodStepper(
                        label = periodDisplayLabel,
                        onPrevious = { onStepPeriod(-1) },
                        onNext = { onStepPeriod(1) },
                        onJumpToToday = onJumpToToday,
                    )
                }
                PeriodFilterMode.CUSTOM_RANGE -> {
                    AssistChip(
                        onClick = { showRangeDialog = true },
                        leadingIcon = {
                            AppIcon(
                                resId = AppIcons.Calendar,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                text = periodDisplayLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
                PeriodFilterMode.ALL -> {
                    Text(
                        text = "Histórico completo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FilterChip(
                selected = activeAttributeCount > 0,
                onClick = { showFiltersSheet = true },
                leadingIcon = {
                    AppIcon(
                        resId = AppIcons.Filter,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = if (activeAttributeCount > 0) {
                            "Filtros ($activeAttributeCount)"
                        } else {
                            "Filtros"
                        },
                        maxLines = 1,
                    )
                },
            )
        }

        if (notaQuery.isNotBlank() || estadoFilter != null || !showNonArbitrated) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (notaQuery.isNotBlank()) {
                    InputChip(
                        selected = true,
                        onClick = { onSetNotaQuery("") },
                        label = {
                            Text(
                                text = "Nota: $notaQuery",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = {
                            AppIcon(
                                resId = AppIcons.Close,
                                contentDescription = "Quitar búsqueda",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
                if (estadoFilter != null) {
                    InputChip(
                        selected = true,
                        onClick = { onSelectEstado(null) },
                        leadingIcon = { EstadoColorDot(estado = estadoFilter) },
                        label = { Text(estadoFilter.label, maxLines = 1) },
                        trailingIcon = {
                            AppIcon(
                                resId = AppIcons.Close,
                                contentDescription = "Quitar filtro de estado",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
                if (estadoFilter == null && !showNonArbitrated) {
                    InputChip(
                        selected = true,
                        onClick = onToggleShowNonArbitrated,
                        label = { Text("Solo arbitrados", maxLines = 1) },
                        trailingIcon = {
                            AppIcon(
                                resId = AppIcons.Close,
                                contentDescription = "Mostrar todos los estados",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
                if (hasActiveSecondaryFilters) {
                    AssistChip(
                        onClick = onClearFilters,
                        label = { Text("Limpiar") },
                    )
                }
            }
        }
    }

    if (showFiltersSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFiltersSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Filtros de jornadas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (estadoFilter != null || !showNonArbitrated || notaQuery.isNotBlank()) {
                        TextButton(onClick = onClearFilters) {
                            Text("Limpiar")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Estado",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = estadoFilter == null,
                            onClick = { onSelectEstado(null) },
                            label = { Text("Todos") },
                        )
                        for (estado in Estado.entries) {
                            FilterChip(
                                selected = estadoFilter == estado,
                                onClick = {
                                    onSelectEstado(if (estadoFilter == estado) null else estado)
                                },
                                leadingIcon = { EstadoColorDot(estado = estado) },
                                label = { Text(estado.label) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            enabled = estadoFilter == null,
                            role = Role.Switch,
                            onClick = onToggleShowNonArbitrated,
                        )
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Solo jornadas arbitradas",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (estadoFilter == null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            },
                        )
                        Text(
                            text = "Oculta lluvia, descanso, no designado y otros",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = !showNonArbitrated,
                        enabled = estadoFilter == null,
                        onCheckedChange = { onToggleShowNonArbitrated() },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showRangeDialog) {
        DateRangeDialog(
            initialFrom = customFrom,
            initialTo = customTo,
            fallbackIsoDate = todayIso,
            onApply = { from, to ->
                onSetCustomRange(from, to)
                showRangeDialog = false
            },
            onDismiss = { showRangeDialog = false },
        )
    }
}
