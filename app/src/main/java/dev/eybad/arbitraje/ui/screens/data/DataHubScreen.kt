package dev.eybad.arbitraje.ui.screens.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.db.LocalBackupInfo
import dev.eybad.arbitraje.data.io.ExportFormat
import dev.eybad.arbitraje.data.io.ExportRequest
import dev.eybad.arbitraje.data.io.ImportSourceType
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.ConfirmDialog
import dev.eybad.arbitraje.ui.components.SectionCard
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.MainUiState
import java.io.File

@Composable
fun DataHubScreen(
    state: MainUiState,
    onPrintPdf: (ExportRequest) -> Unit,
    onShareExport: (ExportFormat, ExportRequest) -> Unit,
    onSaveExport: (ExportFormat, ExportRequest) -> Unit,
    onPickImport: (ImportSourceType) -> Unit,
    onRestoreBackup: (File) -> Unit,
    onShareBackup: (File) -> Unit,
    modifier: Modifier = Modifier,
    onPreviewLocalBackup: ((File) -> Unit)? = null,
) {
    var pendingLegacyRestore by remember { mutableStateOf<LocalBackupInfo?>(null) }
    var showDbExportDialog by remember { mutableStateOf(false) }

    val fullDbRequest = remember(state.preferences.currencySymbol) {
        ExportRequest(
            filter = JornadaFilter(),
            prefijo = null,
            etiquetaPeriodo = "completo",
            currencySymbol = state.preferences.currencySymbol,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ExportSection(
            state = state,
            onPrintPdf = onPrintPdf,
            onShareExport = onShareExport,
            onSaveExport = onSaveExport,
        )

        SectionCard(
            title = "Base de datos (.db) e importación",
            subtitle = "100% compatible con la CLI Python. Todos los archivos se validan con vista previa antes de aplicar cambios.",
        ) {
            FilledTonalButton(
                onClick = { showDbExportDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                AppIcon(
                    resId = AppIcons.Database,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Exportar base completa (.db)", maxLines = 1)
            }

            OutlinedButton(
                onClick = { onPickImport(ImportSourceType.SQLITE_DB) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                AppIcon(
                    resId = AppIcons.Upload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Restaurar base .db externa", maxLines = 1)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onPickImport(ImportSourceType.JSON) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    AppIcon(
                        resId = AppIcons.Code,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importar JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onPickImport(ImportSourceType.XLSX) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    AppIcon(
                        resId = AppIcons.Table,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importar XLSX", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        SectionCard(
            title = "Respaldos locales de seguridad",
            subtitle = "Se guarda una copia automática antes de eliminar jornadas o restaurar (máx. 10).",
        ) {
            if (state.localBackups.isEmpty()) {
                Text(
                    text = "Todavía no hay respaldos locales.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.localBackups.forEachIndexed { index, backup ->
                        LocalBackupRow(
                            backup = backup,
                            onShare = { onShareBackup(backup.file) },
                            onRestore = {
                                if (onPreviewLocalBackup != null) {
                                    onPreviewLocalBackup(backup.file)
                                } else {
                                    pendingLegacyRestore = backup
                                }
                            },
                        )
                        if (index < state.localBackups.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showDbExportDialog) {
        ExportDestinationDialog(
            format = ExportFormat.DB,
            request = fullDbRequest,
            onShare = {
                showDbExportDialog = false
                onShareExport(ExportFormat.DB, fullDbRequest)
            },
            onSave = {
                showDbExportDialog = false
                onSaveExport(ExportFormat.DB, fullDbRequest)
            },
            onDismiss = { showDbExportDialog = false },
        )
    }

    pendingLegacyRestore?.let { backup ->
        ConfirmDialog(
            title = "Reemplazar base de datos",
            message = "Restaurar ${backup.name} reemplazará tus ${state.totalJornadasInDb} jornadas actuales. Se guardará una copia local previa.",
            confirmLabel = "Reemplazar base de datos",
            isDestructive = true,
            onConfirm = {
                pendingLegacyRestore = null
                onRestoreBackup(backup.file)
            },
            onDismiss = { pendingLegacyRestore = null },
        )
    }
}

@Composable
private fun LocalBackupRow(
    backup: LocalBackupInfo,
    onShare: () -> Unit,
    onRestore: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = UiFormatters.formatBackupTimestamp(backup.lastModifiedMillis),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${UiFormatters.formatFileSize(backup.sizeBytes)} · ${backup.name}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        FilledTonalButton(
            onClick = onShare,
            modifier = Modifier.heightIn(min = 40.dp),
        ) {
            AppIcon(
                resId = AppIcons.Share,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Compartir", maxLines = 1)
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                AppIcon(
                    resId = AppIcons.More,
                    contentDescription = "Más opciones del respaldo",
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Restaurar este respaldo",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    leadingIcon = {
                        AppIcon(
                            resId = AppIcons.Upload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRestore()
                    },
                )
            }
        }
    }
}
