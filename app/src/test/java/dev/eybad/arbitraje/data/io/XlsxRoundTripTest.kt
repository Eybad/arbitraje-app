package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.DescuentoItem
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.StatsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class XlsxRoundTripTest {

    @Test
    fun exportsFiveSheetsAndRoundTripsInlineStrXlsx() {
        val jornadas = listOf(
            Jornada(
                id = 1L,
                fecha = "2026-05-01",
                estado = Estado.ARBITRADO,
                partidosTotal = 2.5,
                rolesDetalle = "2c+1a",
                bruto = 250,
                certeza = Certeza.CONFIRMADO,
                nota = "Liga <A & B>\u0007",
                createdAt = "2026-05-01T10:00:00Z",
                updatedAt = "2026-05-01T10:00:00Z",
                descuentos = listOf(
                    DescuentoItem(id = 1L, jornadaId = 1L, conceptoId = 1L, conceptoNombre = "Asesoría", monto = 10, nota = "normal"),
                    DescuentoItem(id = 2L, jornadaId = 1L, conceptoId = 2L, conceptoNombre = "Caja", monto = 15, nota = null),
                ),
            ),
            Jornada(
                id = 2L,
                fecha = "2026-05-02",
                estado = Estado.LLUVIA,
                partidosTotal = null,
                rolesDetalle = null,
                bruto = null,
                certeza = Certeza.PROBABLE,
                nota = "Cancelado",
                createdAt = "2026-05-02T10:00:00Z",
                updatedAt = "2026-05-02T10:00:00Z",
                descuentos = emptyList(),
            ),
        )
        val stats = StatsCalculator.compute(jornadas)

        val out = ByteArrayOutputStream()
        XlsxExporter.export(jornadas, stats, "USD", out)
        val xlsxBytes = out.toByteArray()

        val zipEntries = readAllZipEntries(xlsxBytes)
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet3.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet4.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet5.xml"))
        assertTrue(zipEntries.containsKey("xl/styles.xml"))

        val workbookXml = String(zipEntries.getValue("xl/workbook.xml"), StandardCharsets.UTF_8)
        assertTrue(workbookXml.contains("name=\"Jornadas\""))
        assertTrue(workbookXml.contains("name=\"Descuentos\""))
        assertTrue(workbookXml.contains("name=\"Resumen\""))
        assertTrue(workbookXml.contains("name=\"Por mes\""))
        assertTrue(workbookXml.contains("name=\"Por concepto\""))

        val sheet1Xml = String(zipEntries.getValue("xl/worksheets/sheet1.xml"), StandardCharsets.UTF_8)
        assertTrue(sheet1Xml.contains("s=\"1\""))
        assertTrue(sheet1Xml.contains("<cols>"))
        assertTrue(sheet1Xml.contains("t=\"inlineStr\""))
        assertTrue(sheet1Xml.contains("Liga &lt;A &amp; B&gt;"))

        val sheet3Xml = String(zipEntries.getValue("xl/worksheets/sheet3.xml"), StandardCharsets.UTF_8)
        assertTrue(sheet3Xml.contains("Total Bruto (USD)"))

        val reimported = XlsxImporter.parse(ByteArrayInputStream(xlsxBytes))
        assertTrue(reimported.warnings.isEmpty())
        assertEquals(2, reimported.jornadas.size)

        val j1 = reimported.jornadas[0]
        assertEquals("2026-05-01", j1.fecha)
        assertEquals(Estado.ARBITRADO, j1.estado)
        assertEquals(2.5, j1.partidosTotal!!, 1e-9)
        assertEquals(250, j1.bruto)
        assertEquals("Liga <A & B>", j1.nota)
        assertEquals(2, j1.descuentos.size)
        assertEquals("Asesoría", j1.descuentos[0].concepto)
        assertEquals(10, j1.descuentos[0].monto)
        assertEquals("normal", j1.descuentos[0].nota)
    }

    @Test
    fun importsSharedStringsAndExcelSerialDates() {
        val syntheticXlsx = buildSyntheticSharedStringsXlsx()
        val bundle = XlsxImporter.parse(ByteArrayInputStream(syntheticXlsx))

        assertEquals(2, bundle.jornadas.size)
        assertEquals(1, bundle.warnings.size)
        assertTrue(bundle.warnings[0].message.contains("centavos"))

        val first = bundle.jornadas[0]
        assertEquals("2026-05-01", first.fecha)
        assertEquals(Estado.ARBITRADO, first.estado)
        assertEquals(150, first.bruto)
        assertEquals(2.0, first.partidosTotal!!, 1e-9)
        assertEquals(1, first.descuentos.size)
        assertEquals("Asesoría", first.descuentos[0].concepto)
        assertEquals(10, first.descuentos[0].monto)

        val second = bundle.jornadas[1]
        assertEquals("2026-05-15", second.fecha)
        assertEquals(Estado.LLUVIA, second.estado)
    }

    @Test
    fun rejectsZipBombEntryOverUncompressedLimit() {
        val bombOut = ByteArrayOutputStream()
        ZipOutputStream(bombOut).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val zeros = ByteArray(64 * 1024) { 'a'.code.toByte() }
            val chunks = ((XlsxImporter.MAX_ENTRY_UNCOMPRESSED_BYTES / zeros.size) + 2).toInt()
            repeat(chunks) { zip.write(zeros) }
            zip.closeEntry()
        }

        assertThrows(IllegalArgumentException::class.java) {
            XlsxImporter.parse(ByteArrayInputStream(bombOut.toByteArray()))
        }
    }

    private fun readAllZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val result = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                result[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        return result
    }

    private fun buildSyntheticSharedStringsXlsx(): ByteArray {
        val workbook = """
            <?xml version="1.0" encoding="UTF-8"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name="Jornadas" sheetId="1" r:id="rId1"/>
                <sheet name="Descuentos" sheetId="2" r:id="rId2"/>
              </sheets>
            </workbook>
        """.trimIndent()

        val rels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
            </Relationships>
        """.trimIndent()

        val sharedStrings = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="12" uniqueCount="12">
              <si><t>id</t></si>
              <si><t>fecha</t></si>
              <si><t>estado</t></si>
              <si><t>partidos_total</t></si>
              <si><t>bruto</t></si>
              <si><t>ARBITRADO</t></si>
              <si><t>LLUVIA</t></si>
              <si><t>15/05/2026</t></si>
              <si><t>jornada_id</t></si>
              <si><t>concepto</t></si>
              <si><t>monto</t></si>
              <si><t>Asesoría</t></si>
            </sst>
        """.trimIndent()

        // Serial 46143 -> 2026-05-01; row 4 has invalid cents 150.5
        val sheet1 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="B1" t="s"><v>1</v></c>
                  <c r="C1" t="s"><v>2</v></c>
                  <c r="D1" t="s"><v>3</v></c>
                  <c r="E1" t="s"><v>4</v></c>
                </row>
                <row r="2">
                  <c r="A2"><v>1</v></c>
                  <c r="B2"><v>46143</v></c>
                  <c r="C2" t="s"><v>5</v></c>
                  <c r="D2"><v>2</v></c>
                  <c r="E2"><v>150.0</v></c>
                </row>
                <row r="3">
                  <c r="A3"><v>2</v></c>
                  <c r="B3" t="s"><v>7</v></c>
                  <c r="C3" t="s"><v>6</v></c>
                </row>
                <row r="4">
                  <c r="A4"><v>3</v></c>
                  <c r="B4"><v>46144</v></c>
                  <c r="C4" t="s"><v>5</v></c>
                  <c r="E4"><v>150.5</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val sheet2 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>8</v></c>
                  <c r="B1" t="s"><v>9</v></c>
                  <c r="C1" t="s"><v>10</v></c>
                </row>
                <row r="2">
                  <c r="A2"><v>1</v></c>
                  <c r="B2" t="s"><v>11</v></c>
                  <c r="C2"><v>10.0</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            listOf(
                "xl/workbook.xml" to workbook,
                "xl/_rels/workbook.xml.rels" to rels,
                "xl/sharedStrings.xml" to sharedStrings,
                "xl/worksheets/sheet1.xml" to sheet1,
                "xl/worksheets/sheet2.xml" to sheet2,
            ).forEach { (name, xml) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(xml.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
