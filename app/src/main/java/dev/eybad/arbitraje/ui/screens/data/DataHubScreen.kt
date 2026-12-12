package dev.eybad.arbitraje.ui.screens.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.ConfirmDialog
import dev.eybad.arbitraje.ui.state.MainUiState
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
) {
    var pendingRestore by remember { mutableStateOf<LocalBackupInfo?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ExportSection(
            selectedYear = state.selectedYear,
            selectedMonth = state.selectedMonth,
            currencySymbol = state.preferences.currencySymbol,
            onPrintPdf = onPrintPdf,
            onShareExport = onShareExport,
            onSaveExport = onSaveExport,
        )

        // Import section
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
                    text = "Importar y restaurar",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Todos los archivos se validan con vista previa antes de aplicar cambios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedButton(
                    onClick = { onPickImport(ImportSourceType.SQLITE_DB) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AppIcon(
                        resId = AppIcons.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restaurar base .db")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onPickImport(ImportSourceType.JSON) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Importar JSON")
                    }
                    OutlinedButton(
                        onClick = { onPickImport(ImportSourceType.XLSX) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Importar XLSX")
                    }
                }
            }
        }

        // Local backups section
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
                    text = "Respaldos locales automáticos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                if (state.localBackups.isEmpty()) {
                    Text(
                        text = "Todavía no hay respaldos locales. Se crean automáticamente antes de borrar, importar o restaurar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.localBackups.forEachIndexed { idx, backup ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatBackupDate(backup.lastModifiedMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${formatFileSize(backup.sizeBytes)} · ${backup.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { onShareBackup(backup.file) }) {
                                Text("Compartir")
                            }
                            TextButton(onClick = { pendingRestore = backup }) {
                                Text("Restaurar")
                            }
                        }
                        if (idx < state.localBackups.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    pendingRestore?.let { backup ->
        ConfirmDialog(
            title = "Restaurar respaldo local",
            message = "Se reemplazará la base actual con ${backup.name} (se guardará un respaldo previo de la base actual). ¿Continuar?",
            confirmLabel = "Restaurar",
            isDestructive = true,
            onConfirm = {
                pendingRestore = null
                onRestoreBackup(backup.file)
            },
            onDismiss = { pendingRestore = null },
        )
    }
}

private val BACKUP_DISPLAY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

private fun formatBackupDate(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(BACKUP_DISPLAY_FORMATTER)

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0))
}
