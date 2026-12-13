package dev.eybad.arbitraje.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.eybad.arbitraje.data.prefs.AppPalette
import dev.eybad.arbitraje.domain.EstadoColorGroup

data class SemanticBadgeColors(
    val container: Color,
    val content: Color,
)

val LocalIsDarkTheme = staticCompositionLocalOf { false }

object Palettes {

    private val emeraldLight = lightColorScheme(
        primary = Color(0xFF0E6B47),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFA2F4C8),
        onPrimaryContainer = Color(0xFF002113),
        secondary = Color(0xFF4D6357),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCFE9D9),
        onSecondaryContainer = Color(0xFF0A1F16),
        tertiary = Color(0xFF3D6373),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFC1E8FB),
        onTertiaryContainer = Color(0xFF001F29),
        background = Color(0xFFF6FBF6),
        onBackground = Color(0xFF171D19),
        surface = Color(0xFFF6FBF6),
        onSurface = Color(0xFF171D19),
        surfaceVariant = Color(0xFFDCE5DD),
        onSurfaceVariant = Color(0xFF404943),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF0F5F0),
        surfaceContainer = Color(0xFFEAEFEA),
        surfaceContainerHigh = Color(0xFFE4EAE4),
        surfaceContainerHighest = Color(0xFFDFE4DE),
        outline = Color(0xFF707973),
        outlineVariant = Color(0xFFC0C9C1),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

    private val emeraldDark = darkColorScheme(
        primary = Color(0xFF86D8AD),
        onPrimary = Color(0xFF003823),
        primaryContainer = Color(0xFF005234),
        onPrimaryContainer = Color(0xFFA2F4C8),
        secondary = Color(0xFFB4CCBD),
        onSecondary = Color(0xFF1F352A),
        secondaryContainer = Color(0xFF364B40),
        onSecondaryContainer = Color(0xFFCFE9D9),
        tertiary = Color(0xFFA5CCDE),
        onTertiary = Color(0xFF073543),
        tertiaryContainer = Color(0xFF244C5B),
        onTertiaryContainer = Color(0xFFC1E8FB),
        background = Color(0xFF101512),
        onBackground = Color(0xFFDFE4DE),
        surface = Color(0xFF101512),
        onSurface = Color(0xFFDFE4DE),
        surfaceVariant = Color(0xFF404943),
        onSurfaceVariant = Color(0xFFC0C9C1),
        surfaceContainerLowest = Color(0xFF0B100D),
        surfaceContainerLow = Color(0xFF171D19),
        surfaceContainer = Color(0xFF1B211D),
        surfaceContainerHigh = Color(0xFF252B27),
        surfaceContainerHighest = Color(0xFF303632),
        outline = Color(0xFF8A938C),
        outlineVariant = Color(0xFF404943),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
    )

    private val slateLight = lightColorScheme(
        primary = Color(0xFF3E5F76),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFC3E4FD),
        onPrimaryContainer = Color(0xFF001E2E),
        secondary = Color(0xFF52606C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD5E4F2),
        onSecondaryContainer = Color(0xFF0F1D27),
        tertiary = Color(0xFF66587B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFECDCFF),
        onTertiaryContainer = Color(0xFF211634),
        background = Color(0xFFF7F9FC),
        onBackground = Color(0xFF181C20),
        surface = Color(0xFFF7F9FC),
        onSurface = Color(0xFF181C20),
        surfaceVariant = Color(0xFFDDE3EA),
        onSurfaceVariant = Color(0xFF41474D),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF1F4F8),
        surfaceContainer = Color(0xFFEBEEF3),
        surfaceContainerHigh = Color(0xFFE5E9EE),
        surfaceContainerHighest = Color(0xFFE0E3E8),
        outline = Color(0xFF72787E),
        outlineVariant = Color(0xFFC1C7CE),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

    private val slateDark = darkColorScheme(
        primary = Color(0xFFA7C8E0),
        onPrimary = Color(0xFF093146),
        primaryContainer = Color(0xFF25475E),
        onPrimaryContainer = Color(0xFFC3E4FD),
        secondary = Color(0xFFB9C8D6),
        onSecondary = Color(0xFF24323D),
        secondaryContainer = Color(0xFF3A4854),
        onSecondaryContainer = Color(0xFFD5E4F2),
        tertiary = Color(0xFFD1BFE7),
        onTertiary = Color(0xFF372B4A),
        tertiaryContainer = Color(0xFF4E4162),
        onTertiaryContainer = Color(0xFFECDCFF),
        background = Color(0xFF101418),
        onBackground = Color(0xFFE0E3E8),
        surface = Color(0xFF101418),
        onSurface = Color(0xFFE0E3E8),
        surfaceVariant = Color(0xFF41474D),
        onSurfaceVariant = Color(0xFFC1C7CE),
        surfaceContainerLowest = Color(0xFF0B0F13),
        surfaceContainerLow = Color(0xFF181C20),
        surfaceContainer = Color(0xFF1C2024),
        surfaceContainerHigh = Color(0xFF262B2F),
        surfaceContainerHighest = Color(0xFF31353A),
        outline = Color(0xFF8B9198),
        outlineVariant = Color(0xFF41474D),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
    )

    private val cobaltLight = lightColorScheme(
        primary = Color(0xFF1D56B8),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD9E2FF),
        onPrimaryContainer = Color(0xFF001945),
        secondary = Color(0xFF565E71),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDAE2F9),
        onSecondaryContainer = Color(0xFF131B2C),
        tertiary = Color(0xFF705574),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFAD8FD),
        onTertiaryContainer = Color(0xFF29132E),
        background = Color(0xFFF9F9FF),
        onBackground = Color(0xFF191B22),
        surface = Color(0xFFF9F9FF),
        onSurface = Color(0xFF191B22),
        surfaceVariant = Color(0xFFE0E2EC),
        onSurfaceVariant = Color(0xFF44474F),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF3F3FA),
        surfaceContainer = Color(0xFFEDEDF4),
        surfaceContainerHigh = Color(0xFFE7E8EF),
        surfaceContainerHighest = Color(0xFFE2E2EC),
        outline = Color(0xFF74777F),
        outlineVariant = Color(0xFFC4C6D0),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

    private val cobaltDark = darkColorScheme(
        primary = Color(0xFFB0C6FF),
        onPrimary = Color(0xFF002D6E),
        primaryContainer = Color(0xFF00429A),
        onPrimaryContainer = Color(0xFFD9E2FF),
        secondary = Color(0xFFBEC6DC),
        onSecondary = Color(0xFF283041),
        secondaryContainer = Color(0xFF3E4759),
        onSecondaryContainer = Color(0xFFDAE2F9),
        tertiary = Color(0xFFDDBCE0),
        onTertiary = Color(0xFF3F2844),
        tertiaryContainer = Color(0xFF573E5C),
        onTertiaryContainer = Color(0xFFFAD8FD),
        background = Color(0xFF11131A),
        onBackground = Color(0xFFE2E2EC),
        surface = Color(0xFF11131A),
        onSurface = Color(0xFFE2E2EC),
        surfaceVariant = Color(0xFF44474F),
        onSurfaceVariant = Color(0xFFC4C6D0),
        surfaceContainerLowest = Color(0xFF0C0E14),
        surfaceContainerLow = Color(0xFF191B22),
        surfaceContainer = Color(0xFF1D2027),
        surfaceContainerHigh = Color(0xFF282A31),
        surfaceContainerHighest = Color(0xFF33353C),
        outline = Color(0xFF8E9099),
        outlineVariant = Color(0xFF44474F),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
    )

    private val amberLight = lightColorScheme(
        primary = Color(0xFF8C5000),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDCBE),
        onPrimaryContainer = Color(0xFF2D1600),
        secondary = Color(0xFF735A43),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFDCBE),
        onSecondaryContainer = Color(0xFF291806),
        tertiary = Color(0xFF59633B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDCE8B6),
        onTertiaryContainer = Color(0xFF171E02),
        background = Color(0xFFFFF8F4),
        onBackground = Color(0xFF221A14),
        surface = Color(0xFFFFF8F4),
        onSurface = Color(0xFF221A14),
        surfaceVariant = Color(0xFFF2DFD1),
        onSurfaceVariant = Color(0xFF51443B),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFCF2EA),
        surfaceContainer = Color(0xFFF6ECE4),
        surfaceContainerHigh = Color(0xFFF0E6DE),
        surfaceContainerHighest = Color(0xFFEBE0D8),
        outline = Color(0xFF837469),
        outlineVariant = Color(0xFFD5C3B6),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )

    private val amberDark = darkColorScheme(
        primary = Color(0xFFFFB870),
        onPrimary = Color(0xFF4B2800),
        primaryContainer = Color(0xFF6B3B00),
        onPrimaryContainer = Color(0xFFFFDCBE),
        secondary = Color(0xFFE2C1A5),
        onSecondary = Color(0xFF412C19),
        secondaryContainer = Color(0xFF5A422D),
        onSecondaryContainer = Color(0xFFFFDCBE),
        tertiary = Color(0xFFC0CC9B),
        onTertiary = Color(0xFF2B3411),
        tertiaryContainer = Color(0xFF414B25),
        onTertiaryContainer = Color(0xFFDCE8B6),
        background = Color(0xFF19120C),
        onBackground = Color(0xFFEFE0D5),
        surface = Color(0xFF19120C),
        onSurface = Color(0xFFEFE0D5),
        surfaceVariant = Color(0xFF51443B),
        onSurfaceVariant = Color(0xFFD5C3B6),
        surfaceContainerLowest = Color(0xFF140D08),
        surfaceContainerLow = Color(0xFF221A14),
        surfaceContainer = Color(0xFF261E18),
        surfaceContainerHigh = Color(0xFF312822),
        surfaceContainerHighest = Color(0xFF3C332C),
        outline = Color(0xFF9D8E82),
        outlineVariant = Color(0xFF51443B),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
    )

    fun colorSchemeFor(palette: AppPalette, darkTheme: Boolean): ColorScheme = when (palette) {
        AppPalette.EMERALD -> if (darkTheme) emeraldDark else emeraldLight
        AppPalette.SLATE -> if (darkTheme) slateDark else slateLight
        AppPalette.COBALT -> if (darkTheme) cobaltDark else cobaltLight
        AppPalette.AMBER -> if (darkTheme) amberDark else amberLight
    }

    fun swatchColorFor(palette: AppPalette, darkTheme: Boolean): Color =
        colorSchemeFor(palette, darkTheme).primary

    fun estadoColors(group: EstadoColorGroup, darkTheme: Boolean): SemanticBadgeColors =
        if (darkTheme) {
            when (group) {
                EstadoColorGroup.OK -> SemanticBadgeColors(
                    container = Color(0xFF143D29),
                    content = Color(0xFF9EF0C3),
                )
                EstadoColorGroup.WARN -> SemanticBadgeColors(
                    container = Color(0xFF4A2E07),
                    content = Color(0xFFFFD089),
                )
                EstadoColorGroup.INFO -> SemanticBadgeColors(
                    container = Color(0xFF143356),
                    content = Color(0xFFA8D1FF),
                )
                EstadoColorGroup.NEUTRAL -> SemanticBadgeColors(
                    container = Color(0xFF113C43),
                    content = Color(0xFF9BE4EE),
                )
                EstadoColorGroup.MUTED -> SemanticBadgeColors(
                    container = Color(0xFF33383D),
                    content = Color(0xFFD1D6DC),
                )
            }
        } else {
            when (group) {
                EstadoColorGroup.OK -> SemanticBadgeColors(
                    container = Color(0xFFD6F5E3),
                    content = Color(0xFF0A4D2F),
                )
                EstadoColorGroup.WARN -> SemanticBadgeColors(
                    container = Color(0xFFFFE8C2),
                    content = Color(0xFF6E4100),
                )
                EstadoColorGroup.INFO -> SemanticBadgeColors(
                    container = Color(0xFFD8EBFF),
                    content = Color(0xFF0B3F75),
                )
                EstadoColorGroup.NEUTRAL -> SemanticBadgeColors(
                    container = Color(0xFFD4F2F6),
                    content = Color(0xFF0B4952),
                )
                EstadoColorGroup.MUTED -> SemanticBadgeColors(
                    container = Color(0xFFE6E9ED),
                    content = Color(0xFF3E454D),
                )
            }
        }
}
