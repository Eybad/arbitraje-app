package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs

object XlsxImporter {
    const val MAX_COMPRESSED_BYTES: Long = 10L * 1024 * 1024
    const val MAX_ENTRY_UNCOMPRESSED_BYTES: Long = 10L * 1024 * 1024
    const val MAX_TOTAL_UNCOMPRESSED_BYTES: Long = 25L * 1024 * 1024

    private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val EXCEL_SERIAL_MIN = 20_000.0
    private const val EXCEL_SERIAL_MAX = 80_000.0
    private val EXCEL_EPOCH: LocalDate = LocalDate.of(1899, 12, 30)

    private val SLASH_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter
        .ofPattern("dd/MM/uuuu", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)

    private val DASH_DMY_FORMATTER: DateTimeFormatter = DateTimeFormatter
        .ofPattern("dd-MM-uuuu", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)

    fun parse(input: InputStream): ParsedImportBundle {
        val compressed = readBounded(
            input = input,
            maxBytes = MAX_COMPRESSED_BYTES,
            errorMessage = "El archivo XLSX supera el límite máximo permitido (10 MB comprimido)",
        )
        val entries = unzipEntries(compressed)

        val workbookBytes = entries["xl/workbook.xml"]
            ?: throw IllegalArgumentException("El archivo XLSX no contiene xl/workbook.xml")
        val relsBytes = entries["xl/_rels/workbook.xml.rels"]
            ?: throw IllegalArgumentException("El archivo XLSX no contiene xl/_rels/workbook.xml.rels")

        val sheetTargets = resolveSheetTargets(workbookBytes, relsBytes)
        val jornadasPath = sheetTargets["jornadas"]
            ?: throw IllegalArgumentException("El archivo XLSX no contiene la hoja 'Jornadas'")
        val jornadasXml = entries[jornadasPath]
            ?: throw IllegalArgumentException("No se encontró el XML de la hoja 'Jornadas' ($jornadasPath)")

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(it) }
            ?: emptyList()

        val warnings = mutableListOf<ImportWarning>()
        val jornadasRows = parseWorksheetRows(jornadasXml, sharedStrings)
        if (jornadasRows.isEmpty()) {
            throw IllegalArgumentException("La hoja 'Jornadas' está vacía")
        }

        val headerRow = jornadasRows.first().second
        val headerMap = buildHeaderMap(headerRow)
        val fechaCol = headerMap["fecha"]
        val estadoCol = headerMap["estado"]
        if (fechaCol == null || estadoCol == null) {
            throw IllegalArgumentException(
                "La hoja 'Jornadas' debe contener las columnas 'fecha' y 'estado' en la fila 1",
            )
        }

        val idCol = headerMap["id"]
        val partidosCol = headerMap["partidos_total"]
        val rolesCol = headerMap["roles_detalle"]
        val brutoCol = headerMap["bruto"]
        val certezaCol = headerMap["certeza"]
        val notaCol = headerMap["nota"]

        val parsedJornadas = mutableListOf<MutableImportedJornada>()
        val jornadasBySourceId = HashMap<Long, MutableImportedJornada>()

        for ((rowNum, cells) in jornadasRows.drop(1)) {
            if (cells.values.all { it.isBlank() }) continue
            val rowRef = "Jornadas fila $rowNum"

            val fechaRaw = cells[fechaCol]?.trim().orEmpty()
            val fecha = decodeDate(fechaRaw)
            if (fecha == null) {
                warnings.add(ImportWarning(rowRef, "Fecha inválida: '$fechaRaw'"))
                continue
            }

            val estadoRaw = cells[estadoCol]?.trim().orEmpty()
            val estado = Estado.fromStorage(estadoRaw)
            if (estado == null) {
                warnings.add(ImportWarning(rowRef, "Estado inválido: '$estadoRaw'"))
                continue
            }

            val idRaw = idCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }
            val sourceId = if (idRaw == null) {
                null
            } else {
                parseLongCell(idRaw) ?: run {
                    warnings.add(ImportWarning(rowRef, "ID inválido '$idRaw'; se ignorará para enlazar descuentos"))
                    null
                }
            }

