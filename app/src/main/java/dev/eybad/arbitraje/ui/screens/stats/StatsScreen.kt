package dev.eybad.arbitraje.ui.screens.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.PeriodStats
import dev.eybad.arbitraje.domain.StatsCalculator
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.BulletComparisonCard
import dev.eybad.arbitraje.ui.components.DateRangeDialog
import dev.eybad.arbitraje.ui.components.EstadoBadge
import dev.eybad.arbitraje.ui.components.PeriodStepper
import dev.eybad.arbitraje.ui.components.SectionCard
import dev.eybad.arbitraje.ui.components.SimpleBarChart
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.PeriodFilterMode
import java.time.LocalDate

private const val DEFAULT_TOP_DISCOUNTS = 5

@Composable
fun StatsScreen(
    state: MainUiState,
    onSelectPeriodMode: (PeriodFilterMode) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetCustomRange: (String?, String?) -> Unit,
    onOpenJornada: (Long) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    periodJornadas: List<Jornada> = state.jornadas,
    sixMonthAverageNeto: Int? = null,
    todayIso: String = LocalDate.now().toString(),
    onJumpToToday: (() -> Unit)? = null,
) {
    val currency = state.preferences.currencySymbol
    val stats = state.stats
    val summary = stats.resumen
    var showRangeDialog by remember { mutableStateOf(false) }
    var showAllDiscounts by remember { mutableStateOf(false) }

    val dayRows = remember(periodJornadas) {
        StatsCalculator.byDay(StatsCalculator.filterValidMonetary(periodJornadas))
    }

    val chartModel = remember(state.periodMode, stats.porAnio, stats.porMes, dayRows) {
        when {
            state.periodMode == PeriodFilterMode.ALL && stats.porAnio.size > 1 -> {
                ChartDisplayModel.Bars("Por año", stats.porAnio)
            }
            state.periodMode == PeriodFilterMode.CURRENT_MONTH -> {
                when {
                    dayRows.size >= 2 -> ChartDisplayModel.Bars("Por jornada", dayRows)
                    dayRows.size == 1 -> ChartDisplayModel.SingleEntry
                    else -> ChartDisplayModel.Empty
                }
            }
            stats.porMes.size >= 2 -> ChartDisplayModel.Bars("Por mes", stats.porMes)
            stats.porMes.size == 1 && dayRows.size >= 2 -> ChartDisplayModel.Bars("Por jornada", dayRows)
            stats.porMes.size == 1 -> ChartDisplayModel.SingleEntry
            else -> ChartDisplayModel.Empty
        }
    }

    val chartRows = (chartModel as? ChartDisplayModel.Bars)?.rows.orEmpty()
    var selectedChartIndex by remember(chartRows) {
        mutableIntStateOf((chartRows.lastIndex).coerceAtLeast(0))
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "period_selector", contentType = "selector") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PeriodFilterMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.periodMode == mode,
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

                when (state.periodMode) {
                    PeriodFilterMode.CURRENT_MONTH, PeriodFilterMode.CURRENT_YEAR -> {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            PeriodStepper(
                                label = state.periodDisplayLabel,
                                onPrevious = { onStepPeriod(-1) },
                                onNext = { onStepPeriod(1) },
                                onJumpToToday = onJumpToToday,
                            )
                        }
                    }
                    PeriodFilterMode.CUSTOM_RANGE -> {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AssistChip(
                                onClick = { showRangeDialog = true },
                                leadingIcon = {
                                    AppIcon(
                                        resId = AppIcons.Calendar,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(state.periodDisplayLabel) },
                            )
                        }
                    }
                    PeriodFilterMode.ALL -> Unit
                }
            }
        }

        if (state.isLoading) {
            item(key = "loading", contentType = "state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        } else {
            item(key = "kpi_grid", contentType = "kpi") {
                val isNegativeNeto = summary.neto < 0
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isNegativeNeto) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isNegativeNeto) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Neto del período",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                val subtitle = buildString {
                                    append("Bruto ${UiFormatters.formatMoney(summary.bruto, currency)}")
                                    if (summary.descuentos > 0) {
                                        append(" · Desc ${UiFormatters.formatDiscount(summary.descuentos, currency)}")
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = UiFormatters.formatMoney(summary.neto, currency),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatKpiTile(
                            label = "Arbitradas",
                            value = UiFormatters.formatInt(summary.jornadas),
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
                            label = "Prom. / jornada",
                            value = summary.promedioPorJornada?.let { UiFormatters.formatMoney(it, currency) } ?: "-",
                            modifier = Modifier.weight(1f),
                        )
                        StatKpiTile(
                            label = "Prom. / partido",
                            value = summary.promedioPorPartido?.let { UiFormatters.formatMoney(it, currency) } ?: "-",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            when (chartModel) {
                is ChartDisplayModel.Bars -> {
                    item(key = "chart_section", contentType = "chart") {
                        SectionCard(title = chartModel.title) {
                            SimpleBarChart(
                                items = chartModel.rows,
                                currencySymbol = currency,
                                selectedIndex = selectedChartIndex,
                                onSelectIndex = { selectedChartIndex = it },
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            PeriodTable(
                                rows = chartModel.rows,
                                selectedIndex = selectedChartIndex,
                                onSelectRow = { selectedChartIndex = it },
                            )
                        }
                    }
                }
                ChartDisplayModel.SingleEntry -> {
                    if (
                        state.periodMode == PeriodFilterMode.CURRENT_MONTH &&
                        sixMonthAverageNeto != null &&
                        sixMonthAverageNeto > 0
                    ) {
                        item(key = "bullet_comparison", contentType = "bullet") {
                            BulletComparisonCard(
                                periodLabel = state.periodDisplayLabel,
                                currentNeto = summary.neto,
                                baselineAverageNeto = sixMonthAverageNeto,
                                currencySymbol = currency,
                            )
                        }
                    }
                }
                ChartDisplayModel.Empty -> {
                    item(key = "chart_empty", contentType = "state") {
                        SectionCard(title = "Evolución") {
                            Text(
                                text = "Sin datos monetarios para graficar en este período.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (stats.descuentosPorConcepto.isNotEmpty()) {
                item(key = "discounts_section", contentType = "discounts") {
                    val allDiscounts = stats.descuentosPorConcepto
                    val visibleDiscounts = if (showAllDiscounts || allDiscounts.size <= DEFAULT_TOP_DISCOUNTS) {
                        allDiscounts
                    } else {
                        allDiscounts.take(DEFAULT_TOP_DISCOUNTS)
                    }
                    val maxTotal = allDiscounts.maxOf { it.total }.coerceAtLeast(1)

                    SectionCard(title = "Descuentos por concepto") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (item in visibleDiscounts) {
                                val fraction = (item.total.toFloat() / maxTotal.toFloat()).coerceIn(0.05f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${item.concepto} (${item.veces}×)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = UiFormatters.formatDiscount(item.total, currency),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.78f)),
                                        )
                                    }
                                }
                            }
                            if (allDiscounts.size > DEFAULT_TOP_DISCOUNTS) {
                                TextButton(
                                    onClick = { showAllDiscounts = !showAllDiscounts },
                                    modifier = Modifier.align(Alignment.End),
                                ) {
                                    Text(
                                        text = if (showAllDiscounts) {
                                            "Ver menos"
                                        } else {
                                            "Ver todos (${allDiscounts.size})"
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (stats.mejoresJornadas.isNotEmpty()) {
                item(key = "top_jornadas", contentType = "top") {
                    SectionCard(title = "Mejores jornadas (Top ${stats.mejoresJornadas.size})") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            stats.mejoresJornadas.forEachIndexed { idx, jornada ->
                                val neto = jornada.neto ?: 0
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenJornada(jornada.id) }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${idx + 1} · ${UiFormatters.formatJornadaDate(jornada.fecha, includeYear = true)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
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
                                        text = UiFormatters.formatMoney(neto, currency),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = if (neto < 0) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        maxLines = 1,
                                    )
                                }
                                if (idx < stats.mejoresJornadas.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            if (stats.conteoPorEstado.isNotEmpty()) {
                item(key = "estado_summary", contentType = "estados") {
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
                                        text = UiFormatters.formatInt(entry.cantidad),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRangeDialog) {
        DateRangeDialog(
            initialFrom = state.customFrom,
            initialTo = state.customTo,
            fallbackIsoDate = todayIso,
            onApply = { from, to ->
                onSetCustomRange(from, to)
                showRangeDialog = false
            },
            onDismiss = { showRangeDialog = false },
        )
    }
}

private sealed class ChartDisplayModel {
    data class Bars(val title: String, val rows: List<PeriodStats>) : ChartDisplayModel()
    data object SingleEntry : ChartDisplayModel()
    data object Empty : ChartDisplayModel()
}

@Composable
private fun StatKpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PeriodTable(
    rows: List<PeriodStats>,
    selectedIndex: Int,
    onSelectRow: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Período",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1.4f),
            )
            Text(
                text = "Jorn",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(0.6f),
            )
            Text(
                text = "Part",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(0.75f),
            )
            Text(
                text = "Bruto",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Desc",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(0.9f),
            )
            Text(
                text = "Neto",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(1.05f),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        rows.forEachIndexed { index, row ->
            val isSelected = index == selectedIndex
            val rowBackground = if (isSelected) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
            val labelText = if (row.periodo.length == 10) {
                UiFormatters.formatDayShort(row.periodo)
            } else {
                UiFormatters.formatPeriodFull(row.periodo)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(rowBackground)
                    .clickable { onSelectRow(index) }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1.4f),
                )
                Text(
                    text = row.jornadas.toString(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(0.6f),
                )
                Text(
                    text = Validation.formatPartidos(row.partidos),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(0.75f),
                )
                Text(
                    text = UiFormatters.formatInt(row.bruto),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = UiFormatters.formatDiscountCompact(row.descuentos),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = if (row.descuentos > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(0.9f),
                )
                Text(
                    text = UiFormatters.formatInt(row.neto),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = if (row.neto < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1.05f),
                )
            }
        }
    }
}
