package dev.eybad.arbitraje.ui.screens.jornadas

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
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
import dev.eybad.arbitraje.ui.components.EstadoColorDot
import dev.eybad.arbitraje.ui.components.IsoDatePickerDialog
import dev.eybad.arbitraje.ui.format.UiFormatters
import dev.eybad.arbitraje.ui.theme.LocalMotionSpec
import dev.eybad.arbitraje.ui.theme.cardBorderStroke
import dev.eybad.arbitraje.ui.theme.rememberAppHaptics

private const val MAX_MONTO_DIGITS = 9

private data class EditableDescuentoRow(
    val conceptoId: Long,
    val conceptoNombre: String,
    val enabled: Boolean,
    val montoText: String,
    val nota: String,
)

private val EditableDescuentoListSaver = listSaver<SnapshotStateList<EditableDescuentoRow>, Any>(
    save = { rows ->
        buildList(rows.size * 5) {
            rows.forEach { row ->
                add(row.conceptoId)
                add(row.conceptoNombre)
                add(row.enabled)
                add(row.montoText)
                add(row.nota)
            }
        }
    },
    restore = { flat ->
        mutableStateListOf<EditableDescuentoRow>().apply {
            var i = 0
            while (i + 4 < flat.size) {
                add(
                    EditableDescuentoRow(
                        conceptoId = (flat[i] as Number).toLong(),
                        conceptoNombre = flat[i + 1] as String,
                        enabled = flat[i + 2] as Boolean,
                        montoText = flat[i + 3] as String,
                        nota = flat[i + 4] as String,
                    ),
                )
                i += 5
            }
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JornadaEditorScreen(
    existingJornada: Jornada?,
    conceptos: List<ConceptoDescuento>,
    preferences: AppPreferences,
    todayIso: String,
    yesterdayIso: String,
    onClose: () -> Unit,
    onSave: (editId: Long?, draft: JornadaDraft, onError: (String) -> Unit) -> Unit,
    lastArbitratedJornada: Jornada? = null,
    templateJornada: Jornada? = null,
) {
    val isEditing = existingJornada != null
    val prefillSource = existingJornada ?: templateJornada
    val editorSessionKey = existingJornada?.id ?: templateJornada?.id?.let { -it } ?: 0L
    val haptics = rememberAppHaptics()
    val motion = LocalMotionSpec.current
    val scrollState = rememberScrollState()
    val activeConceptos = remember(conceptos) { conceptos.filter { it.activo } }

    val initialFecha = existingJornada?.fecha ?: todayIso
    val initialEstado = prefillSource?.estado ?: Estado.ARBITRADO
    val initialPartidos = prefillSource?.partidosTotal?.let { Validation.formatPartidos(it) }.orEmpty()
    val initialBruto = prefillSource?.bruto?.toString().orEmpty()
    val initialNota = prefillSource?.nota.orEmpty()
    val initialRoles = prefillSource?.rolesDetalle.orEmpty()
    val initialCerteza = prefillSource?.certeza ?: Certeza.CONFIRMADO

    var fecha by rememberSaveable(editorSessionKey) { mutableStateOf(initialFecha) }
    var estadoName by rememberSaveable(editorSessionKey) { mutableStateOf(initialEstado.name) }
    val estado = Estado.fromStorage(estadoName) ?: Estado.ARBITRADO
    var partidosText by rememberSaveable(editorSessionKey) { mutableStateOf(initialPartidos) }
    var brutoText by rememberSaveable(editorSessionKey) { mutableStateOf(initialBruto) }
    var nota by rememberSaveable(editorSessionKey) { mutableStateOf(initialNota) }
    var rolesDetalle by rememberSaveable(editorSessionKey) { mutableStateOf(initialRoles) }
    var certezaName by rememberSaveable(editorSessionKey) { mutableStateOf(initialCerteza.name) }
    val certeza = Certeza.entries.firstOrNull { it.name == certezaName } ?: Certeza.CONFIRMADO
    var advancedExpanded by rememberSaveable(editorSessionKey) {
        mutableStateOf(
            preferences.showAdvancedFields ||
                initialRoles.isNotBlank() ||
                initialCerteza != Certeza.CONFIRMADO,
        )
    }

    val defaultDescuentoRows = remember(editorSessionKey) {
        if (prefillSource != null) {
            prefillSource.descuentos.map { d ->
                EditableDescuentoRow(
                    conceptoId = d.conceptoId,
                    conceptoNombre = d.conceptoNombre,
                    enabled = true,
                    montoText = d.monto.toString(),
                    nota = d.nota.orEmpty(),
                )
            }
        } else {
            activeConceptos
                .filter { it.defaultMonto > 0 }
                .map { c ->
                    EditableDescuentoRow(
                        conceptoId = c.id,
                        conceptoNombre = c.nombre,
                        enabled = true,
                        montoText = c.defaultMonto.toString(),
                        nota = "",
                    )
                }
        }
    }

    val descuentoRows = rememberSaveable(editorSessionKey, saver = EditableDescuentoListSaver) {
        mutableStateListOf<EditableDescuentoRow>().apply { addAll(defaultDescuentoRows) }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var otherEstadoMenuExpanded by remember { mutableStateOf(false) }
    var addConceptoMenuExpanded by remember { mutableStateOf(false) }
    var pendingStateChange by remember { mutableStateOf<Estado?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(validationError) {
        if (validationError != null) {
            scrollState.animateScrollTo(0)
        }
    }

    val hasUnsavedChanges = fecha != initialFecha ||
        estado != initialEstado ||
        partidosText != initialPartidos ||
        brutoText != initialBruto ||
        nota != initialNota ||
        rolesDetalle != initialRoles ||
        certeza != initialCerteza ||
        descuentoRows.toList() != defaultDescuentoRows

    val requestClose: () -> Unit = {
        if (hasUnsavedChanges && !isSaving) {
            showDiscardConfirm = true
        } else {
            onClose()
        }
    }

    BackHandler(enabled = true) {
        requestClose()
    }

    val hasManualFinancialInput: () -> Boolean = {
        val discountsChanged = if (isEditing) {
            descuentoRows.any { it.enabled }
        } else {
            descuentoRows.toList() != defaultDescuentoRows
        }
        brutoText.isNotBlank() || partidosText.isNotBlank() || discountsChanged
    }

    val requestStateChange: (Estado) -> Unit = { target ->
        if (target != estado) {
            if (estado == Estado.ARBITRADO && target != Estado.ARBITRADO && hasManualFinancialInput()) {
                pendingStateChange = target
            } else {
                estadoName = target.name
                if (target != Estado.ARBITRADO) {
                    brutoText = ""
                    partidosText = ""
                    descuentoRows.clear()
                } else if (!isEditing && descuentoRows.isEmpty()) {
                    descuentoRows.addAll(defaultDescuentoRows)
                }
                validationError = null
            }
        }
    }

    val applyRepeatLast: () -> Unit = {
        val template = lastArbitratedJornada
        if (template != null) {
            haptics.confirm()
            estadoName = Estado.ARBITRADO.name
            partidosText = template.partidosTotal?.let { Validation.formatPartidos(it) }.orEmpty()
            brutoText = template.bruto?.toString().orEmpty()
            descuentoRows.clear()
            for (d in template.descuentos) {
                descuentoRows.add(
                    EditableDescuentoRow(
                        conceptoId = d.conceptoId,
                        conceptoNombre = d.conceptoNombre,
                        enabled = true,
                        montoText = d.monto.toString(),
                        nota = d.nota.orEmpty(),
                    ),
                )
            }
            validationError = null
        }
    }

    val submitDraft: () -> Unit = {
        if (!isSaving) {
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
                isSaving = true
                haptics.confirm()
                onSave(existingJornada?.id, draft) { err ->
                    isSaving = false
                    validationError = err
                }
            } catch (e: ValidationException) {
                validationError = e.message ?: "Revisá los campos ingresados"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            isEditing -> "Editar jornada"
                            templateJornada != null -> "Duplicar jornada"
                            else -> "Nueva jornada"
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = requestClose) {
                        AppIcon(
                            resId = AppIcons.Back,
                            contentDescription = "Volver",
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = submitDraft,
                        enabled = !isSaving,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(
                            text = if (isSaving) "Guardando…" else "Guardar",
                            fontWeight = FontWeight.SemiBold,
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
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (validationError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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

            if (!isEditing && templateJornada == null && lastArbitratedJornada != null) {
                Surface(
                    onClick = applyRepeatLast,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(
                            resId = AppIcons.Repeat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Repetir última jornada",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val previewSummary = buildList {
                                lastArbitratedJornada.partidosTotal?.let {
                                    add("${Validation.formatPartidos(it)} part.")
                                }
                                lastArbitratedJornada.neto?.let {
                                    add("Neto ${UiFormatters.formatMoney(it, preferences.currencySymbol)}")
                                }
                            }.joinToString(" · ")
                            if (previewSummary.isNotEmpty()) {
                                Text(
                                    text = previewSummary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fecha,
                    onValueChange = {
                        fecha = it
                        validationError = null
                    },
                    label = { Text("Fecha (AAAA-MM-DD)") },
                    supportingText = {
                        val humanDate = UiFormatters.formatJornadaDateLong(fecha)
                        if (humanDate != fecha) {
                            Text(humanDate)
                        }
                    },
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
                    FilterChip(
                        selected = fecha == todayIso,
                        onClick = {
                            fecha = todayIso
                            validationError = null
                        },
                        label = { Text("Hoy") },
                    )
                    FilterChip(
                        selected = fecha == yesterdayIso,
                        onClick = {
                            fecha = yesterdayIso
                            validationError = null
                        },
                        label = { Text("Ayer") },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Estado",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val favoriteList = remember(preferences.favoriteStates) {
                    preferences.favoriteStates.toList()
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (fav in favoriteList) {
                        FilterChip(
                            selected = estado == fav,
                            onClick = { requestStateChange(fav) },
                            leadingIcon = { EstadoColorDot(estado = fav) },
                            label = { Text(fav.label) },
                        )
                    }
                    Box {
                        val isNonFavoriteSelected = estado !in preferences.favoriteStates
                        FilterChip(
                            selected = isNonFavoriteSelected,
                            onClick = { otherEstadoMenuExpanded = true },
                            leadingIcon = if (isNonFavoriteSelected) {
                                { EstadoColorDot(estado = estado) }
                            } else {
                                null
                            },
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
                                    leadingIcon = { EstadoColorDot(estado = candidate) },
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

            if (estado == Estado.ARBITRADO) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                        placeholder = { Text("Ej. 2") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = brutoText,
                        onValueChange = { input ->
                            brutoText = input.filter { it.isDigit() }.take(MAX_MONTO_DIGITS)
                            validationError = null
                        },
                        label = { Text("Bruto") },
                        suffix = { Text(preferences.currencySymbol) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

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
                        val existingIds = remember(existingJornada?.id) {
                            existingJornada?.descuentos?.map { it.conceptoId }?.toSet().orEmpty()
                        }
                        val availableToAdd = conceptos.filter { c ->
                            (c.activo || c.id in existingIds) &&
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
                                    Text("Agregar")
                                }
                                DropdownMenu(
                                    expanded = addConceptoMenuExpanded,
                                    onDismissRequest = { addConceptoMenuExpanded = false },
                                ) {
                                    for (concepto in availableToAdd) {
                                        DropdownMenuItem(
                                            text = {
                                                val defaultSuffix = if (concepto.defaultMonto > 0) {
                                                    " (${UiFormatters.formatMoney(concepto.defaultMonto, preferences.currencySymbol)})"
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
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = cardBorderStroke(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(
                                    animationSpec = tween(
                                        durationMillis = if (motion.enabled) motion.fastMs else 0,
                                        easing = FastOutSlowInEasing,
                                    ),
                                ),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                                            haptics.lightTap()
                                            descuentoRows[index] = row.copy(enabled = checked)
                                        },
                                    )
                                }
                                AnimatedVisibility(
                                    visible = row.enabled,
                                    enter = if (motion.enabled) {
                                        expandVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                                            fadeIn(tween(motion.fastMs))
                                    } else {
                                        fadeIn(tween(0))
                                    },
                                    exit = if (motion.enabled) {
                                        shrinkVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                                            fadeOut(tween(motion.fastMs))
                                    } else {
                                        fadeOut(tween(0))
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = row.montoText,
                                            onValueChange = { input ->
                                                descuentoRows[index] = row.copy(
                                                    montoText = input.filter { it.isDigit() }.take(MAX_MONTO_DIGITS),
                                                )
                                                validationError = null
                                            },
                                            label = { Text("Monto") },
                                            suffix = { Text(preferences.currencySymbol) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(0.95f),
                                        )
                                        OutlinedTextField(
                                            value = row.nota,
                                            onValueChange = { input ->
                                                descuentoRows[index] = row.copy(nota = input)
                                            },
                                            label = { Text("Nota") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.25f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val liveBruto = brutoText.toIntOrNull()
                val liveDescuentos = descuentoRows
                    .filter { it.enabled }
                    .sumOf { it.montoText.toIntOrNull() ?: 0 }
                val liveNeto = liveBruto?.let { it - liveDescuentos }
                val isNegativeNeto = liveNeto != null && liveNeto < 0

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isNegativeNeto) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (isNegativeNeto) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Resumen neto",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            val breakdownText = when {
                                liveBruto != null ->
                                    "${UiFormatters.formatInt(liveBruto)} \u2212 ${UiFormatters.formatInt(liveDescuentos)}"
                                liveDescuentos > 0 ->
                                    "Ingresá el bruto · Desc ${UiFormatters.formatDiscount(liveDescuentos, preferences.currencySymbol)}"
                                else -> "Ingresá el bruto"
                            }
                            Text(
                                text = breakdownText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        Text(
                            text = liveNeto?.let { UiFormatters.formatMoney(it, preferences.currencySymbol) } ?: "—",
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = nota,
                onValueChange = { nota = it },
                label = { Text("Nota (opcional)") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            if (estado != Estado.ARBITRADO) {
                Button(
                    onClick = submitDraft,
                    enabled = !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        text = if (isSaving) "Guardando…" else "Guardar como ${estado.label}",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            TextButton(
                onClick = { advancedExpanded = !advancedExpanded },
                modifier = Modifier.align(Alignment.Start),
            ) {
                AppIcon(
                    resId = if (advancedExpanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (advancedExpanded) "Ocultar detalles" else "Más detalles",
                )
            }

            AnimatedVisibility(
                visible = advancedExpanded,
                enter = if (motion.enabled) {
                    expandVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                        fadeIn(tween(motion.fastMs))
                } else {
                    fadeIn(tween(0))
                },
                exit = if (motion.enabled) {
                    shrinkVertically(tween(motion.fastMs, easing = FastOutSlowInEasing)) +
                        fadeOut(tween(motion.fastMs))
                } else {
                    fadeOut(tween(0))
                },
            ) {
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
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (option in Certeza.entries) {
                            FilterChip(
                                selected = certeza == option,
                                onClick = { certezaName = option.name },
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
        IsoDatePickerDialog(
            initialIsoDate = fecha,
            fallbackIsoDate = todayIso,
            onSelectDate = { picked ->
                fecha = picked
                validationError = null
            },
            onDismiss = { showDatePicker = false },
        )
    }

    pendingStateChange?.let { nextEstado ->
        ConfirmDialog(
            title = "Cambiar estado",
            message = "Al cambiar a ${nextEstado.label}, se limpiarán el monto bruto, partidos y los descuentos asociados. ¿Continuar?",
            confirmLabel = "Confirmar",
            isDestructive = true,
            onConfirm = {
                estadoName = nextEstado.name
                brutoText = ""
                partidosText = ""
                descuentoRows.clear()
                pendingStateChange = null
                validationError = null
            },
            onDismiss = { pendingStateChange = null },
        )
    }

    if (showDiscardConfirm) {
        ConfirmDialog(
            title = "Descartar cambios",
            message = "Tenés cambios sin guardar en esta jornada. ¿Querés salir igual?",
            confirmLabel = "Descartar",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirm = false
                onClose()
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
}
