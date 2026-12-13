package dev.eybad.arbitraje.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.BuildConfig
import dev.eybad.arbitraje.data.db.SchemaV2
import dev.eybad.arbitraje.data.prefs.AppPalette
import dev.eybad.arbitraje.data.prefs.CardStyle
import dev.eybad.arbitraje.data.prefs.ListDensity
import dev.eybad.arbitraje.data.prefs.MotionSpeed
import dev.eybad.arbitraje.data.prefs.StartupFilter
import dev.eybad.arbitraje.data.prefs.StartupTab
import dev.eybad.arbitraje.data.prefs.ThemeMode
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.EstadoColorDot
import dev.eybad.arbitraje.ui.components.SectionCard
import dev.eybad.arbitraje.ui.components.TonalSegmentedControl
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.MainUiState
import dev.eybad.arbitraje.ui.state.SettingsDestination
import dev.eybad.arbitraje.ui.theme.LocalIsDarkTheme
import dev.eybad.arbitraje.ui.theme.LocalIsMonochromeTheme
import dev.eybad.arbitraje.ui.theme.Palettes
import dev.eybad.arbitraje.ui.theme.cardBorderStroke
import dev.eybad.arbitraje.ui.theme.readSystemAnimatorScale

@Composable
fun SettingsRootScreen(
    state: MainUiState,
    onNavigate: (SettingsDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    val activeConceptos = state.conceptos.count { it.activo }
    val latestBackup = state.localBackups.firstOrNull()
    val dataSubtitle = if (latestBackup != null) {
        "Último respaldo: ${UiFormatters.formatBackupTimestamp(latestBackup.lastModifiedMillis)}"
    } else {
        "${UiFormatters.formatInt(state.totalJornadasInDb)} jornadas · exportar e importar"
    }
    val appearanceColorLabel = if (prefs.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        "Material You"
    } else {
        prefs.palette.label
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SettingsCategoryRow(
            iconRes = AppIcons.Database,
            title = SettingsDestination.DATA_BACKUPS.title,
            subtitle = dataSubtitle,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
            onClick = { onNavigate(SettingsDestination.DATA_BACKUPS) },
        )
        SettingsCategoryRow(
            iconRes = AppIcons.Tag,
            title = SettingsDestination.CONCEPTOS.title,
            subtitle = "$activeConceptos activos de ${state.conceptos.size} · orden y montos por defecto",
            shape = RoundedCornerShape(4.dp),
            onClick = { onNavigate(SettingsDestination.CONCEPTOS) },
        )
        SettingsCategoryRow(
            iconRes = AppIcons.Tune,
            title = SettingsDestination.DEFAULTS.title,
            subtitle = "Moneda ${prefs.currencySymbol} · Inicio: ${prefs.startupFilter.label}",
            shape = RoundedCornerShape(4.dp),
            onClick = { onNavigate(SettingsDestination.DEFAULTS) },
        )
        SettingsCategoryRow(
            iconRes = AppIcons.Palette,
            title = SettingsDestination.APPEARANCE.title,
            subtitle = "${prefs.themeMode.label} · $appearanceColorLabel · ${prefs.listDensity.label}",
            shape = RoundedCornerShape(4.dp),
            onClick = { onNavigate(SettingsDestination.APPEARANCE) },
        )
        SettingsCategoryRow(
            iconRes = AppIcons.Info,
            title = SettingsDestination.ABOUT.title,
            subtitle = "v${BuildConfig.VERSION_NAME} · SQLite v${SchemaV2.SCHEMA_VERSION} · 100% offline",
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            onClick = { onNavigate(SettingsDestination.ABOUT) },
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsCategoryRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val isMonochrome = LocalIsMonochromeTheme.current
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = cardBorderStroke(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (isMonochrome) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(
                        resId = iconRes,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AppIcon(
                resId = AppIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDefaultsScreen(
    state: MainUiState,
    onUpdateCurrencySymbol: (String) -> Boolean,
    onUpdateStartupTab: (StartupTab) -> Unit,
    onUpdateStartupFilter: (StartupFilter) -> Unit,
    onToggleFavoriteState: (Estado) -> Unit,
    onUpdateShowAdvancedFields: (Boolean) -> Unit,
    onUpdateShowNonArbitratedDefault: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    val focusManager = LocalFocusManager.current
    var currencyDraft by remember(prefs.currencySymbol) { mutableStateOf(prefs.currencySymbol) }
    val canApplyCurrency = currencyDraft.trim().isNotEmpty() && currencyDraft.trim() != prefs.currencySymbol

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(
            title = "Moneda",
            subtitle = "Símbolo visible en montos y reportes (1 a 6 caracteres)",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = currencyDraft,
                    onValueChange = { if (it.length <= 6) currencyDraft = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canApplyCurrency) {
                                onUpdateCurrencySymbol(currencyDraft)
                                focusManager.clearFocus()
                            }
                        },
                    ),
                    modifier = Modifier.width(120.dp),
                )
                FilledTonalButton(
                    onClick = {
                        onUpdateCurrencySymbol(currencyDraft)
                        focusManager.clearFocus()
                    },
                    enabled = canApplyCurrency,
                ) {
                    Text("Aplicar")
                }
            }
        }

        SectionCard(
            title = "Inicio",
            subtitle = "Estas opciones se aplican al abrir la app.",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Pantalla inicial",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TonalSegmentedControl(
                    options = StartupTab.entries,
                    selectedOption = prefs.startupTab,
                    optionLabel = { it.label },
                    onSelect = onUpdateStartupTab,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Filtro inicial",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TonalSegmentedControl(
                    options = StartupFilter.entries,
                    selectedOption = prefs.startupFilter,
                    optionLabel = { it.label },
                    onSelect = onUpdateStartupFilter,
                )
            }
        }

        SectionCard(
            title = "Registro y filtros",
            subtitle = "Estados favoritos en el formulario (mín. 1)",
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (estado in Estado.entries) {
                    FilterChip(
                        selected = estado in prefs.favoriteStates,
                        onClick = { onToggleFavoriteState(estado) },
                        leadingIcon = { EstadoColorDot(estado = estado) },
                        label = { Text(estado.label) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SettingsSwitchRow(
                title = "Mostrar detalles avanzados por defecto",
                subtitle = "Expande roles/detalle y certeza al abrir el editor",
                checked = prefs.showAdvancedFields,
                onCheckedChange = onUpdateShowAdvancedFields,
            )

            SettingsSwitchRow(
                title = "Incluir jornadas no arbitradas por defecto",
                subtitle = "Muestra lluvia, descanso, no designado y otros en la lista",
                checked = prefs.showNonArbitratedDefault,
                onCheckedChange = onUpdateShowNonArbitratedDefault,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun SettingsAppearanceScreen(
    state: MainUiState,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateUseDynamicColor: (Boolean) -> Unit,
    onUpdatePalette: (AppPalette) -> Unit,
    onUpdateOledDarkBackground: (Boolean) -> Unit,
    onUpdateListDensity: (ListDensity) -> Unit,
    onUpdateCardStyle: (CardStyle) -> Unit,
    onUpdateShowChartAverageLine: (Boolean) -> Unit,
    onUpdateMotionSpeed: (MotionSpeed) -> Unit,
    onUpdateHapticsEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicActive = supportsDynamicColor && prefs.useDynamicColor
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val systemAnimatorsDisabled = remember(context) { readSystemAnimatorScale(context) == 0f }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(title = "Tema") {
            TonalSegmentedControl(
                options = ThemeMode.entries,
                selectedOption = prefs.themeMode,
                optionLabel = { it.label },
                onSelect = onUpdateThemeMode,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Fondo negro OLED puro",
                subtitle = "Usa negro absoluto (#000000) en modo oscuro para todas las paletas",
                checked = prefs.oledDarkBackground,
                onCheckedChange = onUpdateOledDarkBackground,
            )
        }

        SectionCard(title = "Color") {
            SettingsSwitchRow(
                title = "Color dinámico (Material You)",
                subtitle = if (supportsDynamicColor) {
                    "Usa los colores del fondo de pantalla"
                } else {
                    "Disponible a partir de Android 12"
                },
                checked = dynamicActive,
                enabled = supportsDynamicColor,
                onCheckedChange = onUpdateUseDynamicColor,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (dynamicActive) 0.45f else 1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Paleta manual",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (dynamicActive) {
                    Text(
                        text = "Desactivá color dinámico para elegir una paleta manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val rows = AppPalette.entries.chunked(2)
                for (rowPalettes in rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (palette in rowPalettes) {
                            val selected = prefs.palette == palette && !dynamicActive
                            val swatch = Palettes.swatchColorFor(palette, isDark)
                            Surface(
                                onClick = { if (!dynamicActive) onUpdatePalette(palette) },
                                enabled = !dynamicActive,
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                border = if (selected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .then(
                                                if (palette == AppPalette.MONOCHROME) {
                                                    Modifier.border(
                                                        width = 1.dp,
                                                        color = MaterialTheme.colorScheme.outline,
                                                        shape = CircleShape,
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                    Text(
                                        text = palette.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SectionCard(title = "Diseño y gráficos") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Densidad de lista",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TonalSegmentedControl(
                    options = ListDensity.entries,
                    selectedOption = prefs.listDensity,
                    optionLabel = { it.label },
                    onSelect = onUpdateListDensity,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Estilo de tarjetas",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TonalSegmentedControl(
                    options = CardStyle.entries,
                    selectedOption = prefs.cardStyle,
                    optionLabel = { it.label },
                    onSelect = onUpdateCardStyle,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Línea de promedio en gráficos",
                subtitle = "Muestra una línea punteada de referencia cuando hay varias barras",
                checked = prefs.showChartAverageLine,
                onCheckedChange = onUpdateShowChartAverageLine,
            )
        }

        SectionCard(title = "Movimiento y respuesta") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Animaciones",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TonalSegmentedControl(
                    options = MotionSpeed.entries,
                    selectedOption = prefs.motionSpeed,
                    optionLabel = { it.label },
                    onSelect = onUpdateMotionSpeed,
                )
                if (systemAnimatorsDisabled) {
                    Text(
                        text = "Las animaciones están desactivadas a nivel sistema en Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingsSwitchRow(
                title = "Feedback háptico",
                subtitle = "Vibración sutil al guardar, cambiar períodos y explorar gráficos",
                checked = prefs.hapticsEnabled,
                onCheckedChange = onUpdateHapticsEnabled,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun SettingsAboutScreen(
    state: MainUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(
            title = "Arbitraje v${BuildConfig.VERSION_NAME}",
            subtitle = "Registro personal de jornadas y estadísticas de arbitraje",
        ) {
            AboutLine("Versión de esquema SQLite", "v${SchemaV2.SCHEMA_VERSION}")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AboutLine("Jornadas almacenadas", UiFormatters.formatInt(state.totalJornadasInDb))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AboutLine("Conceptos configurados", UiFormatters.formatInt(state.conceptos.size))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AboutLine("Respaldos locales", UiFormatters.formatInt(state.localBackups.size))
        }

        SectionCard(
            title = "Privacidad y compatibilidad",
        ) {
            Text(
                text = "100% offline, sin permiso de Internet ni telemetría. Tus datos se almacenan únicamente en este dispositivo en formato SQLite v2 compatible con la CLI Python.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}
