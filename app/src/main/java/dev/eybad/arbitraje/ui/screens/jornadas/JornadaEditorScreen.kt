package dev.eybad.arbitraje.ui.screens.jornadas

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.data.prefs.AppPreferences
import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.ConceptoDescuento
import dev.eybad.arbitraje.domain.DescuentoDraft
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaDraft
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import dev.eybad.arbitraje.ui.components.AppIcon
import dev.eybad.arbitraje.ui.components.AppIcons
import dev.eybad.arbitraje.ui.components.ConfirmDialog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private data class EditableDescuentoRow(
    val conceptoId: Long,
    val conceptoNombre: String,
    val enabled: Boolean,
    val montoText: String,
    val nota: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JornadaEditorScreen(
    existingJornada: Jornada?,
    conceptos: List<ConceptoDescuento>,
    preferences: AppPreferences,
    todayIso: String,
    yesterdayIso: String,
    onClose: () -> Unit,
    onSave: (editId: Long?, draft: JornadaDraft, onError: (String) -> Unit) -> Unit,
) {
    val isEditing = existingJornada != null
    val activeConceptos = remember(conceptos) { conceptos.filter { it.activo } }

    var fecha by remember(existingJornada?.id) {
        mutableStateOf(existingJornada?.fecha ?: todayIso)
    }
    var estado by remember(existingJornada?.id) {
        mutableStateOf(existingJornada?.estado ?: Estado.ARBITRADO)
    }
    var partidosText by remember(existingJornada?.id) {
        mutableStateOf(
            existingJornada?.partidosTotal?.let { Validation.formatPartidos(it) }.orEmpty(),
        )
    }
    var brutoText by remember(existingJornada?.id) {
        mutableStateOf(existingJornada?.bruto?.toString().orEmpty())
    }
    var nota by remember(existingJornada?.id) {
        mutableStateOf(existingJornada?.nota.orEmpty())
    }
    var rolesDetalle by remember(existingJornada?.id) {
        mutableStateOf(existingJornada?.rolesDetalle.orEmpty())
    }
    var certeza by remember(existingJornada?.id) {
        mutableStateOf(existingJornada?.certeza ?: Certeza.CONFIRMADO)
    }
    var advancedExpanded by remember(existingJornada?.id, preferences.showAdvancedFields) {
        mutableStateOf(
            preferences.showAdvancedFields ||
                !existingJornada?.rolesDetalle.isNullOrBlank() ||
                (existingJornada != null && existingJornada.certeza != Certeza.CONFIRMADO),
        )
    }

    val descuentoRows = remember(existingJornada?.id, activeConceptos) {
        val list = mutableStateListOf<EditableDescuentoRow>()
        if (existingJornada != null) {
            for (d in existingJornada.descuentos) {
                list.add(
                    EditableDescuentoRow(
                        conceptoId = d.conceptoId,
                        conceptoNombre = d.conceptoNombre,
                        enabled = true,
                        montoText = d.monto.toString(),
                        nota = d.nota.orEmpty(),
                    ),
                )
            }
        } else {
            for (c in activeConceptos) {
                if (c.defaultMonto > 0) {
                    list.add(
                        EditableDescuentoRow(
                            conceptoId = c.id,
                            conceptoNombre = c.nombre,
                            enabled = true,
                            montoText = c.defaultMonto.toString(),
                            nota = "",
                        ),
                    )
                }
            }
        }
        list
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var otherEstadoMenuExpanded by remember { mutableStateOf(false) }
    var addConceptoMenuExpanded by remember { mutableStateOf(false) }
    var pendingStateChange by remember { mutableStateOf<Estado?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requestStateChange: (Estado) -> Unit = { target ->
        if (target == estado) {
            // No-op when re-selecting the active state.
        } else if (
            estado == Estado.ARBITRADO &&
            target != Estado.ARBITRADO &&
            (descuentoRows.any { it.enabled } || brutoText.isNotBlank())
        ) {
            pendingStateChange = target
        } else {
            estado = target
            validationError = null
        }
    }

    val submitDraft: () -> Unit = {
        try {
            Validation.validateIsoDate(fecha)
            val parsedPartidos = if (estado == Estado.ARBITRADO) {
                Validation.parsePartidos(partidosText)
            } else {
                null
            }
            val parsedBruto = if (estado == Estado.ARBITRADO) {
                Validation.parseMonto(brutoText, allowNull = true, fieldLabel = "Bruto")
            } else {
                null
            }
            val parsedDescuentos = if (estado == Estado.ARBITRADO) {
                descuentoRows
                    .filter { it.enabled }
                    .map { row ->
                        val monto = Validation.parseMonto(
                            row.montoText,
                            allowNull = false,
                            fieldLabel = "Descuento (${row.conceptoNombre})",
                        )!!
                        DescuentoDraft(
                            conceptoId = row.conceptoId,
                            monto = monto,
                            nota = row.nota.trim().takeIf { it.isNotEmpty() },
                        )
                    }
            } else {
                emptyList()
            }

            val draft = Validation.validateJornadaDraft(
                JornadaDraft(
                    fecha = fecha.trim(),
                    estado = estado,
                    partidosTotal = parsedPartidos,
                    rolesDetalle = rolesDetalle.trim().takeIf { it.isNotEmpty() },
                    bruto = parsedBruto,
                    certeza = certeza,
                    nota = nota.trim().takeIf { it.isNotEmpty() },
                    descuentos = parsedDescuentos,
                ),
            )
            validationError = null
            onSave(existingJornada?.id, draft) { err ->
                validationError = err
            }
        } catch (e: ValidationException) {
            validationError = e.message ?: "Revisá los campos ingresados"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = if (isEditing) "Editar jornada" else "Nueva jornada")
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        AppIcon(
                            resId = AppIcons.Back,
                            contentDescription = "Volver",
                        )
                    }
                },
                actions = {
                    TextButton(onClick = submitDraft) {
                        Text(
                            text = "Guardar",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (validationError != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Date section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fecha,
                    onValueChange = {
                        fecha = it
                        validationError = null
                    },
                    label = { Text("Fecha (AAAA-MM-DD)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            AppIcon(
                                resId = AppIcons.Calendar,
                                contentDescription = "Elegir fecha",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            fecha = todayIso
                            validationError = null
                        },
                        label = { Text("Hoy") },
                    )
                    AssistChip(
                        onClick = {
                            fecha = yesterdayIso
                            validationError = null
                        },
                        label = { Text("Ayer") },
                    )
                }
            }

            // Estado section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Estado",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val favoriteList = remember(preferences.favoriteStates) {
                    preferences.favoriteStates.toList()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (fav in favoriteList) {
                        FilterChip(
                            selected = estado == fav,
                            onClick = { requestStateChange(fav) },
                            label = { Text(fav.label) },
                        )
                    }
                    Box {
                        val isNonFavoriteSelected = estado !in preferences.favoriteStates
                        FilterChip(
                            selected = isNonFavoriteSelected,
                            onClick = { otherEstadoMenuExpanded = true },
                            label = {
                                Text(
                                    text = if (isNonFavoriteSelected) estado.label else "Otro estado…",
                                )
                            },
                        )
                        DropdownMenu(
                            expanded = otherEstadoMenuExpanded,
                            onDismissRequest = { otherEstadoMenuExpanded = false },
                        ) {
                            for (candidate in Estado.entries) {
                                DropdownMenuItem(
                                    text = { Text(candidate.label) },
                                    onClick = {
                                        otherEstadoMenuExpanded = false
                                        requestStateChange(candidate)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Financial block (ARBITRADO only)
            if (estado == Estado.ARBITRADO) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = partidosText,
                        onValueChange = {
                            partidosText = it
                            validationError = null
                        },
                        label = { Text("Partidos") },
                        placeholder = { Text("Ej. 2 o 2.5") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = brutoText,
                        onValueChange = { input ->
                            brutoText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Bruto") },
                        suffix = { Text(preferences.currencySymbol) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Descuentos
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Descuentos",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val availableToAdd = activeConceptos.filter { c ->
                            descuentoRows.none { it.conceptoId == c.id }
                        }
                        if (availableToAdd.isNotEmpty()) {
                            Box {
                                OutlinedButton(onClick = { addConceptoMenuExpanded = true }) {
                                    AppIcon(
                                        resId = AppIcons.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Agregar concepto")
                                }
                                DropdownMenu(
                                    expanded = addConceptoMenuExpanded,
                                    onDismissRequest = { addConceptoMenuExpanded = false },
                                ) {
                                    for (concepto in availableToAdd) {
                                        DropdownMenuItem(
                                            text = {
                                                val defaultSuffix = if (concepto.defaultMonto > 0) {
                                                    " (${concepto.defaultMonto} ${preferences.currencySymbol})"
                                                } else {
                                                    ""
                                                }
                                                Text("${concepto.nombre}$defaultSuffix")
                                            },
                                            onClick = {
                                                addConceptoMenuExpanded = false
                                                descuentoRows.add(
                                                    EditableDescuentoRow(
                                                        conceptoId = concepto.id,
                                                        conceptoNombre = concepto.nombre,
                                                        enabled = true,
                                                        montoText = concepto.defaultMonto.toString(),
                                                        nota = "",
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    descuentoRows.forEachIndexed { index, row ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = row.conceptoNombre,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = row.enabled,
                                        onCheckedChange = { checked ->
                                            descuentoRows[index] = row.copy(enabled = checked)
                                        },
                                    )
                                    IconButton(
                                        onClick = { descuentoRows.removeAt(index) },
                                    ) {
                                        AppIcon(
                                            resId = AppIcons.Close,
                                            contentDescription = "Quitar concepto",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                if (row.enabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = row.montoText,
                                            onValueChange = { input ->
                                                descuentoRows[index] = row.copy(
                                                    montoText = input.filter { it.isDigit() },
                                                )
                                                validationError = null
                                            },
                                            label = { Text("Monto") },
                                            suffix = { Text(preferences.currencySymbol) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = row.nota,
                                            onValueChange = { input ->
                                                descuentoRows[index] = row.copy(nota = input)
                                            },
                                            label = { Text("Nota (opcional)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.3f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Neto card
                val liveBruto = brutoText.toIntOrNull()
                val liveDescuentos = descuentoRows
                    .filter { it.enabled }
                    .sumOf { it.montoText.toIntOrNull() ?: 0 }
                val liveNetoText = if (liveBruto != null) {
                    "${liveBruto - liveDescuentos} ${preferences.currencySymbol}"
                } else {
                    "-"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Resumen neto",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                text = "${liveBruto ?: "-"} − $liveDescuentos",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(
                            text = liveNetoText,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Nota
            OutlinedTextField(
                value = nota,
                onValueChange = { nota = it },
                label = { Text("Nota (opcional)") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            // Collapsible Avanzado section
            TextButton(
                onClick = { advancedExpanded = !advancedExpanded },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text(
                    text = if (advancedExpanded) "Ocultar avanzado" else "Mostrar avanzado",
                )
            }

            if (advancedExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = rolesDetalle,
                        onValueChange = { rolesDetalle = it },
                        label = { Text("Roles / detalle (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Certeza",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (option in Certeza.entries) {
                            FilterChip(
                                selected = certeza == option,
                                onClick = { certeza = option },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(fecha) {
            try {
                Validation.validateIsoDate(fecha)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            } catch (_: Exception) {
                LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            fecha = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            validationError = null
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    pendingStateChange?.let { nextEstado ->
        ConfirmDialog(
            title = "Cambiar estado",
            message = "Al cambiar a ${nextEstado.label}, se limpiarán el monto bruto, partidos y los descuentos asociados. ¿Continuar?",
            confirmLabel = "Confirmar",
            isDestructive = true,
            onConfirm = {
                estado = nextEstado
                brutoText = ""
                partidosText = ""
                descuentoRows.clear()
                pendingStateChange = null
                validationError = null
            },
            onDismiss = { pendingStateChange = null },
        )
    }
}
