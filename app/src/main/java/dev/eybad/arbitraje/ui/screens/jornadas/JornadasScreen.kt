package dev.eybad.arbitraje.ui.screens.jornadas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.prefs.ListDensity
import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.StatsCalculator
import dev.eybad.arbitraje.domain.StatsSummary
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.EstadoBadge
import dev.eybad.arbitraje.ui.components.FilterBar
import dev.eybad.arbitraje.ui.components.KpiStrip
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.PeriodFilterMode
import dev.eybad.arbitraje.ui.theme.cardBorderStroke
import java.time.LocalDate

private val MONTH_SHORT_LABELS = listOf(
    "ENE", "FEB", "MAR", "ABR", "MAY", "JUN",
    "JUL", "AGO", "SEP", "OCT", "NOV", "DIC",
)

private data class MonthJornadasGroup(
    val monthKey: String,
    val label: String,
    val jornadas: List<Jornada>,
    val summary: StatsSummary,
)

@Composable
fun JornadasScreen(
    state: MainUiState,
    onSelectPeriodMode: (PeriodFilterMode) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetCustomRange: (String?, String?) -> Unit,
    onSelectEstado: (Estado?) -> Unit,
    onSetNotaQuery: (String) -> Unit,
    onToggleShowNonArbitrated: () -> Unit,
    onClearFilters: () -> Unit,
    onSelectJornada: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenStats: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    summary: StatsSummary = state.stats.resumen,
    todayIso: String = LocalDate.now().toString(),
    onJumpToToday: (() -> Unit)? = null,
) {
    val currency = state.preferences.currencySymbol
    val density = state.preferences.listDensity
    val referenceYear = state.selectedYear
    val includeYearInDates = state.periodMode == PeriodFilterMode.ALL ||
        state.periodMode == PeriodFilterMode.CUSTOM_RANGE
    val showMonthHeaders = state.periodMode != PeriodFilterMode.CURRENT_MONTH
    val monthGroups = remember(state.jornadas, showMonthHeaders) {
        if (!showMonthHeaders) {
            emptyList()
        } else {
            val grouped = LinkedHashMap<String, MutableList<Jornada>>()
            for (jornada in state.jornadas) {
                val key = if (jornada.fecha.length >= 7) jornada.fecha.substring(0, 7) else jornada.fecha
                grouped.getOrPut(key) { mutableListOf() }.add(jornada)
            }
            grouped.map { (key, list) ->
                MonthJornadasGroup(
                    monthKey = key,
                    label = UiFormatters.formatMonthYearLong(key),
                    jornadas = list,
                    summary = StatsCalculator.summarize(StatsCalculator.filterValidMonetary(list)),
                )
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(if (density == ListDensity.CARDS) 10.dp else 0.dp),
    ) {
        item(key = "header_controls", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (density == ListDensity.CARDS) 4.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KpiStrip(
                    summary = summary,
                    currencySymbol = currency,
                    onClick = onOpenStats,
                )
                FilterBar(
                    periodMode = state.periodMode,
                    periodDisplayLabel = state.periodDisplayLabel,
                    customFrom = state.customFrom,
                    customTo = state.customTo,
                    estadoFilter = state.estadoFilter,
                    notaQuery = state.notaQuery,
                    showNonArbitrated = state.showNonArbitrated,
                    hasActiveSecondaryFilters = state.hasActiveSecondaryFilters,
                    onSelectPeriodMode = onSelectPeriodMode,
                    onStepPeriod = onStepPeriod,
                    onSetCustomRange = onSetCustomRange,
                    onSelectEstado = onSelectEstado,
                    onSetNotaQuery = onSetNotaQuery,
                    onToggleShowNonArbitrated = onToggleShowNonArbitrated,
                    onClearFilters = onClearFilters,
                    todayIso = todayIso,
                    onJumpToToday = onJumpToToday,
                )
            }
        }

        when {
            state.isLoading -> {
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
            }
            state.jornadas.isEmpty() -> {
                item(key = "empty", contentType = "state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AppIcon(
                                    resId = if (state.totalJornadasInDb == 0) {
                                        AppIcons.Calendar
                                    } else {
                                        AppIcons.Filter
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        Text(
                            text = if (state.totalJornadasInDb == 0) {
                                "Aún no hay jornadas registradas"
                            } else {
                                "Sin jornadas para el filtro actual"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (state.totalJornadasInDb == 0) {
                                "Tocá el botón + para cargar tu primera jornada."
                            } else {
                                "Probá cambiando el período o limpiando los filtros."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (state.totalJornadasInDb > 0 && state.hasActiveSecondaryFilters) {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(onClick = onClearFilters) {
                                Text("Limpiar filtros")
                            }
                        }
                    }
                }
            }
            else -> {
                if (showMonthHeaders) {
                    for ((groupIndex, group) in monthGroups.withIndex()) {
                        item(key = "month_header_${group.monthKey}", contentType = "month_header") {
                            MonthSectionHeader(
                                label = group.label,
                                totalCount = group.jornadas.size,
                                summary = group.summary,
                                currencySymbol = currency,
                                modifier = Modifier.padding(top = if (groupIndex == 0) 2.dp else 10.dp),
                            )
                        }
                        items(
                            items = group.jornadas,
                            key = { it.id },
                            contentType = { if (density == ListDensity.CARDS) "card" else "compact" },
                        ) { jornada ->
                            val formattedDate = UiFormatters.formatJornadaDate(
                                isoDate = jornada.fecha,
                                includeYear = includeYearInDates,
                                referenceYear = referenceYear,
                            )
                            if (density == ListDensity.CARDS) {
                                JornadaCardRow(
                                    jornada = jornada,
                                    formattedDate = formattedDate,
                                    includeYear = includeYearInDates,
                                    currencySymbol = currency,
                                    onClick = { onSelectJornada(jornada.id) },
                                    modifier = Modifier.animateItem(),
                                )
                            } else {
                                Column(modifier = Modifier.animateItem()) {
                                    JornadaCompactRow(
                                        jornada = jornada,
                                        formattedDate = formattedDate,
                                        currencySymbol = currency,
                                        onClick = { onSelectJornada(jornada.id) },
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = state.jornadas,
                        key = { it.id },
                        contentType = { if (density == ListDensity.CARDS) "card" else "compact" },
                    ) { jornada ->
                        val formattedDate = UiFormatters.formatJornadaDate(
                            isoDate = jornada.fecha,
                            includeYear = includeYearInDates,
                            referenceYear = referenceYear,
                        )
                        if (density == ListDensity.CARDS) {
                            JornadaCardRow(
                                jornada = jornada,
                                formattedDate = formattedDate,
                                includeYear = includeYearInDates,
                                currencySymbol = currency,
                                onClick = { onSelectJornada(jornada.id) },
                                modifier = Modifier.animateItem(),
                            )
                        } else {
                            Column(modifier = Modifier.animateItem()) {
                                JornadaCompactRow(
                                    jornada = jornada,
                                    formattedDate = formattedDate,
                                    currencySymbol = currency,
                                    onClick = { onSelectJornada(jornada.id) },
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JornadaCardRow(
    jornada: Jornada,
    formattedDate: String,
    includeYear: Boolean,
    currencySymbol: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parsedDate = remember(jornada.fecha) {
        runCatching { LocalDate.parse(jornada.fecha) }.getOrNull()
    }

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = cardBorderStroke(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (parsedDate != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(52.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            Text(
                                text = UiFormatters.formatWeekdayShort(parsedDate),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = parsedDate.dayOfMonth.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                text = MONTH_SHORT_LABELS[parsedDate.monthValue - 1],
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EstadoBadge(estado = jornada.estado, compact = true)
                        if (includeYear && parsedDate != null) {
                            Text(
                                text = parsedDate.year.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        } else if (parsedDate == null) {
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val metaParts = buildList {
                        if (jornada.estado == Estado.ARBITRADO) {
                            jornada.partidosTotal?.let { add("${Validation.formatPartidos(it)} part.") }
                        }
                        if (jornada.certeza != Certeza.CONFIRMADO) {
                            add(jornada.certeza.label)
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (jornada.estado == Estado.ARBITRADO) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val neto = jornada.neto
                        if (neto != null) {
                            Text(
                                text = UiFormatters.formatMoney(neto, currencySymbol),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = if (neto < 0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                            )
                            val bruto = jornada.bruto
                            if (bruto != null && jornada.totalDescuentos > 0) {
                                Text(
                                    text = "${UiFormatters.formatInt(bruto)} \u2212 ${UiFormatters.formatInt(jornada.totalDescuentos)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Text(
                                text = "Sin monto",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            jornada.nota?.takeIf { it.isNotBlank() }?.let { nota ->
                Text(
                    text = nota,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun JornadaCompactRow(
    jornada: Jornada,
    formattedDate: String,
    currencySymbol: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                EstadoBadge(estado = jornada.estado, compact = true)
            }

            if (jornada.estado == Estado.ARBITRADO) {
                val neto = jornada.neto
                if (neto != null) {
                    Text(
                        text = UiFormatters.formatMoney(neto, currencySymbol),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (neto < 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = "Sin monto",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        val secondaryParts = buildList {
            if (jornada.estado == Estado.ARBITRADO) {
                jornada.partidosTotal?.let { add("${Validation.formatPartidos(it)}p") }
                if (jornada.bruto != null && jornada.totalDescuentos > 0) {
                    add("${UiFormatters.formatInt(jornada.bruto)}\u2212${UiFormatters.formatInt(jornada.totalDescuentos)}")
                }
            }
            if (jornada.certeza != Certeza.CONFIRMADO) {
                add(jornada.certeza.label)
            }
            jornada.nota?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (secondaryParts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = secondaryParts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MonthSectionHeader(
    label: String,
    totalCount: Int,
    summary: StatsSummary,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val countLabel = if (totalCount == 1) "1 jorn" else "$totalCount jorn"
        val metaText = if (summary.jornadas > 0) {
            "$countLabel · ${UiFormatters.formatMoney(summary.neto, currencySymbol)}"
        } else {
            countLabel
        }
        Text(
            text = metaText,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
