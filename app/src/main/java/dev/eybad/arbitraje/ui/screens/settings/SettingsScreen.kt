package dev.eybad.arbitraje.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.BuildConfig
import dev.eybad.arbitraje.data.prefs.AppPalette
import dev.eybad.arbitraje.data.prefs.ListDensity
import dev.eybad.arbitraje.data.prefs.StartupFilter
import dev.eybad.arbitraje.data.prefs.StartupTab
import dev.eybad.arbitraje.data.prefs.TabLayoutMode
import dev.eybad.arbitraje.data.prefs.ThemeMode
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.state.MainUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onOpenConceptos: () -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateUseDynamicColor: (Boolean) -> Unit,
    onUpdatePalette: (AppPalette) -> Unit,
    onUpdateCurrencySymbol: (String) -> Boolean,
    onUpdateListDensity: (ListDensity) -> Unit,
    onUpdateTabLayout: (TabLayoutMode) -> Unit,
    onMoveTabOrder: (index: Int, delta: Int) -> Unit,
    onUpdateStartupTab: (StartupTab) -> Unit,
    onUpdateStartupFilter: (StartupFilter) -> Unit,
    onToggleFavoriteState: (Estado) -> Unit,
    onUpdateShowAdvancedFields: (Boolean) -> Unit,
    onUpdateShowNonArbitratedDefault: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    var currencyDraft by remember(prefs.currencySymbol) { mutableStateOf(prefs.currencySymbol) }
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Conceptos entry card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenConceptos),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Conceptos de descuento",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${state.conceptos.count { it.activo }} activos de ${state.conceptos.size} · orden y montos por defecto",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppIcon(
                    resId = AppIcons.ChevronRight,
                    contentDescription = "Abrir conceptos",
                )
            }
        }

        // Apariencia
        SettingsSectionCard(title = "Apariencia") {
            Text("Tema", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val modes = listOf(
                    ThemeMode.SYSTEM to "Sistema",
                    ThemeMode.LIGHT to "Claro",
                    ThemeMode.DARK to "Oscuro",
                )
                for ((mode, label) in modes) {
                    FilterChip(
                        selected = prefs.themeMode == mode,
                        onClick = { onUpdateThemeMode(mode) },
                        label = { Text(label) },
                    )
                }
            }

            SettingsSwitchRow(
                title = "Color dinámico (Material You)",
                subtitle = if (supportsDynamicColor) {
                    "Usa los colores del fondo de pantalla"
                } else {
                    "Disponible desde Android 12 (API 31)"
                },
                checked = prefs.useDynamicColor && supportsDynamicColor,
                enabled = supportsDynamicColor,
                onCheckedChange = onUpdateUseDynamicColor,
            )

            Text("Paleta de color", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (palette in AppPalette.entries) {
                    FilterChip(
                        selected = prefs.palette == palette,
                        onClick = { onUpdatePalette(palette) },
                        label = { Text(palette.label) },
                    )
                }
            }

            HorizontalDivider()

            Text("Símbolo de moneda (1 a 6 caracteres)", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = currencyDraft,
                    onValueChange = { if (it.length <= 6) currencyDraft = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { onUpdateCurrencySymbol(currencyDraft) },
                    enabled = currencyDraft.trim().isNotEmpty() && currencyDraft.trim() != prefs.currencySymbol,
                ) {
                    Text("Aplicar")
                }
            }

            Text("Densidad de lista", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = prefs.listDensity == ListDensity.CARDS,
                    onClick = { onUpdateListDensity(ListDensity.CARDS) },
                    label = { Text("Tarjetas") },
                )
                FilterChip(
                    selected = prefs.listDensity == ListDensity.COMPACT,
                    onClick = { onUpdateListDensity(ListDensity.COMPACT) },
                    label = { Text("Compacta") },
                )
            }
        }

        // Navegación
        SettingsSectionCard(title = "Navegación e inicio") {
            Text("Distribución de pestañas", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val layouts = listOf(
                    TabLayoutMode.THREE_TABS to "3 pestañas",
                    TabLayoutMode.FOUR_TABS to "4 pestañas",
                    TabLayoutMode.SINGLE_SCREEN to "1 pantalla",
                )
                for ((layout, label) in layouts) {
                    FilterChip(
                        selected = prefs.tabLayout == layout,
                        onClick = { onUpdateTabLayout(layout) },
                        label = { Text(label) },
                    )
                }
            }

            if (prefs.tabLayout != TabLayoutMode.SINGLE_SCREEN) {
                Text("Orden de pestañas", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    prefs.tabOrder.forEachIndexed { index, tab ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${index + 1}. ${tab.label}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Row {
                                IconButton(
                                    onClick = { onMoveTabOrder(index, -1) },
                                    enabled = index > 0,
                                ) {
                                    AppIcon(
                                        resId = AppIcons.ArrowUp,
                                        contentDescription = "Subir pestaña",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveTabOrder(index, 1) },
                                    enabled = index < prefs.tabOrder.lastIndex,
                                ) {
                                    AppIcon(
                                        resId = AppIcons.ArrowDown,
                                        contentDescription = "Bajar pestaña",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text("Pantalla inicial", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = prefs.startupTab == StartupTab.JORNADAS,
                    onClick = { onUpdateStartupTab(StartupTab.JORNADAS) },
                    label = { Text("Jornadas") },
                )
                FilterChip(
                    selected = prefs.startupTab == StartupTab.STATS,
                    onClick = { onUpdateStartupTab(StartupTab.STATS) },
                    label = { Text("Estadísticas") },
                )
            }

            Text("Filtro inicial", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val filters = listOf(
                    StartupFilter.CURRENT_MONTH to "Mes actual",
                    StartupFilter.CURRENT_YEAR to "Año actual",
                    StartupFilter.ALL to "Todo",
                )
                for ((filter, label) in filters) {
                    FilterChip(
                        selected = prefs.startupFilter == filter,
                        onClick = { onUpdateStartupFilter(filter) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // Flujo de carga y lista
        SettingsSectionCard(title = "Registro y filtros") {
            Text("Estados favoritos en formulario (mín. 1)", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (estado in Estado.entries) {
                    FilterChip(
                        selected = estado in prefs.favoriteStates,
                        onClick = { onToggleFavoriteState(estado) },
                        label = { Text(estado.label) },
                    )
                }
            }

            HorizontalDivider()

            SettingsSwitchRow(
                title = "Mostrar campos avanzados por defecto",
                subtitle = "Expande roles/detalle y certeza al abrir el editor",
                checked = prefs.showAdvancedFields,
                enabled = true,
                onCheckedChange = onUpdateShowAdvancedFields,
            )

            SettingsSwitchRow(
                title = "Incluir jornadas no arbitradas por defecto",
                subtitle = "Muestra lluvia, descanso, no designado, etc. en la lista",
                checked = prefs.showNonArbitratedDefault,
                enabled = true,
                onCheckedChange = onUpdateShowNonArbitratedDefault,
            )
        }

        // Info footer
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Arbitraje v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Esquema SQLite v2 · ${state.totalJornadasInDb} jornadas almacenadas · 100% offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
