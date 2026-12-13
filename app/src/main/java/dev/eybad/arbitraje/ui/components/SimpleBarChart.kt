package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.PeriodStats
import dev.eybad.arbitraje.ui.format.UiFormatters
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun SimpleBarChart(
    items: List<PeriodStats>,
    currencySymbol: String,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    onSelectIndex: ((Int) -> Unit)? = null,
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

    var internalSelected by remember(items) { mutableIntStateOf(items.lastIndex) }
    val safeIndex = (selectedIndex ?: internalSelected).coerceIn(0, items.lastIndex)
    val selected = items[safeIndex]
    val haptics = LocalHapticFeedback.current
    val currentSafeIndex by rememberUpdatedState(safeIndex)
    val currentOnSelect by rememberUpdatedState(onSelectIndex)

    val selectSlot: (Int, Boolean) -> Unit = { tapped, withHaptic ->
        val clamped = tapped.coerceIn(0, items.lastIndex)
        if (clamped != currentSafeIndex) {
            if (withHaptic) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            internalSelected = clamped
            currentOnSelect?.invoke(clamped)
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    // High-opacity secondary tint maintains >= 3:1 contrast against surfaceContainerLow in light & dark themes.
    val unselectedBarColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
    val negativeSelectedColor = MaterialTheme.colorScheme.error
    val negativeUnselectedColor = MaterialTheme.colorScheme.error.copy(alpha = 0.68f)
    val axisColor = MaterialTheme.colorScheme.outline
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    val chartSummaryDescription = remember(selected, currencySymbol) {
        "Gráfico de barras. Seleccionado ${UiFormatters.formatPeriodFull(selected.periodo)}: " +
            "neto ${UiFormatters.formatMoney(selected.neto, currencySymbol)}, " +
            "bruto ${UiFormatters.formatInt(selected.bruto)}, " +
            "descuentos ${UiFormatters.formatDiscountCompact(selected.descuentos)}."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartSummaryDescription },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = UiFormatters.formatPeriodFull(selected.periodo),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detailLine = buildString {
                        append("${selected.jornadas} jorn.")
                        append(" · Bruto ${UiFormatters.formatInt(selected.bruto)}")
                        if (selected.descuentos > 0) {
                            append(" · Desc ${UiFormatters.formatDiscountCompact(selected.descuentos)}")
                        }
                    }
                    Text(
                        text = detailLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = UiFormatters.formatMoney(selected.neto, currencySymbol),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (selected.neto < 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    maxLines = 1,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .pointerInput(items) {
                    detectTapGestures { offset ->
                        if (items.isNotEmpty() && size.width > 0) {
                            val slotWidth = size.width.toFloat() / items.size.toFloat()
                            val tapped = (offset.x / slotWidth).toInt()
                            selectSlot(tapped, false)
                        }
                    }
                }
                .pointerInput(items) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        if (items.isNotEmpty() && size.width > 0) {
                            val slotWidth = size.width.toFloat() / items.size.toFloat()
                            val dragged = (change.position.x / slotWidth).toInt()
                            selectSlot(dragged, true)
                        }
                    }
                }
                .drawWithCache {
                    val count = items.size
                    val slotWidth = size.width / count.toFloat()
                    val maxAllowedWidth = (slotWidth * 0.72f).coerceAtLeast(3.dp.toPx())
                    val barWidth = min(32.dp.toPx(), maxAllowedWidth)
                    val topPad = 10.dp.toPx()
                    val bottomPad = 10.dp.toPx()
                    val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                    val maxVal = max(0, items.maxOf { it.neto })
                    val minVal = min(0, items.minOf { it.neto })
                    val allZero = maxVal == 0 && minVal == 0
                    val range = (maxVal - minVal).coerceAtLeast(1)
                    val zeroY = if (allZero) {
                        size.height - bottomPad
                    } else {
                        topPad + (maxVal.toFloat() / range.toFloat()) * usableHeight
                    }
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    val minNonZeroBar = 4.dp.toPx()
                    val zeroBarHeight = 2.dp.toPx()
                    val gridStroke = 1.dp.toPx()

                    onDrawBehind {
                        if (!allZero && maxVal > 0) {
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, topPad),
                                end = Offset(size.width, topPad),
                                strokeWidth = gridStroke,
                            )
                            val midY = topPad + (zeroY - topPad) / 2f
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = gridStroke,
                            )
                        }

                        drawLine(
                            color = axisColor,
                            start = Offset(0f, zeroY),
                            end = Offset(size.width, zeroY),
                            strokeWidth = 1.25.dp.toPx(),
                        )

                        items.forEachIndexed { index, item ->
                            val isSelected = index == safeIndex
                            val centerX = slotWidth * index + slotWidth / 2f
                            val left = centerX - barWidth / 2f
                            val rawHeight = (abs(item.neto).toFloat() / range.toFloat()) * usableHeight
                            val barHeight = when {
                                item.neto == 0 -> zeroBarHeight
                                else -> rawHeight.coerceAtLeast(minNonZeroBar)
                            }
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
                },
        )

        val labelStride = when {
            items.size <= 6 -> 1
            items.size <= 12 -> 2
            else -> ((items.size + 5) / 6).coerceAtLeast(2)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val isSelected = index == safeIndex
                val onStride = index % labelStride == 0
                val isLastWithoutOverlap = index == items.lastIndex &&
                    (items.lastIndex % labelStride) >= (labelStride / 2).coerceAtLeast(1)
                val nearSelected = !isSelected && abs(index - safeIndex) == 1 && items.size > 6
                val showLabel = isSelected || (!nearSelected && (onStride || isLastWithoutOverlap))

                Text(
                    text = if (showLabel) UiFormatters.formatPeriodShort(item.periodo) else "",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun BulletComparisonCard(
    periodLabel: String,
    currentNeto: Int,
    baselineAverageNeto: Int,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val barColor = if (currentNeto < 0) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val markerColor = MaterialTheme.colorScheme.onSurface
    val deltaText = UiFormatters.formatDeltaPercent(currentNeto, baselineAverageNeto)

    SectionCard(
        modifier = modifier,
        title = "Comparativa mensual",
        subtitle = "$periodLabel frente al promedio de los últimos 6 meses",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = UiFormatters.formatMoney(currentNeto, currencySymbol),
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = barColor,
                )
                Text(
                    text = "Prom. 6m: ${UiFormatters.formatMoney(baselineAverageNeto, currencySymbol)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (deltaText != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (currentNeto >= baselineAverageNeto) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (currentNeto >= baselineAverageNeto) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .drawWithCache {
                    val maxScale = max(max(currentNeto, baselineAverageNeto), 1).toFloat()
                    val currentFraction = (currentNeto.coerceAtLeast(0) / maxScale).coerceIn(0f, 1f)
                    val baselineFraction = (baselineAverageNeto.coerceAtLeast(0) / maxScale).coerceIn(0f, 1f)
                    val trackHeight = 10.dp.toPx()
                    val trackTop = (size.height - trackHeight) / 2f
                    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    val markerX = (baselineFraction * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())

                    onDrawBehind {
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(0f, trackTop),
                            size = Size(size.width, trackHeight),
                            cornerRadius = radius,
                        )
                        val fillWidth = (currentFraction * size.width).coerceAtLeast(
                            if (currentNeto > 0) 4.dp.toPx() else 0f,
                        )
                        if (fillWidth > 0f) {
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(0f, trackTop),
                                size = Size(fillWidth, trackHeight),
                                cornerRadius = radius,
                            )
                        }
                        drawLine(
                            color = markerColor,
                            start = Offset(markerX, 2.dp.toPx()),
                            end = Offset(markerX, size.height - 2.dp.toPx()),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                },
        )
    }
}
