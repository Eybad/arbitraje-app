package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.DescuentoItem
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.StatsCalculator
import dev.eybad.arbitraje.domain.ValidationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class MarkdownAndHtmlTest {

    private fun sampleJornadas(): List<Jornada> = listOf(
        Jornada(
            id = 1L,
            fecha = "2026-05-01",
            estado = Estado.ARBITRADO,
            partidosTotal = 2.0,
            rolesDetalle = null,
            bruto = 200,
            certeza = Certeza.CONFIRMADO,
            nota = "Liga | [Final] <script>alert(\"xss\")</script>\nLinea 2",
            createdAt = "2026-05-01T12:00:00Z",
            updatedAt = "2026-05-01T12:00:00Z",
            descuentos = listOf(
                DescuentoItem(id = 1L, jornadaId = 1L, conceptoId = 1L, conceptoNombre = "Asesoría", monto = 10),
            ),
        ),
    )

    @Test
    fun htmlEscapesXssIncludesCspAndPrintStyles() {
        val jornadas = sampleJornadas()
        val stats = StatsCalculator.compute(jornadas)
        val filter = JornadaFilter(fechaDesde = "2026-05-01", fechaHasta = "2026-05-31")

        val html = HtmlReportRenderer.render(jornadas, stats, filter, currencySymbol = "USD")

        assertTrue(html.contains("<meta http-equiv=\"Content-Security-Policy\" content=\"${HtmlReportRenderer.CSP_POLICY}\">"))
        assertTrue(html.contains("@media print"))
        assertTrue(html.contains("200 USD"))
        assertTrue(html.contains("190 USD"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt;"))
        assertTrue(html.contains("Período: 2026-05-01 a 2026-05-31"))
    }

    @Test
    fun markdownEscapesPipesBracketsHtmlAndNewlines() {
        val jornadas = sampleJornadas()
        val stats = StatsCalculator.compute(jornadas)
        val md = MarkdownExporter.render(jornadas, stats, JornadaFilter(), currencySymbol = "Bs")

        assertTrue(md.contains("# Reporte de Arbitraje"))
        assertTrue(md.contains("_Historial completo_"))
        assertTrue(md.contains("## Resumen"))
        assertTrue(md.contains("## Por mes"))
        assertTrue(md.contains("## Descuentos por concepto"))
        assertTrue(md.contains("## Jornadas"))
        assertTrue(md.contains("Liga \\| \\[Final\\] &lt;script&gt;alert(\"xss\")&lt;/script&gt; Linea 2"))
    }

    @Test
    fun exportNamingBuildsPrefixPeriodLabelsSubtitlesAndWritesAtomically() {
        assertEquals("mi_reporte", ExportNaming.buildBaseName("mi reporte", "2026"))
        assertEquals("arbitraje_2026-05", ExportNaming.buildBaseName(null, "2026-05"))
        assertEquals("arbitraje", ExportNaming.buildBaseName(null, null))
        assertThrows(ValidationException::class.java) {
            ExportNaming.buildBaseName("../evil", null)
        }

        assertEquals("2026", ExportNaming.suggestPeriodLabel(JornadaFilter("2026-01-01", "2026-12-31")))
        assertEquals("2026-05", ExportNaming.suggestPeriodLabel(JornadaFilter("2026-05-01", "2026-05-31")))
        assertEquals("2026-05-01", ExportNaming.suggestPeriodLabel(JornadaFilter("2026-05-01", "2026-05-01")))
        assertEquals("2026-05-01_a_2026-05-15", ExportNaming.suggestPeriodLabel(JornadaFilter("2026-05-01", "2026-05-15")))
        assertEquals("desde_2026-05-01", ExportNaming.suggestPeriodLabel(JornadaFilter(fechaDesde = "2026-05-01")))
        assertEquals("hasta_2026-05-31", ExportNaming.suggestPeriodLabel(JornadaFilter(fechaHasta = "2026-05-31")))
        assertNull(ExportNaming.suggestPeriodLabel(JornadaFilter()))

        assertEquals("Historial completo", ExportNaming.buildSubtitle(JornadaFilter()))
        assertEquals(
            "Período: 2026-05-01 a 2026-05-31 · Estado: ARBITRADO · Nota: Liga",
            ExportNaming.buildSubtitle(
                JornadaFilter(
                    fechaDesde = "2026-05-01",
                    fechaHasta = "2026-05-31",
                    estado = Estado.ARBITRADO,
                    textoNota = "Liga",
                ),
            ),
        )

        val tmpDir = Files.createTempDirectory("arbitraje_atomic_test").toFile()
        try {
            val dest = File(tmpDir, "report.txt")
            ExportNaming.writeAtomically(dest) { out ->
                out.write("contenido-ok".toByteArray(StandardCharsets.UTF_8))
            }
            assertEquals("contenido-ok", dest.readText(StandardCharsets.UTF_8))
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
