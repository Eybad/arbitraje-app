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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.ConceptoDescuento
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.state.SnackbarEvent
import dev.eybad.arbitraje.ui.state.UndoAction
import dev.eybad.arbitraje.ui.theme.cardBorderStroke
import dev.eybad.arbitraje.ui.theme.rememberAppHaptics

private const val MAX_MONTO_DIGITS = 9

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConceptosScreen(
    conceptos: List<ConceptoDescuento>,
    currencySymbol: String,
    onClose: () -> Unit,
    onCreateConcepto: (nombre: String, defaultMonto: Int, aliases: String?, onError: (String) -> Unit) -> Unit,
    onUpdateConcepto: (
        id: Long,
        nombre: String,
        defaultMonto: Int,
        activo: Boolean,
        aliases: String?,
        onError: ((String) -> Unit)?,
    ) -> Unit,
    onSwapOrder: (idA: Long, idB: Long) -> Unit,
    snackbarEvent: SnackbarEvent? = null,
    onPerformUndo: ((UndoAction) -> Unit)? = null,
    snackbarMessage: String? = null,
    onClearSnackbar: () -> Unit = {},
    onCreateConceptoWithResult: (
        (nombre: String, defaultMonto: Int, aliases: String?, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit
    )? = null,
    onUpdateConceptoWithResult: (
        (
            id: Long,
            nombre: String,
            defaultMonto: Int,
            activo: Boolean,
            aliases: String?,
            onSuccess: () -> Unit,
            onError: (String) -> Unit,
        ) -> Unit
    )? = null,
) {
    val activeList = remember(conceptos) {
        conceptos.filter { it.activo }.sortedWith(compareBy<ConceptoDescuento> { it.orden ?: Int.MAX_VALUE }.thenBy { it.id })
    }
    val inactiveList = remember(conceptos) {
        conceptos.filter { !it.activo }.sortedWith(compareBy<ConceptoDescuento> { it.orden ?: Int.MAX_VALUE }.thenBy { it.id })
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingConcepto by remember { mutableStateOf<ConceptoDescuento?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val haptics = rememberAppHaptics()

    LaunchedEffect(snackbarEvent?.id, snackbarMessage) {
        if (snackbarEvent != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = snackbarEvent.message,
                actionLabel = snackbarEvent.actionLabel,
                withDismissAction = snackbarEvent.actionLabel != null,
                duration = if (snackbarEvent.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && snackbarEvent.undoAction != null && onPerformUndo != null) {
                onPerformUndo(snackbarEvent.undoAction)
            } else {
                onClearSnackbar()
            }
        } else if (snackbarMessage != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(snackbarMessage)
            onClearSnackbar()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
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
            FloatingActionButton(
                onClick = {
                    haptics.lightTap()
                    showCreateDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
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
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (activeList.isNotEmpty()) {
                item(key = "header_active", contentType = "section_header") {
                    Text(
                        text = "Activos (${activeList.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                itemsIndexed(
                    items = activeList,
                    key = { _, c -> c.id },
                    contentType = { _, _ -> "concepto" },
                ) { index, concepto ->
                    ConceptoRowCard(
                        concepto = concepto,
                        currencySymbol = currencySymbol,
                        canMoveUp = index > 0,
                        canMoveDown = index < activeList.lastIndex,
                        onMoveUp = {
                            haptics.lightTap()
                            onSwapOrder(concepto.id, activeList[index - 1].id)
                        },
                        onMoveDown = {
                            haptics.lightTap()
                            onSwapOrder(concepto.id, activeList[index + 1].id)
                        },
                        onEdit = { editingConcepto = concepto },
                        onToggleActive = { checked ->
                            haptics.lightTap()
                            onUpdateConcepto(
                                concepto.id,
                                concepto.nombre,
                                concepto.defaultMonto,
                                checked,
                                concepto.aliases,
                                null,
                            )
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (inactiveList.isNotEmpty()) {
                item(key = "header_inactive", contentType = "section_header") {
                    Text(
                        text = "Inactivos (${inactiveList.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                itemsIndexed(
                    items = inactiveList,
                    key = { _, c -> c.id },
                    contentType = { _, _ -> "concepto" },
                ) { index, concepto ->
                    ConceptoRowCard(
                        concepto = concepto,
                        currencySymbol = currencySymbol,
                        canMoveUp = index > 0,
                        canMoveDown = index < inactiveList.lastIndex,
                        onMoveUp = {
                            haptics.lightTap()
                            onSwapOrder(concepto.id, inactiveList[index - 1].id)
                        },
                        onMoveDown = {
                            haptics.lightTap()
                            onSwapOrder(concepto.id, inactiveList[index + 1].id)
                        },
                        onEdit = { editingConcepto = concepto },
                        onToggleActive = { checked ->
                            haptics.lightTap()
                            onUpdateConcepto(
                                concepto.id,
                                concepto.nombre,
                                concepto.defaultMonto,
                                checked,
                                concepto.aliases,
                                null,
                            )
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        ConceptoFormDialog(
            title = "Nuevo concepto",
            initialNombre = "",
            initialDefaultMonto = "0",
            initialAliases = "",
            currencySymbol = currencySymbol,
            onDismiss = { showCreateDialog = false },
            onSave = { nombre, defaultMonto, aliases, onSuccess, onErr ->
                if (onCreateConceptoWithResult != null) {
                    onCreateConceptoWithResult(nombre, defaultMonto, aliases, onSuccess, onErr)
                } else {
                    onCreateConcepto(nombre, defaultMonto, aliases, onErr)
                    onSuccess()
                }
            },
        )
    }

    editingConcepto?.let { target ->
        ConceptoFormDialog(
            title = "Editar concepto",
            initialNombre = target.nombre,
            initialDefaultMonto = target.defaultMonto.toString(),
            initialAliases = target.aliases.orEmpty(),
            currencySymbol = currencySymbol,
            onDismiss = { editingConcepto = null },
            onSave = { nombre, defaultMonto, aliases, onSuccess, onErr ->
                if (onUpdateConceptoWithResult != null) {
                    onUpdateConceptoWithResult(
                        target.id,
                        nombre,
                        defaultMonto,
                        target.activo,
                        aliases,
                        onSuccess,
                        onErr,
                    )
                } else {
                    onUpdateConcepto(target.id, nombre, defaultMonto, target.activo, aliases, onErr)
                    onSuccess()
                }
            },
        )
    }
}

@Composable
private fun ConceptoRowCard(
    concepto: ConceptoDescuento,
    currencySymbol: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (concepto.activo) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = cardBorderStroke(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = concepto.nombre,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (concepto.activo) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = concepto.activo,
                    onCheckedChange = onToggleActive,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val meta = buildString {
                    append("Default: ${UiFormatters.formatMoney(concepto.defaultMonto, currencySymbol)}")
                    concepto.aliases?.takeIf { it.isNotBlank() }?.let {
                        append(" · Alias: $it")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(40.dp),
                ) {
                    AppIcon(
                        resId = AppIcons.ArrowUp,
                        contentDescription = "Subir",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(40.dp),
                ) {
                    AppIcon(
                        resId = AppIcons.ArrowDown,
                        contentDescription = "Bajar",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(40.dp),
                ) {
                    AppIcon(
                        resId = AppIcons.Edit,
                        contentDescription = "Editar concepto",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConceptoFormDialog(
    title: String,
    initialNombre: String,
    initialDefaultMonto: String,
    initialAliases: String,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        nombre: String,
        defaultMonto: Int,
        aliases: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    var nombre by remember(initialNombre) { mutableStateOf(initialNombre) }
    var montoText by remember(initialDefaultMonto) { mutableStateOf(initialDefaultMonto) }
    var aliases by remember(initialAliases) { mutableStateOf(initialAliases) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = {
                        nombre = it
                        errorMessage = null
                    },
                    label = { Text("Nombre") },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = montoText,
                    onValueChange = { input ->
                        montoText = input.filter { it.isDigit() }.take(MAX_MONTO_DIGITS)
                        errorMessage = null
                    },
                    label = { Text("Monto por defecto") },
                    suffix = { Text(currencySymbol) },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text("Aliases separados por coma (opcional)") },
                    singleLine = true,
                    enabled = !isSaving,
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
                enabled = !isSaving,
                onClick = {
                    try {
                        val cleanName = nombre.trim()
                        if (cleanName.isEmpty()) {
                            errorMessage = "El nombre no puede estar vacío"
                            return@TextButton
                        }
                        val parsedMonto = Validation.parseMonto(
                            montoText.ifBlank { "0" },
                            allowNull = false,
                            fieldLabel = "Monto por defecto",
                        )!!
                        val cleanAliases = aliases.trim().takeIf { it.isNotEmpty() }
                        isSaving = true
                        errorMessage = null
                        onSave(
                            cleanName,
                            parsedMonto,
                            cleanAliases,
                            {
                                isSaving = false
                                onDismiss()
                            },
                            { err ->
                                isSaving = false
                                errorMessage = err
                            },
                        )
                    } catch (e: ValidationException) {
                        errorMessage = e.message ?: "Datos inválidos"
                    }
                },
            ) {
                Text(if (isSaving) "Guardando…" else "Guardar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text("Cancelar")
            }
        },
    )
}