            val partidosRaw = partidosCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }
            val partidos = if (partidosRaw == null) {
                null
            } else {
                try {
                    Validation.parsePartidos(partidosRaw)
                } catch (e: ValidationException) {
                    warnings.add(ImportWarning(rowRef, e.message ?: "Partidos inválidos: '$partidosRaw'"))
                    continue
                }
            }

            val brutoRaw = brutoCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }
            val brutoResult = parseMontoCell(brutoRaw, allowNull = true, label = "Bruto")
            if (brutoResult.error != null) {
                warnings.add(ImportWarning(rowRef, brutoResult.error))
                continue
            }
            if (estado != Estado.ARBITRADO && brutoResult.value != null) {
                warnings.add(ImportWarning(rowRef, "Solo las jornadas ARBITRADO admiten monto bruto"))
                continue
            }

            val certezaRaw = certezaCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }
            val certeza = if (certezaRaw == null) {
                Certeza.CONFIRMADO
            } else {
                Certeza.fromStorage(certezaRaw) ?: run {
                    warnings.add(ImportWarning(rowRef, "Certeza inválida '$certezaRaw'; se usará CONFIRMADO"))
                    Certeza.CONFIRMADO
                }
            }

            val rolesDetalle = rolesCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }
            val nota = notaCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }

            val item = MutableImportedJornada(
                sourceId = sourceId,
                fecha = fecha,
                estado = estado,
                partidosTotal = partidos,
                rolesDetalle = rolesDetalle,
                bruto = brutoResult.value,
                certeza = certeza,
                nota = nota,
            )
            parsedJornadas.add(item)
            if (sourceId != null && !jornadasBySourceId.containsKey(sourceId)) {
                jornadasBySourceId[sourceId] = item
            }
        }

        val descuentosPath = sheetTargets["descuentos"]
        val descuentosXml = descuentosPath?.let { entries[it] }
        if (descuentosXml != null) {
            parseDescuentosSheet(
                descuentosXml = descuentosXml,
                sharedStrings = sharedStrings,
                jornadasBySourceId = jornadasBySourceId,
                warnings = warnings,
            )
        }

        return ParsedImportBundle(
            jornadas = parsedJornadas.map { it.toImmutable() },
            warnings = warnings,
        )
    }

    private fun parseDescuentosSheet(
        descuentosXml: ByteArray,
        sharedStrings: List<String>,
        jornadasBySourceId: Map<Long, MutableImportedJornada>,
        warnings: MutableList<ImportWarning>,
    ) {
        val rows = parseWorksheetRows(descuentosXml, sharedStrings)
        if (rows.isEmpty()) return

        val headerMap = buildHeaderMap(rows.first().second)
        val jornadaIdCol = headerMap["jornada_id"]
        val conceptoCol = headerMap["concepto"]
        val montoCol = headerMap["monto"]
        val notaCol = headerMap["nota"]

        if (jornadaIdCol == null || conceptoCol == null || montoCol == null) {
            warnings.add(
                ImportWarning(
                    "Descuentos fila 1",
                    "La hoja 'Descuentos' requiere las columnas 'jornada_id', 'concepto' y 'monto'",
                ),
            )
            return
        }

        for ((rowNum, cells) in rows.drop(1)) {
            if (cells.values.all { it.isBlank() }) continue
            val rowRef = "Descuentos fila $rowNum"

            val jornadaIdRaw = cells[jornadaIdCol]?.trim().orEmpty()
            val jornadaId = parseLongCell(jornadaIdRaw)
            if (jornadaId == null) {
                warnings.add(ImportWarning(rowRef, "jornada_id inválido: '$jornadaIdRaw'"))
                continue
            }

            val target = jornadasBySourceId[jornadaId]
            if (target == null) {
                warnings.add(ImportWarning(rowRef, "jornada_id=$jornadaId no existe en la hoja 'Jornadas'"))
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

            val concepto = cells[conceptoCol]?.trim().orEmpty()
            if (concepto.isEmpty()) {
                warnings.add(ImportWarning(rowRef, "Descuento sin concepto"))
                continue
            }

            val montoRaw = cells[montoCol]?.trim()?.takeIf { it.isNotEmpty() }
            val montoResult = parseMontoCell(montoRaw, allowNull = false, label = "Monto")
            if (montoResult.error != null || montoResult.value == null) {
                warnings.add(ImportWarning(rowRef, montoResult.error ?: "Monto inválido"))
                continue
            }

            val conceptKey = concepto.lowercase(Locale.ROOT)
            if (!target.seenConceptos.add(conceptKey)) {
                warnings.add(
                    ImportWarning(
                        rowRef,
                        "Concepto duplicado '$concepto' para jornada_id=$jornadaId; se omite",
                    ),
                )
                continue
            }

            val nota = notaCol?.let { cells[it]?.trim() }?.takeIf { it.isNotEmpty() }
            target.descuentos.add(
                ImportedDescuento(
                    concepto = concepto,
                    monto = montoResult.value,
                    nota = nota,
                ),
            )
        }
    }

    private fun unzipEntries(compressed: ByteArray): Map<String, ByteArray> {
        val entries = HashMap<String, ByteArray>()
        var totalUncompressed = 0L
        val buffer = ByteArray(16 * 1024)

        ZipInputStream(ByteArrayInputStream(compressed)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val normalizedName = normalizeZipPath(entry.name)
                val out = ByteArrayOutputStream()
                var entryBytes = 0L
                while (true) {
                    val read = zis.read(buffer)
                    if (read <= 0) break
                    entryBytes += read
                    totalUncompressed += read
                    if (entryBytes > MAX_ENTRY_UNCOMPRESSED_BYTES) {
                        throw IllegalArgumentException(
                            "Entrada ZIP '$normalizedName' supera el límite de 10 MB descomprimidos",
                        )
                    }
                    if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        throw IllegalArgumentException(
                            "El archivo XLSX supera el límite total de 25 MB descomprimidos",
                        )
                    }
                    out.write(buffer, 0, read)
                }
                zis.closeEntry()
                entries[normalizedName] = out.toByteArray()
            }
        }
        return entries
    }

    private fun normalizeZipPath(raw: String): String {
        val cleaned = raw.replace('\\', '/').trimStart('/')
        val segments = cleaned.split('/')
        if (segments.any { it == ".." }) {
            throw IllegalArgumentException("Ruta ZIP insegura en XLSX: $raw")
        }
        return cleaned
    }

    private fun resolveSheetTargets(
        workbookXml: ByteArray,
        relsXml: ByteArray,
    ): Map<String, String> {
        val relTargets = HashMap<String, String>()
        val relParser = newXmlParser(relsXml)
        while (relParser.eventType != XmlPullParser.END_DOCUMENT) {
            if (relParser.eventType == XmlPullParser.START_TAG && relParser.name == "Relationship") {
                val id = relParser.getAttributeValue(null, "Id")
                val target = relParser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    relTargets[id] = resolveRelativeToXl(target)
                }
            }
            relParser.next()
        }

        val sheets = HashMap<String, String>()
        val wbParser = newXmlParser(workbookXml)
        while (wbParser.eventType != XmlPullParser.END_DOCUMENT) {
            if (wbParser.eventType == XmlPullParser.START_TAG && wbParser.name == "sheet") {
                val name = wbParser.getAttributeValue(null, "name")?.trim()?.lowercase(Locale.ROOT)
                val relId = wbParser.getAttributeValue(REL_NS, "id")
                    ?: wbParser.getAttributeValue(null, "r:id")
                    ?: wbParser.getAttributeValue(null, "id")
                val target = relId?.let { relTargets[it] }
                if (!name.isNullOrEmpty() && target != null) {
                    sheets[name] = target
                }
            }
            wbParser.next()
        }
        return sheets
    }

    private fun resolveRelativeToXl(target: String): String {
        val normalized = target.replace('\\', '/')
        val combined = if (normalized.startsWith("/")) {
            normalized.trimStart('/')
        } else {
            "xl/$normalized"
        }
        val stack = ArrayDeque<String>()
        for (part in combined.split('/')) {
            when {
                part.isEmpty() || part == "." -> continue
                part == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = newXmlParser(xmlBytes)
        var inSi = false
        val current = StringBuilder()

        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            current.setLength(0)
                        }
                        "t" -> if (inSi) {
                            current.append(parser.nextText())
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si" && inSi) {
                        result.add(current.toString())
                        inSi = false
                    }
                }
            }
            parser.next()
        }
        return result
    }

    private fun parseWorksheetRows(
        xmlBytes: ByteArray,
        sharedStrings: List<String>,
    ): List<Pair<Int, Map<Int, String>>> {
        val rows = mutableListOf<Pair<Int, Map<Int, String>>>()
        val parser = newXmlParser(xmlBytes)

        var currentRowNum = 0
        var currentCells: MutableMap<Int, String>? = null
        var nextSequentialCol = 0

        var inCell = false
        var currentColIdx = 0
        var currentCellType: String? = null
        var cellValue = StringBuilder()

        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            val rAttr = parser.getAttributeValue(null, "r")?.toIntOrNull()
                            currentRowNum = rAttr ?: (currentRowNum + 1)
                            currentCells = LinkedHashMap()
                            nextSequentialCol = 0
                        }
                        "c" -> {
                            inCell = true
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIdx = parseColumnIndex(ref) ?: nextSequentialCol
                            nextSequentialCol = currentColIdx + 1
                            currentCellType = parser.getAttributeValue(null, "t")
                            cellValue.setLength(0)
                        }
                        "v" -> if (inCell) {
                            cellValue.append(parser.nextText())
                        }
                        "t" -> if (inCell && currentCellType == "inlineStr") {
                            cellValue.append(parser.nextText())
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "c" -> {
                            if (inCell && currentCells != null) {
                                val raw = cellValue.toString()
                                val decoded = when (currentCellType) {
                                    "s" -> raw.trim().toIntOrNull()?.let { idx ->
                                        sharedStrings.getOrNull(idx)
                                    }.orEmpty()
                                    else -> raw
                                }
                                if (decoded.isNotEmpty()) {
                                    currentCells[currentColIdx] = decoded
                                }
                            }
                            inCell = false
                        }
                        "row" -> {
                            currentCells?.let { rows.add(currentRowNum to it) }
                            currentCells = null
                        }
                    }
                }
            }
            parser.next()
        }
        return rows
    }

    private fun parseColumnIndex(cellRef: String?): Int? {
        if (cellRef.isNullOrBlank()) return null
        var col = 0
        var foundLetter = false
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                foundLetter = true
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                foundLetter = true
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return if (foundLetter) col - 1 else null
    }

    private fun buildHeaderMap(headerRow: Map<Int, String>): Map<String, Int> {
        val map = HashMap<String, Int>()
        for ((colIdx, value) in headerRow) {
            val normalized = value.trim().lowercase(Locale.ROOT)
            if (normalized.isNotEmpty() && !map.containsKey(normalized)) {
                map[normalized] = colIdx
            }
        }
        return map
    }

    private fun decodeDate(raw: String): String? {
        if (raw.isEmpty()) return null
        try {
            return Validation.validateIsoDate(raw).toString()
        } catch (_: ValidationException) {
            // Try alternative date formats below.
        }
        try {
            return LocalDate.parse(raw, SLASH_DATE_FORMATTER).toString()
        } catch (_: DateTimeParseException) {
            // Try next format.
        }
        try {
            return LocalDate.parse(raw, DASH_DMY_FORMATTER).toString()
        } catch (_: DateTimeParseException) {
            // Try Excel serial date.
        }
        val serial = raw.replace(',', '.').toDoubleOrNull()
        if (serial != null && serial.isFinite() && serial in EXCEL_SERIAL_MIN..EXCEL_SERIAL_MAX) {
            return EXCEL_EPOCH.plusDays(serial.toLong()).toString()
        }
        return null
    }

    private fun parseLongCell(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { return it }
        val d = trimmed.replace(',', '.').toDoubleOrNull() ?: return null
        if (!d.isFinite()) return null
        val l = d.toLong()
        return if (abs(d - l.toDouble()) < 1e-9) l else null
    }

    private fun parseMontoCell(
        raw: String?,
        allowNull: Boolean,
        label: String,
    ): MontoParseResult {
        if (raw.isNullOrBlank()) {
            return if (allowNull) {
                MontoParseResult(null, null)
            } else {
                MontoParseResult(null, "$label es obligatorio")
            }
        }
        val asInt = raw.toIntOrNull()
        val parsed = if (asInt != null) {
            asInt
        } else {
            val asDouble = raw.replace(',', '.').toDoubleOrNull()
                ?: return MontoParseResult(null, "$label debe ser un número entero: '$raw'")
            if (!asDouble.isFinite()) {
                return MontoParseResult(null, "$label inválido: '$raw'")
            }
            val rounded = asDouble.toLong()
            if (abs(asDouble - rounded.toDouble()) > 1e-9) {
                return MontoParseResult(null, "$label debe ser un número entero (sin centavos): '$raw'")
            }
            if (rounded < Int.MIN_VALUE || rounded > Int.MAX_VALUE) {
                return MontoParseResult(null, "$label fuera de rango: '$raw'")
            }
            rounded.toInt()
        }
        return try {
            MontoParseResult(
                Validation.validateMonto(parsed, allowNull = allowNull, fieldLabel = label),
                null,
            )
        } catch (e: ValidationException) {
            MontoParseResult(null, e.message ?: "$label fuera de rango")
        }
    }

    private fun readBounded(
        input: InputStream,
        maxBytes: Long,
        errorMessage: String,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(errorMessage)
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun newXmlParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        factory.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        return factory.newPullParser().apply {
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
    }

    private data class MontoParseResult(
        val value: Int?,
        val error: String?,
    )

    private class MutableImportedJornada(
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
