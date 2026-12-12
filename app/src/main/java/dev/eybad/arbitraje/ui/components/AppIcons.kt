package dev.eybad.arbitraje.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import dev.eybad.arbitraje.R

object AppIcons {
    val Add: Int = R.drawable.ic_add
    val ArrowDown: Int = R.drawable.ic_arrow_down
    val ArrowUp: Int = R.drawable.ic_arrow_up
    val Back: Int = R.drawable.ic_back
    val Calendar: Int = R.drawable.ic_calendar
    val ChevronLeft: Int = R.drawable.ic_chevron_left
    val ChevronRight: Int = R.drawable.ic_chevron_right
    val Close: Int = R.drawable.ic_close
    val Data: Int = R.drawable.ic_data
    val Delete: Int = R.drawable.ic_delete
    val Download: Int = R.drawable.ic_download
    val Edit: Int = R.drawable.ic_edit
    val List: Int = R.drawable.ic_list
    val More: Int = R.drawable.ic_more
    val Print: Int = R.drawable.ic_print
    val Search: Int = R.drawable.ic_search
    val Settings: Int = R.drawable.ic_settings
    val Share: Int = R.drawable.ic_share
    val Stats: Int = R.drawable.ic_stats
    val Upload: Int = R.drawable.ic_upload
}

@Composable
fun AppIcon(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}
