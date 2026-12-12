package dev.eybad.arbitraje.ui.screens.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.PeriodStats
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.EstadoBadge
import dev.eybad.arbitraje.ui.components.SimpleBarChart
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.PeriodFilterMode

@Composable
fun StatsScreen(
    state: MainUiState,
    onSelectPeriodMode: (PeriodFilterMode) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetCustomRange: (String?, String?) -> Unit,
    onOpenJornada: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currency = state.preferences.currencySymbol
    val stats = state.stats
    val summary = stats.resumen
    var showRangeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Period selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (mode in PeriodFilterMode.entries) {
                    FilterChip(
                        selected = state.periodMode == mode,
                        onClick = {
                            if (mode == PeriodFilterMode.CUSTOM_RANGE) {
                                showRangeDialog = true
                            } else {
                                onSelectPeriodMode(mode)
                            }
                        },
                        label = {
                            Text(
                                text = if (mode == PeriodFilterMode.CUSTOM_RANGE && state.periodMode == mode) {
                                    state.periodDisplayLabel
                                } else {
                                    mode.label
                                },
                            )
                        },
                    )
                }
            }

            if (state.periodMode == PeriodFilterMode.CURRENT_MONTH || state.periodMode == PeriodFilterMode.CURRENT_YEAR) {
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
                        text = state.periodDisplayLabel,
                        style = MaterialTheme.typography.titleMedium,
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

        // KPI grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Neto del período",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "Bruto ${summary.bruto} $currency · Desc -${summary.descuentos} $currency",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        text = "${summary.neto} $currency",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatKpiTile(
                    label = "Jornadas arb",
                    value = summary.jornadas.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatKpiTile(
                    label = "Partidos",
                    value = Validation.formatPartidos(summary.partidos),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatKpiTile(
                    label = "Prom / jornada",
                    value = summary.promedioPorJornada?.let { "$it $currency" } ?: "-",
                    modifier = Modifier.weight(1f),
                )
                StatKpiTile(
                    label = "Prom / partido",
                    value = summary.promedioPorPartido?.let { "$it $currency" } ?: "-",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Chart + Period table (Por año if ALL, else Por mes)
        val useYearly = state.periodMode == PeriodFilterMode.ALL && stats.porAnio.size > 1
        val periodRows = if (useYearly) stats.porAnio else stats.porMes
        val periodTitle = if (useYearly) "Por año" else "Por mes"

        SectionCard(title = periodTitle) {
            SimpleBarChart(
                items = periodRows,
                currencySymbol = currency,
            )
            if (periodRows.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                PeriodTable(rows = periodRows)
            }
        }

        // Descuentos por concepto
        if (stats.descuentosPorConcepto.isNotEmpty()) {
            val maxTotal = stats.descuentosPorConcepto.maxOf { it.total }.coerceAtLeast(1)
            SectionCard(title = "Descuentos por concepto") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (item in stats.descuentosPorConcepto) {
                        val fraction = (item.total.toFloat() / maxTotal.toFloat()).coerceIn(0.05f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${item.concepto} (${item.veces}×)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "-${item.total} $currency",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.75f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mejores jornadas (Top 5)
        if (stats.mejoresJornadas.isNotEmpty()) {
            SectionCard(title = "Mejores jornadas (Top ${stats.mejoresJornadas.size})") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    stats.mejoresJornadas.forEachIndexed { idx, jornada ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenJornada(jornada.id) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#${idx + 1} · ${jornada.fecha}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val subtitle = buildList {
                                    jornada.partidosTotal?.let { add("${Validation.formatPartidos(it)} part.") }
                                    jornada.nota?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }.joinToString(" · ")
                                if (subtitle.isNotEmpty()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = "${jornada.neto ?: 0} $currency",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (idx < stats.mejoresJornadas.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }

        // Resumen por estado
        if (stats.conteoPorEstado.isNotEmpty()) {
            SectionCard(title = "Resumen por estado") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (entry in stats.conteoPorEstado) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EstadoBadge(estado = entry.estado)
                            Text(
                                text = "${entry.cantidad}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showRangeDialog) {
        var fromText by remember(state.customFrom) { mutableStateOf(state.customFrom.orEmpty()) }
        var toText by remember(state.customTo) { mutableStateOf(state.customTo.orEmpty()) }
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
                            errorMessage = e.message ?: "Fecha inválida"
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

@Composable
private fun StatKpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            content()
        }
    }
}

@Composable
private fun PeriodTable(rows: List<PeriodStats>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("Período", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.3f))
            Text("Jorn", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
            Text("Part", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
            Text("Bruto", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text("Desc", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
            Text("Neto", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        HorizontalDivider()
        for (row in rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            ) {
                Text(row.periodo, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.3f))
                Text(row.jornadas.toString(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
                Text(Validation.formatPartidos(row.partidos), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                Text(row.bruto.toString(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text(
                    text = if (row.descuentos > 0) "-${row.descuentos}" else "0",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f),
                )
                Text(
                    text = row.neto.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
