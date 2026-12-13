package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.ui.theme.LocalIsDarkTheme
import dev.eybad.arbitraje.ui.theme.Palettes

@Composable
fun EstadoBadge(
    estado: Estado,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = Palettes.estadoColors(estado.colorGroup, LocalIsDarkTheme.current)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = colors.container,
        contentColor = colors.content,
    ) {
        Text(
            text = estado.label,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp,
            ),
        )
    }
}

@Composable
fun EstadoColorDot(
    estado: Estado,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
) {
    val colors = Palettes.estadoColors(estado.colorGroup, LocalIsDarkTheme.current)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.content),
    )
}
