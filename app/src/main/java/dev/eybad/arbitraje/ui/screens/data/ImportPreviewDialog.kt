package dev.eybad.arbitraje.ui.screens.data

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.io.ImportMode
import dev.eybad.arbitraje.data.io.ImportPreview

@Composable
fun ImportPreviewDialog(
    preview: ImportPreview,
    onConfirmBundle: (ImportMode) -> Unit,
    onConfirmDatabase: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (preview) {
        is ImportPreview.BundlePreview -> BundleImportPreviewDialog(
            preview = preview,
            onConfirm = onConfirmBundle,
            onDismiss = onDismiss,
        )
        is ImportPreview.DatabasePreview -> DatabaseRestorePreviewDialog(
            preview = preview,
            onConfirm = onConfirmDatabase,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun BundleImportPreviewDialog(
    preview: ImportPreview.BundlePreview,
    onConfirm: (ImportMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedMode by remember(preview) { mutableStateOf(ImportMode.MERGE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vista previa de importación") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = preview.sourceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                SummaryLine("Jornadas válidas", preview.validJornadas.toString())
                SummaryLine("Descuentos válidos", preview.validDescuentos.toString())
                SummaryLine("Duplicadas detectadas", preview.duplicateCount.toString())
                SummaryLine("Conceptos nuevos a crear", preview.newConceptos.size.toString())

                if (preview.newConceptos.isNotEmpty()) {
                    Text(
                        text = preview.newConceptos.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider()

                Text(
                    text = "Modo de importación",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )

                ModeRadioRow(
                    selected = selectedMode == ImportMode.MERGE,
                    title = "Combinar (recomendado)",
                    subtitle = "Omite duplicados exactos y conserva tus jornadas actuales.",
                    onClick = { selectedMode = ImportMode.MERGE },
                )
                ModeRadioRow(
                    selected = selectedMode == ImportMode.REPLACE,
                    title = "Reemplazar todo",
                    subtitle = "Crea respaldo automático y reemplaza todas las jornadas actuales.",
                    onClick = { selectedMode = ImportMode.REPLACE },
                )

                if (preview.warnings.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Advertencias (${preview.warnings.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (w in preview.warnings.take(30)) {
                                Text(
                                    text = "${w.rowRef}: ${w.message}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (preview.warnings.size > 30) {
                                Text(
                                    text = "… y ${preview.warnings.size - 30} advertencias más.",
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
                enabled = preview.validJornadas > 0 || selectedMode == ImportMode.REPLACE,
                colors = if (selectedMode == ImportMode.REPLACE) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) {
                Text(if (selectedMode == ImportMode.REPLACE) "Reemplazar" else "Importar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun DatabaseRestorePreviewDialog(
    preview: ImportPreview.DatabasePreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val details = preview.details
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restaurar base de datos") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = preview.sourceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                SummaryLine("Versión de esquema", "v${details.schemaVersionFound}")
                if (details.migratedFromV1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "Migrada automáticamente de v1 a v2 (torneos conservados en notas).",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                SummaryLine("Jornadas", details.jornadasCount.toString())
                SummaryLine("Descuentos", details.descuentosCount.toString())
                SummaryLine("Conceptos", details.conceptosCount.toString())
                HorizontalDivider()
                Text(
                    text = "Se creará un respaldo local automático de tu base actual antes de reemplazarla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text("Restaurar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ModeRadioRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(6.dp))
        Column {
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
    }
}
