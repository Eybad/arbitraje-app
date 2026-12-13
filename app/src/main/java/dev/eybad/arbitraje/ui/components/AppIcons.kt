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
    @DrawableRes val Add: Int = R.drawable.ic_add
    @DrawableRes val ArrowDown: Int = R.drawable.ic_arrow_down
    @DrawableRes val ArrowUp: Int = R.drawable.ic_arrow_up
    @DrawableRes val Back: Int = R.drawable.ic_back
    @DrawableRes val Calendar: Int = R.drawable.ic_calendar
    @DrawableRes val ChevronLeft: Int = R.drawable.ic_chevron_left
    @DrawableRes val ChevronRight: Int = R.drawable.ic_chevron_right
    @DrawableRes val Close: Int = R.drawable.ic_close
    @DrawableRes val Code: Int = R.drawable.ic_code
    @DrawableRes val Data: Int = R.drawable.ic_data
    @DrawableRes val Database: Int = R.drawable.ic_database
    @DrawableRes val Delete: Int = R.drawable.ic_delete
    @DrawableRes val Document: Int = R.drawable.ic_document
    @DrawableRes val Download: Int = R.drawable.ic_download
    @DrawableRes val Edit: Int = R.drawable.ic_edit
    @DrawableRes val ExpandLess: Int = R.drawable.ic_expand_less
    @DrawableRes val ExpandMore: Int = R.drawable.ic_expand_more
    @DrawableRes val Filter: Int = R.drawable.ic_filter
    @DrawableRes val Info: Int = R.drawable.ic_info
    @DrawableRes val List: Int = R.drawable.ic_list
    @DrawableRes val More: Int = R.drawable.ic_more
    @DrawableRes val Palette: Int = R.drawable.ic_palette
    @DrawableRes val Print: Int = R.drawable.ic_print
    @DrawableRes val Repeat: Int = R.drawable.ic_repeat
    @DrawableRes val Search: Int = R.drawable.ic_search
    @DrawableRes val Settings: Int = R.drawable.ic_settings
    @DrawableRes val Share: Int = R.drawable.ic_share
    @DrawableRes val Stats: Int = R.drawable.ic_stats
    @DrawableRes val Table: Int = R.drawable.ic_table
    @DrawableRes val Tag: Int = R.drawable.ic_tag
    @DrawableRes val Tune: Int = R.drawable.ic_tune
    @DrawableRes val Upload: Int = R.drawable.ic_upload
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
