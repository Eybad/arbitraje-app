package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.PeriodStats
import kotlin.math.max
import kotlin.math.min

@Composable
fun SimpleBarChart(
    items: List<PeriodStats>,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Text(
            text = "Sin datos monetarios para graficar en este período.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 12.dp),
        )
        return
    }

    var selectedIndex by remember(items) { mutableIntStateOf(items.lastIndex) }
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val selected = items[safeIndex]

    val primaryColor = MaterialTheme.colorScheme.primary
    val unselectedBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val negativeSelectedColor = MaterialTheme.colorScheme.error
    val negativeUnselectedColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    val axisColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = selected.periodo,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${selected.jornadas} jorn. · Bruto ${selected.bruto} · Desc -${selected.descuentos}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${selected.neto} $currencySymbol",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (selected.neto < 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .pointerInput(items) {
                    detectTapGestures { offset ->
                        if (items.isNotEmpty() && size.width > 0) {
                            val slotWidth = size.width.toFloat() / items.size.toFloat()
                            val tapped = (offset.x / slotWidth).toInt().coerceIn(0, items.lastIndex)
                            selectedIndex = tapped
                        }
                    }
                },
        ) {
            val count = items.size
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.62f).coerceIn(8.dp.toPx(), 44.dp.toPx())
            val topPad = 8.dp.toPx()
            val bottomPad = 8.dp.toPx()
            val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            val maxVal = max(0, items.maxOf { it.neto })
            val minVal = min(0, items.minOf { it.neto })
            val range = (maxVal - minVal).coerceAtLeast(1)
            val zeroY = topPad + (maxVal.toFloat() / range.toFloat()) * usableHeight

            drawLine(
                color = axisColor,
                start = Offset(0f, zeroY),
                end = Offset(size.width, zeroY),
                strokeWidth = 1.dp.toPx(),
            )

            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            items.forEachIndexed { index, item ->
                val isSelected = index == safeIndex
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f

                val rawHeight = (kotlin.math.abs(item.neto).toFloat() / range.toFloat()) * usableHeight
                val barHeight = if (item.neto == 0) 3.dp.toPx() else rawHeight.coerceAtLeast(4.dp.toPx())
                val topY = if (item.neto >= 0) zeroY - barHeight else zeroY

                val fillColor = when {
                    item.neto < 0 && isSelected -> negativeSelectedColor
                    item.neto < 0 -> negativeUnselectedColor
                    isSelected -> primaryColor
                    else -> unselectedBarColor
                }

                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(left, topY),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner,
                )
            }
        }

        val labelStride = when {
            items.size <= 6 -> 1
            items.size <= 12 -> 2
            else -> (items.size / 6).coerceAtLeast(2)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val showLabel = index == safeIndex || index % labelStride == 0 || index == items.lastIndex
                Text(
                    text = if (showLabel) shortPeriodLabel(item.periodo) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == safeIndex) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (index == safeIndex) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun shortPeriodLabel(periodo: String): String =
    if (periodo.length == 7 && periodo[4] == '-') {
        periodo.substring(5)
    } else {
        periodo
    }
