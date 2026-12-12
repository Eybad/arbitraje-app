package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.StatsSnapshot
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs

object XlsxExporter {

    private val XML_CONTROL_CHARS = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

    fun export(
        jornadas: List<Jornada>,
        stats: StatsSnapshot,
        currencySymbol: String,
        output: OutputStream,
    ) {
        val jornadasMatrix = buildJornadasMatrix(jornadas)
        val descuentosMatrix = buildDescuentosMatrix(jornadas)
        val resumenMatrix = buildResumenMatrix(stats, currencySymbol)
        val porMesMatrix = buildPorMesMatrix(stats)
        val porConceptoMatrix = buildPorConceptoMatrix(stats)

        val entries = listOf(
            "[Content_Types].xml" to CONTENT_TYPES_XML,
            "_rels/.rels" to RELS_XML,
            "xl/workbook.xml" to WORKBOOK_XML,
            "xl/_rels/workbook.xml.rels" to WORKBOOK_RELS_XML,
            "xl/worksheets/sheet1.xml" to buildWorksheetXml(jornadasMatrix),
            "xl/worksheets/sheet2.xml" to buildWorksheetXml(descuentosMatrix),
            "xl/worksheets/sheet3.xml" to buildWorksheetXml(resumenMatrix),
            "xl/worksheets/sheet4.xml" to buildWorksheetXml(porMesMatrix),
            "xl/worksheets/sheet5.xml" to buildWorksheetXml(porConceptoMatrix),
            "xl/styles.xml" to STYLES_XML,
        )

        val zip = ZipOutputStream(output)
        for ((path, content) in entries) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(content.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()
    }

    private fun buildJornadasMatrix(jornadas: List<Jornada>): List<List<Any?>> {
        val rows = ArrayList<List<Any?>>(jornadas.size + 1)
        rows.add(
            listOf(
                "id",
                "fecha",
                "estado",
                "partidos_total",
                "roles_detalle",
                "bruto",
                "total_descuentos",
                "neto",
                "certeza",
                "nota",
            ),
        )
        for (j in jornadas) {
            rows.add(
                listOf(
                    j.id,
                    j.fecha,
                    j.estado.name,
                    formatPartidosCell(j.partidosTotal),
                    j.rolesDetalle ?: "",
                    j.bruto ?: "",
                    j.totalDescuentos,
                    j.neto ?: "",
                    j.certeza.name,
                    j.nota ?: "",
                ),
            )
        }
        return rows
    }

    private fun buildDescuentosMatrix(jornadas: List<Jornada>): List<List<Any?>> {
        val rows = ArrayList<List<Any?>>()
        rows.add(listOf("jornada_id", "fecha", "concepto", "monto", "nota"))
        for (j in jornadas) {
            for (d in j.descuentos) {
                rows.add(
                    listOf(
                        j.id,
                        j.fecha,
                        d.conceptoNombre,
                        d.monto,
                        d.nota ?: "",
                    ),
                )
            }
        }
        return rows
    }

    private fun buildResumenMatrix(stats: StatsSnapshot, currencySymbol: String): List<List<Any?>> {
        val r = stats.resumen
        val rows = mutableListOf<List<Any?>>(
            listOf("Métrica", "Valor"),
            listOf("Total Jornadas", r.jornadas),
            listOf("Partidos Totales", formatPartidosCell(r.partidos) ?: 0),
            listOf("Total Bruto ($currencySymbol)", r.bruto),
            listOf("Total Descuentos ($currencySymbol)", r.descuentos),
            listOf("Total Neto ($currencySymbol)", r.neto),
        )
        r.promedioPorJornada?.let {
            rows.add(listOf("Promedio por jornada ($currencySymbol)", it))
        }
        r.promedioPorPartido?.let {
            rows.add(listOf("Promedio por partido ($currencySymbol)", it))
        }
        return rows
    }

    private fun buildPorMesMatrix(stats: StatsSnapshot): List<List<Any?>> {
        val rows = ArrayList<List<Any?>>(stats.porMes.size + 1)
        rows.add(listOf("periodo", "jornadas", "partidos", "bruto", "descuentos", "neto"))
        for (m in stats.porMes) {
            rows.add(
                listOf(
                    m.periodo,
                    m.jornadas,
                    formatPartidosCell(m.partidos) ?: "",
                    m.bruto,
                    m.descuentos,
                    m.neto,
                ),
            )
        }
        return rows
    }

    private fun buildPorConceptoMatrix(stats: StatsSnapshot): List<List<Any?>> {
        val rows = ArrayList<List<Any?>>(stats.descuentosPorConcepto.size + 1)
        rows.add(listOf("concepto", "veces", "total_bs"))
        for (c in stats.descuentosPorConcepto) {
            rows.add(listOf(c.concepto, c.veces, c.total))
        }
        return rows
    }

    private fun buildWorksheetXml(matrix: List<List<Any?>>): String {
        val body = StringBuilder()
        var maxCol = 1
        val widths = HashMap<Int, Int>()

        for (rowIdx in matrix.indices) {
            val rowNum = rowIdx + 1
            val row = matrix[rowIdx]
            if (row.size > maxCol) maxCol = row.size
            val styleAttr = if (rowNum == 1) " s=\"1\"" else ""

            body.append("<row r=\"").append(rowNum).append("\">")
            for (colIdx in row.indices) {
                val value = row[colIdx]
                if (value == null || (value is String && value.isEmpty())) continue

                val colNum = colIdx + 1
                val cellRef = "${excelColumnName(colNum)}$rowNum"
                val strLen = value.toString().length
                val prev = widths[colNum] ?: 0
                if (strLen > prev) widths[colNum] = strLen

                when (value) {
                    is Int, is Long -> {
                        body.append("<c r=\"").append(cellRef).append('"').append(styleAttr)
                            .append("><v>").append(value).append("</v></c>")
                    }
                    is Double -> {
                        if (value.isFinite()) {
                            body.append("<c r=\"").append(cellRef).append('"').append(styleAttr)
                                .append("><v>").append(value).append("</v></c>")
                        }
                    }
                    else -> {
                        val escaped = sanitizeXmlText(value.toString())
                        body.append("<c r=\"").append(cellRef).append('"').append(styleAttr)
                            .append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(escaped)
                            .append("</t></is></c>")
                    }
                }
            }
            body.append("</row>")
        }

        val colsXml = if (widths.isEmpty()) {
            ""
        } else {
            buildString {
                append("<cols>")
                for (colNum in 1..maxCol) {
                    val width = ((widths[colNum] ?: 10) + 3).coerceIn(10, 45)
                    append("<col min=\"").append(colNum)
                        .append("\" max=\"").append(colNum)
                        .append("\" width=\"").append(width)
                        .append("\" customWidth=\"1\"/>")
                }
                append("</cols>")
            }
        }

        val maxRow = maxOf(1, matrix.size)
        val dim = "A1:${excelColumnName(maxCol)}$maxRow"

        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
            append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
            append("<dimension ref=\"").append(dim).append("\"/>")
            append(colsXml)
            append("<sheetData>").append(body).append("</sheetData>")
            append("</worksheet>")
        }
    }

