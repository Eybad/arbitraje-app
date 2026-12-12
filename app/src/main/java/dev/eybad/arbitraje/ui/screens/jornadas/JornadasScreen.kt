package dev.eybad.arbitraje.ui.screens.jornadas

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.prefs.ListDensity
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.ui.components.EstadoBadge
import dev.eybad.arbitraje.ui.components.FilterBar
import dev.eybad.arbitraje.ui.components.KpiStrip
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.PeriodFilterMode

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
) {
    val currency = state.preferences.currencySymbol
    val density = state.preferences.listDensity

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        KpiStrip(
            summary = state.stats.resumen,
            currencySymbol = currency,
        )
        Spacer(modifier = Modifier.height(10.dp))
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
        )
        Spacer(modifier = Modifier.height(8.dp))

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            state.jornadas.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (state.totalJornadasInDb == 0) {
                                "Aún no hay jornadas registradas"
                            } else {
                                "Sin jornadas para el filtro actual"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (state.totalJornadasInDb == 0) {
                                "Tocá el botón + para cargar tu primera jornada."
                            } else {
                                "Probá cambiando el período o limpiando los filtros."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(
                        if (density == ListDensity.CARDS) 10.dp else 0.dp,
                    ),
                ) {
                    items(items = state.jornadas, key = { it.id }) { jornada ->
                        if (density == ListDensity.CARDS) {
                            JornadaCardRow(
                                jornada = jornada,
                                currencySymbol = currency,
                                onClick = { onSelectJornada(jornada.id) },
                            )
                        } else {
                            JornadaCompactRow(
                                jornada = jornada,
                                currencySymbol = currency,
                                onClick = { onSelectJornada(jornada.id) },
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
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
    currencySymbol: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = jornada.fecha,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                EstadoBadge(estado = jornada.estado)
            }

            if (jornada.estado == Estado.ARBITRADO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val partidosLabel = jornada.partidosTotal?.let {
                        "${Validation.formatPartidos(it)} part."
                    } ?: "Sin partidos"
                    Text(
                        text = partidosLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val moneySummary = formatMoneySummary(jornada, currencySymbol)
                    Text(
                        text = moneySummary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            jornada.nota?.takeIf { it.isNotBlank() }?.let { nota ->
                Text(
                    text = nota,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun JornadaCompactRow(
    jornada: Jornada,
    currencySymbol: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = jornada.fecha,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                EstadoBadge(estado = jornada.estado, compact = true)
            }

            if (jornada.estado == Estado.ARBITRADO && jornada.neto != null) {
                Text(
                    text = "${jornada.neto} $currencySymbol",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        val secondaryParts = buildList {
            if (jornada.estado == Estado.ARBITRADO) {
                jornada.partidosTotal?.let { add("${Validation.formatPartidos(it)}p") }
                if (jornada.bruto != null && jornada.totalDescuentos > 0) {
                    add("${jornada.bruto}-${jornada.totalDescuentos}")
                }
            }
            jornada.nota?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (secondaryParts.isNotEmpty()) {
            Text(
                text = secondaryParts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatMoneySummary(jornada: Jornada, currencySymbol: String): String {
    val bruto = jornada.bruto ?: return "Sin monto"
    val desc = jornada.totalDescuentos
    val neto = jornada.neto ?: bruto
    return if (desc > 0) {
        "$bruto − $desc = $neto $currencySymbol"
    } else {
        "$neto $currencySymbol"
    }
}
