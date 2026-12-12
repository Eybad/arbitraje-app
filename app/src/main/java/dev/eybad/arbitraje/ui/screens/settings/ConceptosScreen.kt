package dev.eybad.arbitraje.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.ConceptoDescuento
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConceptosScreen(
    conceptos: List<ConceptoDescuento>,
    currencySymbol: String,
    onClose: () -> Unit,
    onCreateConcepto: (nombre: String, defaultMonto: Int, aliases: String?, onError: (String) -> Unit) -> Unit,
    onUpdateConcepto: (id: Long, nombre: String, defaultMonto: Int, activo: Boolean, aliases: String?, onError: (String) -> Unit) -> Unit,
    onSwapOrder: (idA: Long, idB: Long) -> Unit,
) {
    val ordered = remember(conceptos) {
        conceptos.filter { it.activo } + conceptos.filter { !it.activo }
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingConcepto by remember { mutableStateOf<ConceptoDescuento?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Conceptos de descuento") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        AppIcon(
                            resId = AppIcons.Back,
                            contentDescription = "Volver",
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                AppIcon(
                    resId = AppIcons.Add,
                    contentDescription = "Nuevo concepto",
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(items = ordered, key = { _, item -> item.id }) { index, concepto ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (concepto.activo) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (concepto.activo) concepto.nombre else "${concepto.nombre} (Inactivo)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (concepto.activo) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            val meta = buildList {
                                add("Default: ${concepto.defaultMonto} $currencySymbol")
                                concepto.aliases?.takeIf { it.isNotBlank() }?.let { add("Alias: $it") }
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    onSwapOrder(concepto.id, ordered[index - 1].id)
                                }
                            },
                            enabled = index > 0,
                        ) {
                            AppIcon(
                                resId = AppIcons.ArrowUp,
                                contentDescription = "Subir",
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = {
                                if (index < ordered.lastIndex) {
                                    onSwapOrder(concepto.id, ordered[index + 1].id)
                                }
                            },
                            enabled = index < ordered.lastIndex,
                        ) {
                            AppIcon(
                                resId = AppIcons.ArrowDown,
                                contentDescription = "Bajar",
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(onClick = { editingConcepto = concepto }) {
                            AppIcon(
                                resId = AppIcons.Edit,
                                contentDescription = "Editar",
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Switch(
                            checked = concepto.activo,
                            onCheckedChange = { checked ->
                                onUpdateConcepto(
                                    concepto.id,
                                    concepto.nombre,
                                    concepto.defaultMonto,
                                    checked,
                                    concepto.aliases,
                                ) {}
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ConceptoFormDialog(
            title = "Nuevo concepto",
            initialNombre = "",
            initialDefaultMonto = 0,
            initialAliases = "",
            currencySymbol = currencySymbol,
            onDismiss = { showCreateDialog = false },
            onSubmit = { nombre, monto, aliases, onErr ->
                onCreateConcepto(nombre, monto, aliases) { err ->
                    onErr(err)
                }
                showCreateDialog = false
            },
        )
    }

    editingConcepto?.let { target ->
        ConceptoFormDialog(
            title = "Editar concepto",
            initialNombre = target.nombre,
            initialDefaultMonto = target.defaultMonto,
            initialAliases = target.aliases.orEmpty(),
            currencySymbol = currencySymbol,
            onDismiss = { editingConcepto = null },
            onSubmit = { nombre, monto, aliases, onErr ->
                onUpdateConcepto(target.id, nombre, monto, target.activo, aliases) { err ->
                    onErr(err)
                }
                editingConcepto = null
            },
        )
    }
}

@Composable
private fun ConceptoFormDialog(
    title: String,
    initialNombre: String,
    initialDefaultMonto: Int,
    initialAliases: String,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSubmit: (nombre: String, defaultMonto: Int, aliases: String?, onError: (String) -> Unit) -> Unit,
) {
    var nombre by remember(initialNombre) { mutableStateOf(initialNombre) }
    var montoText by remember(initialDefaultMonto) { mutableStateOf(initialDefaultMonto.toString()) }
    var aliases by remember(initialAliases) { mutableStateOf(initialAliases) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = {
                        nombre = it
                        errorMessage = null
                    },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = montoText,
                    onValueChange = { input ->
                        montoText = input.filter { it.isDigit() }
                        errorMessage = null
                    },
                    label = { Text("Monto por defecto") },
                    suffix = { Text(currencySymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text("Aliases (opcional, separados por coma)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmedName = nombre.trim()
                    if (trimmedName.isEmpty()) {
                        errorMessage = "El nombre es obligatorio"
                        return@TextButton
                    }
                    try {
                        val parsedMonto = Validation.parseMonto(
                            montoText.ifBlank { "0" },
                            allowNull = false,
                            fieldLabel = "Monto por defecto",
                        )!!
                        val cleanAliases = aliases.trim().takeIf { it.isNotEmpty() }
                        onSubmit(trimmedName, parsedMonto, cleanAliases) { err ->
                            errorMessage = err
                        }
                    } catch (e: ValidationException) {
                        errorMessage = e.message ?: "Monto inválido"
                    }
                },
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}
