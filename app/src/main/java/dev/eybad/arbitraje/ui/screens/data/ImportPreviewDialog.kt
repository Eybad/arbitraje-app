package dev.eybad.arbitraje.ui.screens.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.io.ImportMode
import dev.eybad.arbitraje.data.io.ImportPreview
import dev.eybad.arbitraje.data.io.ImportSourceType
import dev.eybad.arbitraje.ui.format.UiFormatters

@Composable
fun ImportPreviewDialog(
    preview: ImportPreview,
    onConfirmBundle: (ImportMode) -> Unit,
    onConfirmDatabase: () -> Unit,
    onDismiss: () -> Unit,
    currentJornadasCount: Int = 0,
    isBusy: Boolean = false,
) {
    when (preview) {
        is ImportPreview.BundlePreview -> BundleImportPreviewDialog(
            preview = preview,
            currentJornadasCount = currentJornadasCount,
            isBusy = isBusy,
            onConfirm = onConfirmBundle,
            onDismiss = onDismiss,
        )
        is ImportPreview.DatabasePreview -> DatabaseRestorePreviewDialog(
            preview = preview,
            currentJornadasCount = currentJornadasCount,
            isBusy = isBusy,
            onConfirm = onConfirmDatabase,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun BundleImportPreviewDialog(
    preview: ImportPreview.BundlePreview,
    currentJornadasCount: Int,
    isBusy: Boolean,
    onConfirm: (ImportMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedMode by remember(preview) { mutableStateOf(ImportMode.MERGE) }
    val canConfirm = !isBusy && preview.validJornadas > 0

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Vista previa (${sourceTypeLabel(preview.sourceType)})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = preview.sourceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                SummaryLine("Jornadas válidas", UiFormatters.formatInt(preview.validJornadas))
                SummaryLine("Descuentos", UiFormatters.formatInt(preview.validDescuentos))
                SummaryLine("Duplicadas exactas", UiFormatters.formatInt(preview.duplicateCount))
                SummaryLine("Conceptos nuevos", UiFormatters.formatInt(preview.newConceptos.size))

                if (preview.newConceptos.isNotEmpty()) {
                    Text(
                        text = "Se crearán conceptos: ${preview.newConceptos.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (preview.validJornadas == 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No se encontraron jornadas válidas para importar en este archivo.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Modo de importación",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                ModeRadioRow(
                    selected = selectedMode == ImportMode.MERGE,
                    enabled = !isBusy,
                    title = "Combinar (recomendado)",
                    subtitle = "Agrega las jornadas nuevas y omite duplicados exactos.",
                    onClick = { selectedMode = ImportMode.MERGE },
                )
                ModeRadioRow(
                    selected = selectedMode == ImportMode.REPLACE,
                    enabled = !isBusy,
                    title = "Reemplazar base de datos",
                    subtitle = "Reemplazará tus ${UiFormatters.formatInt(currentJornadasCount)} jornadas actuales por ${UiFormatters.formatInt(preview.validJornadas)} registros. Se guarda copia previa.",
                    onClick = { selectedMode = ImportMode.REPLACE },
                )

                if (preview.warnings.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Advertencias (${preview.warnings.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (warning in preview.warnings.take(30)) {
                                Text(
                                    text = "• ${warning.rowRef}: ${warning.message}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (preview.warnings.size > 30) {
                                Text(
                                    text = "… y ${preview.warnings.size - 30} más",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedMode) },
                enabled = canConfirm,
                colors = if (selectedMode == ImportMode.REPLACE) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (selectedMode == ImportMode.REPLACE) {
                        "Reemplazar base de datos"
                    } else {
                        "Importar"
                    },
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun DatabaseRestorePreviewDialog(
    preview: ImportPreview.DatabasePreview,
    currentJornadasCount: Int,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val details = preview.details
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Reemplazar base de datos") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = preview.sourceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = "Restaurar este archivo reemplazará tus ${UiFormatters.formatInt(currentJornadasCount)} jornadas actuales por ${UiFormatters.formatInt(details.jornadasCount)} registros. Se guardará una copia local previa.",
                    style = MaterialTheme.typography.bodyMedium,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SummaryLine("Versión de esquema", "v${details.schemaVersionFound}")
                if (details.migratedFromV1) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Base v1 detectada: se migró y validó a v2 automáticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                SummaryLine("Jornadas en archivo", UiFormatters.formatInt(details.jornadasCount))
                SummaryLine("Descuentos", UiFormatters.formatInt(details.descuentosCount))
                SummaryLine("Conceptos", UiFormatters.formatInt(details.conceptosCount))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isBusy,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Reemplazar base de datos")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun ModeRadioRow(
    selected: Boolean,
    enabled: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = selected,
            enabled = enabled,
            onClick = null,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun sourceTypeLabel(sourceType: ImportSourceType): String = when (sourceType) {
    ImportSourceType.SQLITE_DB -> "SQLite"
    ImportSourceType.JSON -> "JSON"
    ImportSourceType.XLSX -> "XLSX"
}
