package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.DescuentoItem
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class JsonCodecTest {

    @Test
    fun roundTripEncodesAndDecodesExpectedSchema() {
        val sample = listOf(
            Jornada(
                id = 1L,
                fecha = "2026-05-01",
                estado = Estado.ARBITRADO,
                partidosTotal = 2.5,
                rolesDetalle = "2c+1a",
                bruto = 250,
                certeza = Certeza.CONFIRMADO,
                nota = "Liga Municipal",
                createdAt = "2026-05-01T12:00:00Z",
                updatedAt = "2026-05-01T12:00:00Z",
                descuentos = listOf(
                    DescuentoItem(id = 10L, jornadaId = 1L, conceptoId = 1L, conceptoNombre = "Asesoría", monto = 10, nota = null),
                    DescuentoItem(id = 11L, jornadaId = 1L, conceptoId = 2L, conceptoNombre = "Caja", monto = 15, nota = "cuota"),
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
                nota = "Suspendido",
                createdAt = "2026-05-02T12:00:00Z",
                updatedAt = "2026-05-02T12:00:00Z",
                descuentos = emptyList(),
            ),
        )

        val encoded = JsonCodec.encode(sample)
        val root = JSONObject(encoded)
        val j0 = root.getJSONArray("jornadas").getJSONObject(0)
        assertEquals(1L, j0.getLong("id"))
        assertEquals("2026-05-01", j0.getString("fecha"))
        assertEquals("ARBITRADO", j0.getString("estado"))
        assertEquals(2.5, j0.getDouble("partidos_total"), 1e-9)
        assertEquals(250, j0.getInt("bruto"))
        assertEquals(25, j0.getInt("total_descuentos"))
        assertEquals(225, j0.getInt("neto"))

        val decoded = JsonCodec.decode(ByteArrayInputStream(encoded.toByteArray(StandardCharsets.UTF_8)))
        assertTrue(decoded.warnings.isEmpty())
        assertEquals(2, decoded.jornadas.size)

        val first = decoded.jornadas[0]
        assertEquals("2026-05-01", first.fecha)
        assertEquals(Estado.ARBITRADO, first.estado)
        assertEquals(2.5, first.partidosTotal!!, 1e-9)
        assertEquals("2c+1a", first.rolesDetalle)
        assertEquals(250, first.bruto)
        assertEquals(2, first.descuentos.size)
        assertEquals("Asesoría", first.descuentos[0].concepto)
        assertEquals(10, first.descuentos[0].monto)
        assertEquals("Caja", first.descuentos[1].concepto)
        assertEquals("cuota", first.descuentos[1].nota)

        val second = decoded.jornadas[1]
        assertEquals(Estado.LLUVIA, second.estado)
        assertNull(second.bruto)
        assertTrue(second.descuentos.isEmpty())
    }

    @Test
    fun decodesCliSampleJsonFixture() {
        val stream = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("fixtures/cli_sample.json"),
        ) { "Missing fixture fixtures/cli_sample.json" }

        val bundle = stream.use { JsonCodec.decode(it) }
        assertTrue(bundle.warnings.isEmpty())
        assertEquals(3, bundle.jornadas.size)

        val j1 = bundle.jornadas[0]
        assertEquals(1L, j1.sourceId)
        assertEquals("2026-05-01", j1.fecha)
        assertEquals(250, j1.bruto)
        assertEquals(2, j1.descuentos.size)

        val j2 = bundle.jornadas[1]
        assertEquals(2L, j2.sourceId)
        assertEquals(Certeza.PROBABLE, j2.certeza)
        assertEquals(1, j2.descuentos.size)
        assertEquals("Asesoría", j2.descuentos[0].concepto)

        val j3 = bundle.jornadas[2]
        assertEquals(Estado.LLUVIA, j3.estado)
        assertEquals("Suspendido 100%_test", j3.nota)
        assertTrue(j3.descuentos.isEmpty())
    }

    @Test
    fun collectsWarningsForInvalidRowsWithoutCrashing() {
        val raw = """
            {
              "jornadas": [
                {"id": 1, "fecha": "2026-05-01", "estado": "ARBITRADO", "bruto": 120},
                {"id": 2, "fecha": "2026-02-30", "estado": "ARBITRADO", "bruto": 100},
                {"id": 3, "fecha": "2026-05-03", "estado": "LLUVIA", "bruto": 50},
                {"id": 4, "fecha": "2026-05-04", "estado": "LLUVIA"}
              ],
              "descuentos": [
                {"jornada_id": 1, "concepto": "Asesoría", "monto": 10},
                {"jornada_id": 999, "concepto": "Caja", "monto": 5},
                {"jornada_id": 4, "concepto": "Caja", "monto": 5}
              ]
            }
        """.trimIndent()

        val bundle = JsonCodec.decode(ByteArrayInputStream(raw.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(2, bundle.jornadas.size)
        assertEquals(1, bundle.jornadas[0].descuentos.size)
        assertEquals(4, bundle.warnings.size)
    }

    @Test
    fun rejectsInputExceedingMaxBytes() {
        val payload = "{\"jornadas\":[],\"descuentos\":[]}".toByteArray(StandardCharsets.UTF_8)
        assertThrows(IllegalArgumentException::class.java) {
            JsonCodec.decode(ByteArrayInputStream(payload), maxBytes = 10L)
        }
    }
}
