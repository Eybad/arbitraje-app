package dev.eybad.arbitraje.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import kotlin.math.abs

class ValidationException(message: String) : IllegalArgumentException(message)

object Validation {
    const val MAX_MONTO_BS = 100_000
    const val MAX_PARTIDOS_JORNADA = 30.0

    private val ISO_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter
        .ofPattern("uuuu-MM-dd", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)

    private val PREFIX_INVALID_CHARS = Regex("[^A-Za-z0-9._-]+")
    private val PREFIX_EDGE_TRIM = setOf('.', '_', '-')

    fun validateIsoDate(raw: String): LocalDate {
        val trimmed = raw.trim()
        if (trimmed.length != 10) {
            throw ValidationException("Fecha inválida (esperado AAAA-MM-DD): $raw")
        }
        return try {
            LocalDate.parse(trimmed, ISO_DATE_FORMATTER)
        } catch (_: DateTimeParseException) {
            throw ValidationException("Fecha inválida (esperado AAAA-MM-DD): $raw")
        }
    }

    fun parsePartidos(raw: String?): Double? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val normalized = trimmed.replace(',', '.')
        val parsed = normalized.toDoubleOrNull()
            ?: throw ValidationException("Partidos inválidos: $raw")
        return validatePartidos(parsed)
    }

    fun validatePartidos(value: Double?): Double? {
        if (value == null) return null
        if (!value.isFinite()) {
            throw ValidationException("La cantidad de partidos debe ser un número finito")
        }
        if (value < 0.0 || value > MAX_PARTIDOS_JORNADA) {
            throw ValidationException("Partidos fuera de rango (0 a ${MAX_PARTIDOS_JORNADA.toInt()})")
        }
        return value
    }

    fun parseMonto(raw: String?, allowNull: Boolean = true, fieldLabel: String = "Monto"): Int? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            if (allowNull) return null
            throw ValidationException("$fieldLabel es obligatorio")
        }
        val parsed = trimmed.toIntOrNull()
            ?: throw ValidationException("$fieldLabel debe ser un número entero: $raw")
        return validateMonto(parsed, allowNull = allowNull, fieldLabel = fieldLabel)
    }

    fun validateMonto(value: Int?, allowNull: Boolean = true, fieldLabel: String = "Monto"): Int? {
        if (value == null) {
            if (allowNull) return null
            throw ValidationException("$fieldLabel es obligatorio")
        }
        if (value < 0 || value > MAX_MONTO_BS) {
            throw ValidationException("$fieldLabel fuera de rango (0 a $MAX_MONTO_BS)")
        }
        return value
    }

    fun validateJornadaDraft(draft: JornadaDraft): JornadaDraft {
        val date = validateIsoDate(draft.fecha)
        val partidos = validatePartidos(draft.partidosTotal)
        val rolesDetalle = draft.rolesDetalle?.trim()?.takeIf { it.isNotEmpty() }
        val nota = draft.nota?.trim()?.takeIf { it.isNotEmpty() }

        val bruto = validateMonto(draft.bruto, allowNull = true, fieldLabel = "Bruto")
        if (draft.estado != Estado.ARBITRADO) {
            if (bruto != null) {
                throw ValidationException("Solo las jornadas arbitradas admiten monto bruto")
            }
            if (draft.descuentos.isNotEmpty()) {
                throw ValidationException("Solo las jornadas arbitradas admiten descuentos")
            }
        }

        val seenConceptos = HashSet<Long>(draft.descuentos.size)
        val cleanDescuentos = draft.descuentos.map { d ->
            if (d.conceptoId <= 0L) {
                throw ValidationException("Concepto de descuento inválido")
            }
            if (!seenConceptos.add(d.conceptoId)) {
                throw ValidationException("No se puede repetir el mismo concepto en una jornada")
            }
            val cleanMonto = validateMonto(d.monto, allowNull = false, fieldLabel = "Descuento")!!
            DescuentoDraft(
                conceptoId = d.conceptoId,
                monto = cleanMonto,
                nota = d.nota?.trim()?.takeIf { it.isNotEmpty() },
            )
        }

        return JornadaDraft(
            fecha = date.format(ISO_DATE_FORMATTER),
            estado = draft.estado,
            partidosTotal = partidos,
            rolesDetalle = rolesDetalle,
            bruto = bruto,
            certeza = draft.certeza,
            nota = nota,
            descuentos = cleanDescuentos,
        )
    }

    fun sanitizeFilePrefix(raw: String): String {
        if (raw.contains('/') || raw.contains('\\') || raw.contains("..")) {
            throw ValidationException("Prefijo de archivo inválido")
        }
        val replaced = PREFIX_INVALID_CHARS.replace(raw.trim(), "_")
        val trimmed = replaced.trim { it in PREFIX_EDGE_TRIM }
        if (trimmed.isEmpty()) {
            throw ValidationException("El prefijo de archivo no puede quedar vacío")
        }
        return trimmed
    }

    fun escapeSqlLike(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch == '\\' || ch == '%' || ch == '_') {
                sb.append('\\')
            }
            sb.append(ch)
        }
        return sb.toString()
    }

    fun formatPartidos(value: Double?): String {
        if (value == null) return "-"
        val rounded = value.toLong()
        return if (abs(value - rounded.toDouble()) < 1e-9) {
            rounded.toString()
        } else {
            String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }
}
