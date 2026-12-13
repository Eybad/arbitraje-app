package dev.eybad.arbitraje.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.ui.theme.LocalMotionSpec
import dev.eybad.arbitraje.ui.theme.rememberAppHaptics

@Composable
fun PeriodStepper(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onJumpToToday: (() -> Unit)? = null,
) {
    val motion = LocalMotionSpec.current
    val haptics = rememberAppHaptics()
    var direction by remember { mutableIntStateOf(1) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 2.dp),
        ) {
            IconButton(
                onClick = {
                    direction = -1
                    haptics.lightTap()
                    onPrevious()
                },
                modifier = Modifier.size(40.dp),
            ) {
                AppIcon(
                    resId = AppIcons.ChevronLeft,
                    contentDescription = "Período anterior",
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedContent(
                targetState = label,
                transitionSpec = {
                    if (!motion.enabled) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        val dur = motion.fastMs
                        (slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { width ->
                            (width / 5) * direction
                        } + fadeIn(tween(dur))) togetherWith
                            (slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { width ->
                                -(width / 5) * direction
                            } + fadeOut(tween(dur)))
                    }
                },
                label = "period_stepper_label",
            ) { currentLabel ->
                Text(
                    text = currentLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 88.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (onJumpToToday != null) {
                                Modifier.clickable {
                                    haptics.lightTap()
                                    onJumpToToday()
                                }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
            IconButton(
                onClick = {
                    direction = 1
                    haptics.lightTap()
                    onNext()
                },
                modifier = Modifier.size(40.dp),
            ) {
                AppIcon(
                    resId = AppIcons.ChevronRight,
                    contentDescription = "Período siguiente",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
