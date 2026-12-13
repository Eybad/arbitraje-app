package dev.eybad.arbitraje.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.EstadoColorGroup
import dev.eybad.arbitraje.domain.PeriodStats
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.theme.LocalIsDarkTheme
import dev.eybad.arbitraje.ui.theme.LocalIsMonochromeTheme
import dev.eybad.arbitraje.ui.theme.LocalMotionSpec
import dev.eybad.arbitraje.ui.theme.LocalShowChartAverageLine
import dev.eybad.arbitraje.ui.theme.Palettes
import dev.eybad.arbitraje.ui.theme.rememberAppHaptics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ChartMetric(val label: String) {
    NETO("Neto"),
    BRUTO("Bruto"),
    PARTIDOS("Partidos"),
}

@Composable
fun SimpleBarChart(
    items: List<PeriodStats>,
    currencySymbol: String,
    modifier: Modifier = Modifier,
    metric: ChartMetric = ChartMetric.NETO,
    showAverageLine: Boolean = LocalShowChartAverageLine.current,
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
    val haptics = rememberAppHaptics()
    val motion = LocalMotionSpec.current
    val currentSafeIndex by rememberUpdatedState(safeIndex)
    val currentOnSelect by rememberUpdatedState(onSelectIndex)

    val metricValues = remember(items, metric) {
        items.map { item ->
            when (metric) {
                ChartMetric.NETO -> item.neto.toFloat()
                ChartMetric.BRUTO -> item.bruto.toFloat()
                ChartMetric.PARTIDOS -> (item.partidos ?: 0.0).toFloat()
            }
        }
    }

    val averageValue = remember(metricValues) {
        if (metricValues.size >= 2) {
            (metricValues.sum() / metricValues.size.toFloat())
        } else {
            null
        }
    }

    val barGrowth = remember { Animatable(1f) }
    LaunchedEffect(items, metric, motion.enabled, motion.chartMs) {
        if (motion.enabled && motion.chartMs > 0) {
            barGrowth.snapTo(0f)
            barGrowth.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = motion.chartMs, easing = FastOutSlowInEasing),
            )
        } else {
            barGrowth.snapTo(1f)
        }
    }

    val selectSlot: (Int, Boolean) -> Unit = { tapped, withHaptic ->
        val clamped = tapped.coerceIn(0, items.lastIndex)
        if (clamped != currentSafeIndex) {
            if (withHaptic) {
                haptics.lightTap()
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val avgLineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    val selectedDisplayValue = when (metric) {
        ChartMetric.NETO -> UiFormatters.formatMoney(selected.neto, currencySymbol)
        ChartMetric.BRUTO -> UiFormatters.formatMoney(selected.bruto, currencySymbol)
        ChartMetric.PARTIDOS -> "${Validation.formatPartidos(selected.partidos)} part."
    }
    val selectedIsNegative = metric == ChartMetric.NETO && selected.neto < 0

    val averageLabel = remember(averageValue, metric, currencySymbol, showAverageLine) {
        if (!showAverageLine || averageValue == null) {
            null
        } else {
            when (metric) {
                ChartMetric.NETO, ChartMetric.BRUTO ->
                    "Prom. ${UiFormatters.formatMoney(averageValue.roundToInt(), currencySymbol)}"
                ChartMetric.PARTIDOS ->
                    "Prom. ${Validation.formatPartidos(averageValue.toDouble())} part."
            }
        }
    }

    val chartSummaryDescription = remember(selected, currencySymbol, metric, selectedDisplayValue) {
        "Gráfico de barras (${metric.label}). Seleccionado ${UiFormatters.formatPeriodFull(selected.periodo)}: " +
            "$selectedDisplayValue, bruto ${UiFormatters.formatInt(selected.bruto)}, " +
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
                        if (metric == ChartMetric.PARTIDOS) {
                            append(" · Neto ${UiFormatters.formatMoney(selected.neto, currencySymbol)}")
                        } else {
                            append(" · Bruto ${UiFormatters.formatInt(selected.bruto)}")
                            if (selected.descuentos > 0) {
                                append(" · Desc ${UiFormatters.formatDiscountCompact(selected.descuentos)}")
                            }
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
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = selectedDisplayValue,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (selectedIsNegative) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                    )
                    if (averageLabel != null) {
                        Text(
                            text = averageLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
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
                    val count = metricValues.size
                    val slotWidth = size.width / count.toFloat()
                    val maxAllowedWidth = (slotWidth * 0.72f).coerceAtLeast(3.dp.toPx())
                    val barWidth = min(32.dp.toPx(), maxAllowedWidth)
                    val topPad = 10.dp.toPx()
                    val bottomPad = 10.dp.toPx()
                    val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                    val maxVal = max(0f, metricValues.maxOrNull() ?: 0f)
                    val minVal = min(0f, metricValues.minOrNull() ?: 0f)
                    val allZero = maxVal == 0f && minVal == 0f
                    val range = (maxVal - minVal).coerceAtLeast(1f)
                    val zeroY = if (allZero) {
                        size.height - bottomPad
                    } else {
                        topPad + (maxVal / range) * usableHeight
                    }
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    val minNonZeroBar = 4.dp.toPx()
                    val zeroBarHeight = 2.dp.toPx()
                    val gridStroke = 1.dp.toPx()
                    val axisStroke = 1.25.dp.toPx()
                    val avgStroke = Stroke(
                        width = 1.25.dp.toPx(),
                        pathEffect = dashEffect,
                    )

                    val averagePath = if (showAverageLine && averageValue != null && !allZero) {
                        val avgY = (zeroY - (averageValue / range) * usableHeight)
                            .coerceIn(topPad, size.height - bottomPad)
                        Path().apply {
                            moveTo(0f, avgY)
                            lineTo(size.width, avgY)
                        }
                    } else {
                        null
                    }

                    onDrawBehind {
                        // Read Animatable strictly in draw phase to avoid recomposition during bar growth.
                        val progress = barGrowth.value

                        if (!allZero && maxVal > 0f) {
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
                            strokeWidth = axisStroke,
                        )

                        metricValues.forEachIndexed { index, value ->
                            val isSelected = index == safeIndex
                            val centerX = slotWidth * index + slotWidth / 2f
                            val left = centerX - barWidth / 2f
                            val rawHeight = (abs(value) / range) * usableHeight
                            val targetBarHeight = when {
                                value == 0f -> zeroBarHeight
                                else -> rawHeight.coerceAtLeast(minNonZeroBar)
                            }
                            val barHeight = if (value == 0f) {
                                zeroBarHeight
                            } else {
                                (targetBarHeight * progress).coerceAtLeast(0f)
                            }
                            if (barHeight > 0f) {
                                val topY = if (value >= 0f) zeroY - barHeight else zeroY
                                val fillColor = when {
                                    value < 0f && isSelected -> negativeSelectedColor
                                    value < 0f -> negativeUnselectedColor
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

                        if (averagePath != null) {
                            drawPath(
                                path = averagePath,
                                color = avgLineColor,
                                style = avgStroke,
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
    val motion = LocalMotionSpec.current
    val isDark = LocalIsDarkTheme.current
    val isMonochrome = LocalIsMonochromeTheme.current

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val barColor = if (currentNeto < 0) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val markerColor = MaterialTheme.colorScheme.onSurface
    val deltaText = UiFormatters.formatDeltaPercent(currentNeto, baselineAverageNeto)
    val isPositiveOrEqual = currentNeto >= baselineAverageNeto

    val pillContainerColor = when {
        !isPositiveOrEqual -> MaterialTheme.colorScheme.errorContainer
        isMonochrome -> Palettes.estadoColors(EstadoColorGroup.OK, isDark).container
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val pillContentColor = when {
        !isPositiveOrEqual -> MaterialTheme.colorScheme.onErrorContainer
        isMonochrome -> Palettes.estadoColors(EstadoColorGroup.OK, isDark).content
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    val barProgress = remember { Animatable(1f) }
    LaunchedEffect(currentNeto, baselineAverageNeto, motion.enabled, motion.chartMs) {
        if (motion.enabled && motion.chartMs > 0) {
            barProgress.snapTo(0f)
            barProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = motion.chartMs, easing = FastOutSlowInEasing),
            )
        } else {
            barProgress.snapTo(1f)
        }
    }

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
                    color = pillContainerColor,
                    contentColor = pillContentColor,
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
                    val minFillPx = 4.dp.toPx()
                    val markerPad = 2.dp.toPx()
                    val markerStroke = 2.5.dp.toPx()

                    onDrawBehind {
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(0f, trackTop),
                            size = Size(size.width, trackHeight),
                            cornerRadius = radius,
                        )
                        val targetWidth = (currentFraction * size.width).coerceAtLeast(
                            if (currentNeto > 0) minFillPx else 0f,
                        )
                        val fillWidth = targetWidth * barProgress.value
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
                            start = Offset(markerX, markerPad),
                            end = Offset(markerX, size.height - markerPad),
                            strokeWidth = markerStroke,
                            cap = StrokeCap.Round,
                        )
                    }
                },
        )
    }
}
