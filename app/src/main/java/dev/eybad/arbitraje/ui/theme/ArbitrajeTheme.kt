package dev.eybad.arbitraje.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.eybad.arbitraje.data.prefs.AppPalette
import dev.eybad.arbitraje.data.prefs.AppPreferences
import dev.eybad.arbitraje.data.prefs.CardStyle
import dev.eybad.arbitraje.data.prefs.MotionSpeed
import dev.eybad.arbitraje.data.prefs.ThemeMode

@Immutable
data class AppMotionSpec(
    val fastMs: Int,
    val mediumMs: Int,
    val chartMs: Int,
    val enabled: Boolean,
)

fun motionSpecFor(speed: MotionSpeed, systemAnimatorScale: Float = 1f): AppMotionSpec =
    when {
        speed == MotionSpeed.REDUCED || systemAnimatorScale == 0f ->
            AppMotionSpec(fastMs = 0, mediumMs = 0, chartMs = 0, enabled = false)
        speed == MotionSpeed.STANDARD ->
            AppMotionSpec(fastMs = 210, mediumMs = 260, chartMs = 280, enabled = true)
        else ->
            AppMotionSpec(fastMs = 150, mediumMs = 200, chartMs = 220, enabled = true)
    }

val LocalMotionSpec = staticCompositionLocalOf {
    motionSpecFor(MotionSpeed.FAST)
}
val LocalCardStyle = staticCompositionLocalOf { CardStyle.TONAL }
val LocalHapticsEnabled = staticCompositionLocalOf { true }
val LocalShowChartAverageLine = staticCompositionLocalOf { true }
val LocalIsMonochromeTheme = staticCompositionLocalOf { false }

class AppHaptics(
    private val delegate: HapticFeedback,
    private val enabled: Boolean,
) {
    fun perform(type: HapticFeedbackType) {
        if (enabled) {
            delegate.performHapticFeedback(type)
        }
    }

    fun lightTap() {
        perform(HapticFeedbackType.TextHandleMove)
    }

    fun confirm() {
        perform(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberAppHaptics(): AppHaptics {
    val delegate = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(delegate, enabled) { AppHaptics(delegate, enabled) }
}

@Composable
fun cardBorderStroke(): BorderStroke? = if (LocalCardStyle.current == CardStyle.OUTLINED) {
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
} else {
    null
}

private val BaseTypography = Typography()

private val ArbitrajeTypography = Typography(
    headlineLarge = BaseTypography.headlineLarge.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = BaseTypography.headlineMedium.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = BaseTypography.headlineSmall.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = BaseTypography.titleLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = BaseTypography.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = BaseTypography.titleSmall.copy(
        fontWeight = FontWeight.SemiBold,
    ),
    labelLarge = BaseTypography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
    ),
)

private val ArbitrajeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ArbitrajeTheme(
    preferences: AppPreferences,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val dynamicActive = preferences.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val baseColorScheme = if (dynamicActive) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        Palettes.colorSchemeFor(preferences.palette, darkTheme)
    }
    val colorScheme = if (darkTheme && preferences.oledDarkBackground) {
        Palettes.applyOledDark(baseColorScheme)
    } else {
        baseColorScheme
    }

    val systemAnimatorScale = remember(context) {
        readSystemAnimatorScale(context)
    }
    val motionSpec = remember(preferences.motionSpeed, systemAnimatorScale) {
        motionSpecFor(preferences.motionSpeed, systemAnimatorScale)
    }
    val isMonochrome = !dynamicActive && preferences.palette == AppPalette.MONOCHROME

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalMotionSpec provides motionSpec,
        LocalCardStyle provides preferences.cardStyle,
        LocalHapticsEnabled provides preferences.hapticsEnabled,
        LocalShowChartAverageLine provides preferences.showChartAverageLine,
        LocalIsMonochromeTheme provides isMonochrome,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ArbitrajeTypography,
            shapes = ArbitrajeShapes,
            content = content,
        )
    }
}

fun readSystemAnimatorScale(context: Context): Float = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
}.getOrDefault(1f)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
