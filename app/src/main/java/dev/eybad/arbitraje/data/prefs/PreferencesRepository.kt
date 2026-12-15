package dev.eybad.arbitraje.data.prefs

import android.content.Context
import android.content.SharedPreferences
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.ValidationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Oscuro"),
}

enum class AppPalette(val label: String) {
    EMERALD("Esmeralda"),
    SLATE("Pizarra"),
    COBALT("Cobalto"),
    MONOCHROME("Monocromo"),
}

enum class CardStyle(val label: String) {
    TONAL("Tonal limpio"),
    OUTLINED("Contorno sutil"),
}

enum class MotionSpeed(val label: String) {
    FAST("Rápidas"),
    STANDARD("Estándar"),
    REDUCED("Reducidas"),
}

enum class ListDensity(val label: String) {
    CARDS("Tarjetas"),
    COMPACT("Compacta"),
}

enum class AppTab(val label: String) {
    JORNADAS("Jornadas"),
    STATS("Estadísticas"),
}

enum class StartupTab(val label: String) {
    JORNADAS("Jornadas"),
    STATS("Estadísticas"),
}

enum class StartupFilter(val label: String) {
    CURRENT_MONTH("Mes actual"),
    CURRENT_YEAR("Año actual"),
    ALL("Todo"),
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val palette: AppPalette = AppPalette.MONOCHROME,
    val oledDarkBackground: Boolean = false,
    val cardStyle: CardStyle = CardStyle.TONAL,
    val motionSpeed: MotionSpeed = MotionSpeed.FAST,
    val hapticsEnabled: Boolean = true,
    val showChartAverageLine: Boolean = true,
    val currencySymbol: String = DEFAULT_CURRENCY_SYMBOL,
    val listDensity: ListDensity = ListDensity.CARDS,
    val startupTab: StartupTab = StartupTab.JORNADAS,
    val startupFilter: StartupFilter = StartupFilter.CURRENT_MONTH,
    val favoriteStates: Set<Estado> = DEFAULT_FAVORITE_STATES,
    val showAdvancedFields: Boolean = false,
    val showNonArbitratedDefault: Boolean = true,
) {
    companion object {
        const val DEFAULT_CURRENCY_SYMBOL = "Bs"

        val DEFAULT_FAVORITE_STATES: Set<Estado> = linkedSetOf(
            Estado.ARBITRADO,
            Estado.NO_DESIGNADO,
            Estado.LLUVIA,
            Estado.DESCANSO,
        )
    }
}

class PreferencesRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(readAll())
    val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _preferences.value = _preferences.value.copy(themeMode = mode)
    }

    fun setUseDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_DYNAMIC_COLOR, enabled).apply()
        _preferences.value = _preferences.value.copy(useDynamicColor = enabled)
    }

    fun setPalette(palette: AppPalette) {
        prefs.edit().putString(KEY_PALETTE, palette.name).apply()
        _preferences.value = _preferences.value.copy(palette = palette)
    }

    fun setOledDarkBackground(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OLED_DARK_BACKGROUND, enabled).apply()
        _preferences.value = _preferences.value.copy(oledDarkBackground = enabled)
    }

    fun setCardStyle(style: CardStyle) {
        prefs.edit().putString(KEY_CARD_STYLE, style.name).apply()
        _preferences.value = _preferences.value.copy(cardStyle = style)
    }

    fun setMotionSpeed(speed: MotionSpeed) {
        prefs.edit().putString(KEY_MOTION_SPEED, speed.name).apply()
        _preferences.value = _preferences.value.copy(motionSpeed = speed)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
        _preferences.value = _preferences.value.copy(hapticsEnabled = enabled)
    }

    fun setShowChartAverageLine(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_CHART_AVERAGE_LINE, show).apply()
        _preferences.value = _preferences.value.copy(showChartAverageLine = show)
    }

    fun setCurrencySymbol(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.length !in MIN_CURRENCY_LEN..MAX_CURRENCY_LEN) {
            throw ValidationException(
                "El símbolo de moneda debe tener entre $MIN_CURRENCY_LEN y $MAX_CURRENCY_LEN caracteres",
            )
        }
        prefs.edit().putString(KEY_CURRENCY_SYMBOL, trimmed).apply()
        _preferences.value = _preferences.value.copy(currencySymbol = trimmed)
    }

    fun setListDensity(density: ListDensity) {
        prefs.edit().putString(KEY_LIST_DENSITY, density.name).apply()
        _preferences.value = _preferences.value.copy(listDensity = density)
    }

    fun setStartupTab(tab: StartupTab) {
        prefs.edit().putString(KEY_STARTUP_TAB, tab.name).apply()
        _preferences.value = _preferences.value.copy(startupTab = tab)
    }

    fun setStartupFilter(filter: StartupFilter) {
        prefs.edit().putString(KEY_STARTUP_FILTER, filter.name).apply()
        _preferences.value = _preferences.value.copy(startupFilter = filter)
    }

    fun setFavoriteStates(states: Set<Estado>) {
        if (states.isEmpty()) {
            throw ValidationException("Debe seleccionar al menos un estado favorito")
        }
        val ordered = LinkedHashSet<Estado>(states)
        prefs.edit()
            .putString(KEY_FAVORITE_STATES, ordered.joinToString(",") { it.name })
            .apply()
        _preferences.value = _preferences.value.copy(favoriteStates = ordered)
    }

    fun setShowAdvancedFields(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_ADVANCED_FIELDS, show).apply()
        _preferences.value = _preferences.value.copy(showAdvancedFields = show)
    }

    fun setShowNonArbitratedDefault(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_NON_ARBITRATED_DEFAULT, show).apply()
        _preferences.value = _preferences.value.copy(showNonArbitratedDefault = show)
    }

    fun resetDefaults() {
        prefs.edit().clear().apply()
        _preferences.value = AppPreferences()
    }

    private fun readAll(): AppPreferences {
        val currency = prefs.getString(KEY_CURRENCY_SYMBOL, null)
            ?.trim()
            ?.takeIf { it.length in MIN_CURRENCY_LEN..MAX_CURRENCY_LEN }
            ?: AppPreferences.DEFAULT_CURRENCY_SYMBOL

        val favorites = prefs.getString(KEY_FAVORITE_STATES, null)
            ?.split(',')
            ?.mapNotNull { Estado.fromStorage(it) }
            ?.toCollection(LinkedHashSet())
            ?.takeIf { it.isNotEmpty() }
            ?: AppPreferences.DEFAULT_FAVORITE_STATES

        val rawPalette = prefs.getString(KEY_PALETTE, null)?.trim()
        // Legacy AMBER palette was replaced by MONOCHROME in the 4th slot.
        val palette = if (rawPalette == LEGACY_PALETTE_AMBER) {
            AppPalette.MONOCHROME
        } else {
            parseEnum(rawPalette, AppPalette.MONOCHROME)
        }

        return AppPreferences(
            themeMode = parseEnum(prefs.getString(KEY_THEME_MODE, null), ThemeMode.SYSTEM),
            useDynamicColor = prefs.getBoolean(KEY_USE_DYNAMIC_COLOR, false),
            palette = palette,
            oledDarkBackground = prefs.getBoolean(KEY_OLED_DARK_BACKGROUND, false),
            cardStyle = parseEnum(prefs.getString(KEY_CARD_STYLE, null), CardStyle.TONAL),
            motionSpeed = parseEnum(prefs.getString(KEY_MOTION_SPEED, null), MotionSpeed.FAST),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
            showChartAverageLine = prefs.getBoolean(KEY_SHOW_CHART_AVERAGE_LINE, true),
            currencySymbol = currency,
            listDensity = parseEnum(prefs.getString(KEY_LIST_DENSITY, null), ListDensity.CARDS),
            startupTab = parseEnum(prefs.getString(KEY_STARTUP_TAB, null), StartupTab.JORNADAS),
            startupFilter = parseEnum(
                prefs.getString(KEY_STARTUP_FILTER, null),
                StartupFilter.CURRENT_MONTH,
            ),
            favoriteStates = favorites,
            showAdvancedFields = prefs.getBoolean(KEY_SHOW_ADVANCED_FIELDS, false),
            showNonArbitratedDefault = prefs.getBoolean(KEY_SHOW_NON_ARBITRATED_DEFAULT, true),
        )
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        val trimmed = raw?.trim() ?: return default
        return enumValues<T>().firstOrNull { it.name == trimmed } ?: default
    }

    companion object {
        const val PREFS_NAME = "arbitraje_prefs"

        private const val MIN_CURRENCY_LEN = 1
        private const val MAX_CURRENCY_LEN = 6

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"
        private const val KEY_PALETTE = "palette"
        private const val KEY_OLED_DARK_BACKGROUND = "oled_dark_background"
        private const val KEY_CARD_STYLE = "card_style"
        private const val KEY_MOTION_SPEED = "motion_speed"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_SHOW_CHART_AVERAGE_LINE = "show_chart_average_line"
        private const val KEY_CURRENCY_SYMBOL = "currency_symbol"
        private const val KEY_LIST_DENSITY = "list_density"
        private const val KEY_STARTUP_TAB = "startup_tab"
        private const val KEY_STARTUP_FILTER = "startup_filter"
        private const val KEY_FAVORITE_STATES = "favorite_states"
        private const val KEY_SHOW_ADVANCED_FIELDS = "show_advanced_fields"
        private const val KEY_SHOW_NON_ARBITRATED_DEFAULT = "show_non_arbitrated_default"
        private const val LEGACY_PALETTE_AMBER = "AMBER"
    }
}
