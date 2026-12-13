package dev.eybad.arbitraje.ui.screens.jornadas

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dev.eybad.arbitraje.domain.StatsSummary
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.ui.components.EstadoBadge
import dev.eybad.arbitraje.ui.components.FilterBar
import dev.eybad.arbitraje.ui.components.KpiStrip
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.PeriodFilterMode
import java.time.LocalDate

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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                            currencySymbol = currency,
                            onClick = { onSelectJornada(jornada.id) },
                        )
                    } else {
                        JornadaCompactRow(
                            jornada = jornada,
                            formattedDate = formattedDate,
                            currencySymbol = currency,
                            onClick = { onSelectJornada(jornada.id) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    currencySymbol: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EstadoBadge(estado = jornada.estado, compact = true)
                        if (jornada.estado == Estado.ARBITRADO) {
                            val partidosText = jornada.partidosTotal?.let {
                                "${Validation.formatPartidos(it)} part."
                            }
                            if (partidosText != null) {
                                Text(
                                    text = partidosText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (jornada.certeza != Certeza.CONFIRMADO) {
                            Text(
                                text = "· ${jornada.certeza.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                    style = MaterialTheme.typography.bodyMedium,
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
