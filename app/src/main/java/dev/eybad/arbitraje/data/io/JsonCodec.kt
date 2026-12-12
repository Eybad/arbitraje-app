package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs

object JsonCodec {
    const val MAX_JSON_BYTES: Long = 15L * 1024 * 1024

    fun encode(jornadas: List<Jornada>): String {
        val jornadasArray = JSONArray()
        val descuentosArray = JSONArray()

        for (j in jornadas) {
            val jObj = JSONObject().apply {
                put("id", j.id)
                put("fecha", j.fecha)
                put("estado", j.estado.name)
                put("partidos_total", j.partidosTotal ?: JSONObject.NULL)
                put("roles_detalle", j.rolesDetalle ?: JSONObject.NULL)
                put("bruto", j.bruto ?: JSONObject.NULL)
                put("total_descuentos", j.totalDescuentos)
                put("neto", j.neto ?: JSONObject.NULL)
                put("certeza", j.certeza.name)
                put("nota", j.nota ?: JSONObject.NULL)
            }
            jornadasArray.put(jObj)

            for (d in j.descuentos) {
                val dObj = JSONObject().apply {
                    put("jornada_id", j.id)
                    put("fecha", j.fecha)
                    put("concepto", d.conceptoNombre)
                    put("monto", d.monto)
                    put("nota", d.nota ?: JSONObject.NULL)
                }
                descuentosArray.put(dObj)
            }
        }

        val root = JSONObject().apply {
            put("jornadas", jornadasArray)
            put("descuentos", descuentosArray)
        }
        return root.toString(2)
    }

    fun decode(input: InputStream, maxBytes: Long = MAX_JSON_BYTES): ParsedImportBundle {
        val rawBytes = readBounded(input, maxBytes)
        val text = String(rawBytes, StandardCharsets.UTF_8)

        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw IllegalArgumentException("El archivo no es un JSON válido: ${e.message}", e)
        }

        val jornadasArray = root.optJSONArray("jornadas")
            ?: throw IllegalArgumentException("El archivo JSON no contiene el arreglo 'jornadas'")

        val warnings = mutableListOf<ImportWarning>()
        val parsedJornadas = mutableListOf<MutableParsedJornada>()
        val jornadasBySourceId = HashMap<Long, MutableParsedJornada>()

        for (i in 0 until jornadasArray.length()) {
            val rowRef = "jornadas[${i + 1}]"
            val item = jornadasArray.optJSONObject(i)
            if (item == null) {
                warnings.add(ImportWarning(rowRef, "Elemento de jornada inválido (se esperaba un objeto)"))
                continue
            }

            val fechaRaw = optNullableString(item, "fecha")
            if (fechaRaw.isNullOrBlank()) {
                warnings.add(ImportWarning(rowRef, "Falta la fecha"))
                continue
            }
            val fecha = try {
                Validation.validateIsoDate(fechaRaw).toString()
            } catch (e: ValidationException) {
                warnings.add(ImportWarning(rowRef, e.message ?: "Fecha inválida: $fechaRaw"))
                continue
            }

            val estadoRaw = optNullableString(item, "estado")
            val estado = Estado.fromStorage(estadoRaw)
            if (estado == null) {
                warnings.add(ImportWarning(rowRef, "Estado inválido: ${estadoRaw ?: "(vacío)"}"))
                continue
            }

            val sourceId = parseOptionalLong(item, "id")
            if (item.has("id") && !item.isNull("id") && sourceId == null) {
                warnings.add(ImportWarning(rowRef, "ID de jornada inválido, se ignorará para enlazar descuentos"))
            }

            val partidosResult = parseOptionalPartidos(item, "partidos_total")
            if (partidosResult.error != null) {
                warnings.add(ImportWarning(rowRef, partidosResult.error))
                continue
            }

            val brutoResult = parseOptionalMonto(item, "bruto", "Bruto")
            if (brutoResult.error != null) {
                warnings.add(ImportWarning(rowRef, brutoResult.error))
                continue
            }
            if (estado != Estado.ARBITRADO && brutoResult.value != null) {
                warnings.add(ImportWarning(rowRef, "Solo las jornadas ARBITRADO admiten monto bruto"))
                continue
            }

            val certezaRaw = optNullableString(item, "certeza")
            val certeza = if (certezaRaw.isNullOrBlank()) {
                Certeza.CONFIRMADO
            } else {
                Certeza.fromStorage(certezaRaw) ?: run {
                    warnings.add(ImportWarning(rowRef, "Certeza inválida '$certezaRaw'; se usará CONFIRMADO"))
                    Certeza.CONFIRMADO
                }
            }

            val entry = MutableParsedJornada(
                sourceId = sourceId,
                fecha = fecha,
                estado = estado,
                partidosTotal = partidosResult.value,
                rolesDetalle = optNullableString(item, "roles_detalle")?.trim()?.takeIf { it.isNotEmpty() },
                bruto = brutoResult.value,
                certeza = certeza,
                nota = optNullableString(item, "nota")?.trim()?.takeIf { it.isNotEmpty() },
            )
            parsedJornadas.add(entry)
            if (sourceId != null && !jornadasBySourceId.containsKey(sourceId)) {
                jornadasBySourceId[sourceId] = entry
            }
        }

