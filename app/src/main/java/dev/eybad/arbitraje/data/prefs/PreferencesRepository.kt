package dev.eybad.arbitraje.data.prefs

import android.content.Context
import android.content.SharedPreferences
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.ValidationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AppPalette(val label: String) {
    EMERALD("Esmeralda"),
    SLATE("Pizarra"),
    COBALT("Cobalto"),
    AMBER("Ámbar"),
}

enum class ListDensity {
    CARDS,
    COMPACT,
}

enum class TabLayoutMode {
    THREE_TABS,
    FOUR_TABS,
    SINGLE_SCREEN,
}

enum class AppTab(val label: String) {
    JORNADAS("Jornadas"),
    STATS("Estadísticas"),
    DATA_SETTINGS("Datos y Ajustes"),
    DATA("Datos"),
    SETTINGS("Ajustes"),
}

enum class StartupTab {
    JORNADAS,
    STATS,
}

enum class StartupFilter {
    CURRENT_MONTH,
    CURRENT_YEAR,
    ALL,
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val palette: AppPalette = AppPalette.EMERALD,
    val currencySymbol: String = DEFAULT_CURRENCY_SYMBOL,
    val listDensity: ListDensity = ListDensity.CARDS,
    val tabLayout: TabLayoutMode = TabLayoutMode.THREE_TABS,
    val tabOrder: List<AppTab> = defaultTabOrderFor(TabLayoutMode.THREE_TABS),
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

        fun defaultTabOrderFor(layout: TabLayoutMode): List<AppTab> = when (layout) {
            TabLayoutMode.THREE_TABS -> listOf(
                AppTab.JORNADAS,
                AppTab.STATS,
                AppTab.DATA_SETTINGS,
            )
            TabLayoutMode.FOUR_TABS -> listOf(
                AppTab.JORNADAS,
                AppTab.STATS,
                AppTab.DATA,
                AppTab.SETTINGS,
            )
            TabLayoutMode.SINGLE_SCREEN -> listOf(
                AppTab.JORNADAS,
                AppTab.STATS,
                AppTab.DATA_SETTINGS,
            )
        }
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

    fun setTabLayout(layout: TabLayoutMode) {
        val normalizedOrder = normalizeTabOrder(layout, _preferences.value.tabOrder)
        prefs.edit()
            .putString(KEY_TAB_LAYOUT, layout.name)
            .putString(KEY_TAB_ORDER, normalizedOrder.joinToString(",") { it.name })
            .apply()
        _preferences.value = _preferences.value.copy(
            tabLayout = layout,
            tabOrder = normalizedOrder,
        )
    }

    fun setTabOrder(order: List<AppTab>) {
        val normalized = normalizeTabOrder(_preferences.value.tabLayout, order)
        prefs.edit()
            .putString(KEY_TAB_ORDER, normalized.joinToString(",") { it.name })
            .apply()
        _preferences.value = _preferences.value.copy(tabOrder = normalized)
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
        val tabLayout = parseEnum(prefs.getString(KEY_TAB_LAYOUT, null), TabLayoutMode.THREE_TABS)
        val rawOrder = prefs.getString(KEY_TAB_ORDER, null)
            ?.split(',')
            ?.mapNotNull { token -> AppTab.entries.firstOrNull { it.name == token.trim() } }
            .orEmpty()
        val tabOrder = normalizeTabOrder(tabLayout, rawOrder)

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

        return AppPreferences(
            themeMode = parseEnum(prefs.getString(KEY_THEME_MODE, null), ThemeMode.SYSTEM),
            useDynamicColor = prefs.getBoolean(KEY_USE_DYNAMIC_COLOR, true),
            palette = parseEnum(prefs.getString(KEY_PALETTE, null), AppPalette.EMERALD),
            currencySymbol = currency,
            listDensity = parseEnum(prefs.getString(KEY_LIST_DENSITY, null), ListDensity.CARDS),
            tabLayout = tabLayout,
            tabOrder = tabOrder,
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

    private fun normalizeTabOrder(
        layout: TabLayoutMode,
        candidate: List<AppTab>,
    ): List<AppTab> {
        val required = AppPreferences.defaultTabOrderFor(layout)
        val allowedSet = required.toSet()
        val result = ArrayList<AppTab>(required.size)
        for (tab in candidate) {
            if (tab in allowedSet && tab !in result) {
                result.add(tab)
            }
        }
        for (tab in required) {
            if (tab !in result) {
                result.add(tab)
            }
        }
        return result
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
        private const val KEY_CURRENCY_SYMBOL = "currency_symbol"
        private const val KEY_LIST_DENSITY = "list_density"
        private const val KEY_TAB_LAYOUT = "tab_layout"
        private const val KEY_TAB_ORDER = "tab_order"
        private const val KEY_STARTUP_TAB = "startup_tab"
        private const val KEY_STARTUP_FILTER = "startup_filter"
        private const val KEY_FAVORITE_STATES = "favorite_states"
        private const val KEY_SHOW_ADVANCED_FIELDS = "show_advanced_fields"
        private const val KEY_SHOW_NON_ARBITRATED_DEFAULT = "show_non_arbitrated_default"
    }
}
