package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.StatsSummary
import dev.eybad.arbitraje.domain.Validation

@Composable
fun KpiStrip(
    summary: StatsSummary,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    val descText = if (summary.descuentos > 0) {
        "-${summary.descuentos} $currencySymbol"
    } else {
        "0 $currencySymbol"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KpiChipCard(
            label = "Neto",
            value = "${summary.neto} $currencySymbol",
            highlighted = true,
        )
        KpiChipCard(
            label = "Jornadas arb",
            value = summary.jornadas.toString(),
        )
        KpiChipCard(
            label = "Partidos",
            value = Validation.formatPartidos(summary.partidos),
        )
        KpiChipCard(
            label = "Bruto",
            value = "${summary.bruto} $currencySymbol",
        )
        KpiChipCard(
            label = "Desc",
            value = descText,
            isNegative = summary.descuentos > 0,
        )
    }
}

@Composable
private fun KpiChipCard(
    label: String,
    value: String,
    highlighted: Boolean = false,
    isNegative: Boolean = false,
) {
    val containerColor = when {
        highlighted -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val contentColor = when {
        highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        isNegative -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val labelColor = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
            )
        }
    }
}