        val descuentosArray = root.optJSONArray("descuentos")
        if (descuentosArray != null) {
            for (i in 0 until descuentosArray.length()) {
                val rowRef = "descuentos[${i + 1}]"
                val item = descuentosArray.optJSONObject(i)
                if (item == null) {
                    warnings.add(ImportWarning(rowRef, "Elemento de descuento inválido (se esperaba un objeto)"))
                    continue
                }

                val jornadaId = parseOptionalLong(item, "jornada_id")
                if (jornadaId == null) {
                    warnings.add(ImportWarning(rowRef, "Descuento sin jornada_id válido"))
                    continue
                }
                val target = jornadasBySourceId[jornadaId]
                if (target == null) {
                    warnings.add(ImportWarning(rowRef, "Descuento referencia jornada_id=$jornadaId inexistente"))
                    continue
                }
                if (target.estado != Estado.ARBITRADO) {
                    warnings.add(
                        ImportWarning(
                            rowRef,
                            "Descuento omitido porque la jornada $jornadaId no es ARBITRADO (${target.estado.name})",
                        ),
                    )
                    continue
                }

                val concepto = optNullableString(item, "concepto")?.trim().orEmpty()
                if (concepto.isEmpty()) {
                    warnings.add(ImportWarning(rowRef, "Descuento sin concepto"))
                    continue
                }

                val montoResult = parseRequiredMonto(item, "monto", "Monto")
                if (montoResult.error != null || montoResult.value == null) {
                    warnings.add(ImportWarning(rowRef, montoResult.error ?: "Monto inválido"))
                    continue
                }

                val conceptKey = concepto.lowercase(Locale.ROOT)
                if (!target.seenConceptos.add(conceptKey)) {
                    warnings.add(
                        ImportWarning(
                            rowRef,
                            "Concepto duplicado '$concepto' para jornada_id=$jornadaId; se omite el duplicado",
                        ),
                    )
                    continue
                }

                val nota = optNullableString(item, "nota")?.trim()?.takeIf { it.isNotEmpty() }
                target.descuentos.add(
                    ImportedDescuento(
                        concepto = concepto,
                        monto = montoResult.value,
                        nota = nota,
                    ),
                )
            }
        }

