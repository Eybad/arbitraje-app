package dev.eybad.arbitraje.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsoDatePickerDialog(
    initialIsoDate: String?,
    fallbackIsoDate: String,
    onSelectDate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = remember(initialIsoDate, fallbackIsoDate) {
        val candidate = initialIsoDate?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackIsoDate
        val localDate = try {
            Validation.validateIsoDate(candidate)
        } catch (_: Exception) {
            try {
                Validation.validateIsoDate(fallbackIsoDate)
            } catch (_: Exception) {
                LocalDate.now()
            }
        }
        localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toString()
                        onSelectDate(picked)
                    }
                    onDismiss()
                },
            ) {
                Text("Aceptar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@Composable
fun DateRangeDialog(
    initialFrom: String?,
    initialTo: String?,
    fallbackIsoDate: String,
    onApply: (from: String?, to: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var fromText by remember(initialFrom) { mutableStateOf(initialFrom.orEmpty()) }
    var toText by remember(initialTo) { mutableStateOf(initialTo.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pickingField by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rango de fechas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fromText,
                    onValueChange = {
                        fromText = it
                        errorMessage = null
                    },
                    label = { Text("Desde (AAAA-MM-DD)") },
                    placeholder = { Text("2026-01-01") },
                    singleLine = true,
                    isError = errorMessage != null,
                    trailingIcon = {
                        IconButton(onClick = { pickingField = 0 }) {
                            AppIcon(
                                resId = AppIcons.Calendar,
                                contentDescription = "Elegir fecha inicial",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = toText,
                    onValueChange = {
                        toText = it
                        errorMessage = null
                    },
                    label = { Text("Hasta (AAAA-MM-DD)") },
                    placeholder = { Text("2026-12-31") },
                    singleLine = true,
                    isError = errorMessage != null,
                    trailingIcon = {
                        IconButton(onClick = { pickingField = 1 }) {
                            AppIcon(
                                resId = AppIcons.Calendar,
                                contentDescription = "Elegir fecha final",
                            )
                        }
                    },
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
                    try {
                        val cleanFrom = fromText.trim().takeIf { it.isNotEmpty() }?.also {
                            Validation.validateIsoDate(it)
                        }
                        val cleanTo = toText.trim().takeIf { it.isNotEmpty() }?.also {
                            Validation.validateIsoDate(it)
                        }
                        if (cleanFrom == null && cleanTo == null) {
                            errorMessage = "Ingresá al menos una fecha de inicio o fin"
                            return@TextButton
                        }
                        if (cleanFrom != null && cleanTo != null && cleanFrom > cleanTo) {
                            errorMessage = "La fecha inicial no puede ser posterior a la final"
                            return@TextButton
                        }
                        onApply(cleanFrom, cleanTo)
                    } catch (e: ValidationException) {
                        errorMessage = e.message ?: "Formato de fecha inválido"
                    }
                },
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )

    when (pickingField) {
        0 -> IsoDatePickerDialog(
            initialIsoDate = fromText,
            fallbackIsoDate = fallbackIsoDate,
            onSelectDate = { picked ->
                fromText = picked
                errorMessage = null
            },
            onDismiss = { pickingField = null },
        )
        1 -> IsoDatePickerDialog(
            initialIsoDate = toText,
            fallbackIsoDate = fromText.ifBlank { fallbackIsoDate },
            onSelectDate = { picked ->
                toText = picked
                errorMessage = null
            },
            onDismiss = { pickingField = null },
        )
    }
}