    private fun formatPartidosCell(value: Double?): Any? {
        if (value == null || !value.isFinite()) return null
        val asLong = value.toLong()
        return if (abs(value - asLong.toDouble()) < 1e-9) asLong else value
    }

    private fun excelColumnName(oneBasedIndex: Int): String {
        var n = oneBasedIndex
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun sanitizeXmlText(raw: String): String {
        val cleaned = XML_CONTROL_CHARS.replace(raw, "")
        val sb = StringBuilder(cleaned.length + 8)
        for (ch in cleaned) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet3.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet4.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet5.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
            "</Types>"

    private const val RELS_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"

    private const val WORKBOOK_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets>" +
            "<sheet name=\"Jornadas\" sheetId=\"1\" r:id=\"rId1\"/>" +
            "<sheet name=\"Descuentos\" sheetId=\"2\" r:id=\"rId2\"/>" +
            "<sheet name=\"Resumen\" sheetId=\"3\" r:id=\"rId3\"/>" +
            "<sheet name=\"Por mes\" sheetId=\"4\" r:id=\"rId4\"/>" +
            "<sheet name=\"Por concepto\" sheetId=\"5\" r:id=\"rId5\"/>" +
            "</sheets>" +
            "</workbook>"

    private const val WORKBOOK_RELS_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>" +
            "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet3.xml\"/>" +
            "<Relationship Id=\"rId4\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet4.xml\"/>" +
            "<Relationship Id=\"rId5\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet5.xml\"/>" +
            "<Relationship Id=\"rId6\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
            "</Relationships>"

    private const val STYLES_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<fonts count=\"2\">" +
            "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
            "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
            "</fonts>" +
            "<fills count=\"3\">" +
            "<fill><patternFill patternType=\"none\"/></fill>" +
            "<fill><patternFill patternType=\"gray125\"/></fill>" +
            "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFEFF3F8\"/></patternFill></fill>" +
            "</fills>" +
            "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
            "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
            "<cellXfs count=\"2\">" +
            "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
            "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>" +
            "</cellXfs>" +
            "</styleSheet>"
}