        return ParsedImportBundle(
            jornadas = parsedJornadas.map { it.toImmutable() },
            warnings = warnings,
        )
    }

    private fun readBounded(input: InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "El archivo JSON supera el límite máximo permitido ($maxBytes bytes)",
                )
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun optNullableString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.opt(key) ?: return null
        return raw.toString()
    }

    private fun parseOptionalLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return when (val raw = obj.opt(key)) {
            is Number -> {
                val d = raw.toDouble()
                if (!d.isFinite()) return null
                val l = d.toLong()
                if (abs(d - l.toDouble()) < 1e-9) l else null
            }
            is String -> raw.trim().toLongOrNull()
            else -> null
        }
    }

    private fun parseOptionalPartidos(obj: JSONObject, key: String): ParseResult<Double?> {
        if (!obj.has(key) || obj.isNull(key)) return ParseResult(null, null)
        val parsed = when (val raw = obj.opt(key)) {
            is Boolean -> return ParseResult(null, "Partidos inválidos: $raw")
            is Number -> raw.toDouble()
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) return ParseResult(null, null)
                trimmed.replace(',', '.').toDoubleOrNull()
                    ?: return ParseResult(null, "Partidos inválidos: $raw")
            }
            else -> return ParseResult(null, "Partidos inválidos")
        }
        return try {
            ParseResult(Validation.validatePartidos(parsed), null)
        } catch (e: ValidationException) {
            ParseResult(null, e.message ?: "Partidos fuera de rango")
        }
    }

    private fun parseOptionalMonto(obj: JSONObject, key: String, label: String): ParseResult<Int?> {
        if (!obj.has(key) || obj.isNull(key)) return ParseResult(null, null)
        return parseMontoValue(obj.opt(key), allowNull = true, label = label)
    }

    private fun parseRequiredMonto(obj: JSONObject, key: String, label: String): ParseResult<Int?> {
        if (!obj.has(key) || obj.isNull(key)) {
            return ParseResult(null, "$label es obligatorio")
        }
        return parseMontoValue(obj.opt(key), allowNull = false, label = label)
    }

    private fun parseMontoValue(raw: Any?, allowNull: Boolean, label: String): ParseResult<Int?> {
        val intVal: Int? = when (raw) {
            null -> null
            is Boolean -> return ParseResult(null, "$label inválido: $raw")
            is Int -> raw
            is Long -> {
                if (raw < Int.MIN_VALUE || raw > Int.MAX_VALUE) {
                    return ParseResult(null, "$label fuera de rango")
                }
                raw.toInt()
            }
            is Number -> {
                val d = raw.toDouble()
                if (!d.isFinite()) return ParseResult(null, "$label inválido")
                val rounded = d.toLong()
                if (abs(d - rounded.toDouble()) > 1e-9) {
                    return ParseResult(null, "$label debe ser un número entero (sin centavos): $raw")
                }
                if (rounded < Int.MIN_VALUE || rounded > Int.MAX_VALUE) {
                    return ParseResult(null, "$label fuera de rango")
                }
                rounded.toInt()
            }
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    null
                } else {
                    val asInt = trimmed.toIntOrNull()
                    if (asInt != null) {
                        asInt
                    } else {
                        val asDouble = trimmed.replace(',', '.').toDoubleOrNull()
                            ?: return ParseResult(null, "$label debe ser un número entero: $raw")
                        if (!asDouble.isFinite()) return ParseResult(null, "$label inválido: $raw")
                        val rounded = asDouble.toLong()
                        if (abs(asDouble - rounded.toDouble()) > 1e-9) {
                            return ParseResult(null, "$label debe ser un número entero (sin centavos): $raw")
                        }
                        rounded.toInt()
                    }
                }
            }
            else -> return ParseResult(null, "$label inválido")
        }

        return try {
            ParseResult(Validation.validateMonto(intVal, allowNull = allowNull, fieldLabel = label), null)
        } catch (e: ValidationException) {
            ParseResult(null, e.message ?: "$label fuera de rango")
        }
    }

    private data class ParseResult<T>(
        val value: T,
        val error: String?,
    )

    private class MutableParsedJornada(
        val sourceId: Long?,
        val fecha: String,
        val estado: Estado,
        val partidosTotal: Double?,
        val rolesDetalle: String?,
        val bruto: Int?,
        val certeza: Certeza,
        val nota: String?,
    ) {
        val seenConceptos = HashSet<String>()
        val descuentos = mutableListOf<ImportedDescuento>()

        fun toImmutable(): ImportedJornada = ImportedJornada(
            sourceId = sourceId,
            fecha = fecha,
            estado = estado,
            partidosTotal = partidosTotal,
            rolesDetalle = rolesDetalle,
            bruto = bruto,
            certeza = certeza,
            nota = nota,
            descuentos = descuentos.toList(),
        )
    }
}
