package dev.eybad.arbitraje.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.ui.theme.LocalIsDarkTheme
import dev.eybad.arbitraje.ui.theme.LocalMotionSpec
import dev.eybad.arbitraje.ui.theme.rememberAppHaptics
import kotlin.math.roundToInt

@Composable
fun <T> TonalSegmentedControl(
    options: List<T>,
    selectedOption: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    compact: Boolean = false,
) {
    if (options.isEmpty()) return

    val selectedIndex = options.indexOf(selectedOption).coerceAtLeast(0)
    val motion = LocalMotionSpec.current
    val haptics = rememberAppHaptics()
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current

    val trackShape = RoundedCornerShape(if (compact) 11.dp else 14.dp)
    val pillShape = RoundedCornerShape(if (compact) 9.dp else 11.dp)
    val trackPadding = 3.dp
    val indicatorColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .selectableGroup(),
        shape = trackShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(trackPadding),
        ) {
            val count = options.size
            val segmentWidthDp = maxWidth / count
            val segmentWidthPx = with(density) { segmentWidthDp.toPx() }
            val targetOffsetPx = (selectedIndex * segmentWidthPx).roundToInt()

            val animatedOffsetPx by animateIntAsState(
                targetValue = targetOffsetPx,
                animationSpec = if (motion.enabled) {
                    tween(durationMillis = motion.fastMs, easing = FastOutSlowInEasing)
                } else {
                    snap()
                },
                label = "segmented_indicator_offset",
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(animatedOffsetPx, 0) }
                    .width(segmentWidthDp)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(indicatorColor),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                options.forEach { option ->
                    val isSelected = option == selectedOption
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = if (motion.enabled) {
                            tween(durationMillis = motion.fastMs)
                        } else {
                            snap()
                        },
                        label = "segmented_text_color",
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.lightTap()
                                    }
                                    onSelect(option)
                                },
                            )
                            .padding(horizontal = if (compact) 6.dp else 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = optionLabel(option),
                            style = if (compact) {
                                MaterialTheme.typography.labelMedium
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
