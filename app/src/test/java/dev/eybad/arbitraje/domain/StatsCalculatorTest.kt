package dev.eybad.arbitraje.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsCalculatorTest {

    private fun jornada(
        id: Long,
        fecha: String,
        estado: Estado = Estado.ARBITRADO,
        partidos: Double? = 2.0,
        bruto: Int? = 200,
        descuentos: List<DescuentoItem> = emptyList(),
    ) = Jornada(
        id = id,
        fecha = fecha,
        estado = estado,
        partidosTotal = partidos,
        rolesDetalle = null,
        bruto = bruto,
        certeza = Certeza.CONFIRMADO,
        nota = null,
        createdAt = "2026-05-01T00:00:00Z",
        updatedAt = "2026-05-01T00:00:00Z",
        descuentos = descuentos,
    )

    @Test
    fun netoConPartidosDoesNotInflatePromedioPorPartidoWhenPartidosIsNull() {
        val j1 = jornada(
            id = 1,
            fecha = "2026-05-01",
            partidos = 2.0,
            bruto = 200,
            descuentos = listOf(DescuentoItem(1, 1, 1, "Asesoría", 10)),
        )
        val j2 = jornada(
            id = 2,
            fecha = "2026-05-02",
            partidos = null,
            bruto = 500,
        )
        val j3 = jornada(
            id = 3,
            fecha = "2026-05-03",
            estado = Estado.ARBITRADO,
            partidos = 3.0,
            bruto = null,
        )
        val j4 = jornada(
            id = 4,
            fecha = "2026-05-04",
            estado = Estado.LLUVIA,
            partidos = null,
            bruto = null,
        )

        val snapshot = StatsCalculator.compute(listOf(j1, j2, j3, j4))
        val s = snapshot.resumen

        assertEquals(2, s.jornadas)
        assertEquals(2.0, s.partidos!!, 1e-9)
        assertEquals(700, s.bruto)
        assertEquals(10, s.descuentos)
        assertEquals(690, s.neto)
        assertEquals(190, s.netoConPartidos)
        assertEquals(345, s.promedioPorJornada)
        assertEquals(95, s.promedioPorPartido)
        assertEquals(2, snapshot.conteoPorEstado.size)
        assertEquals(Estado.ARBITRADO, snapshot.conteoPorEstado[0].estado)
        assertEquals(3, snapshot.conteoPorEstado[0].cantidad)
    }

    @Test
    fun emptyAndNullPartidosPreserveNullsWithoutFabricatingZeros() {
        val j1 = jornada(id = 1, fecha = "2026-05-01", partidos = null, bruto = 100)
        val s = StatsCalculator.compute(listOf(j1)).resumen

        assertEquals(1, s.jornadas)
        assertNull(s.partidos)
        assertEquals(100, s.neto)
        assertEquals(0, s.netoConPartidos)
        assertEquals(100, s.promedioPorJornada)
        assertNull(s.promedioPorPartido)

        val empty = StatsCalculator.compute(emptyList()).resumen
        assertEquals(0, empty.jornadas)
        assertNull(empty.partidos)
        assertNull(empty.promedioPorJornada)
        assertNull(empty.promedioPorPartido)
    }

    @Test
    fun discountsByConceptAndTopJornadasFollowDeterministicOrdering() {
        val j1 = jornada(
            id = 2,
            fecha = "2026-05-02",
            bruto = 300,
            descuentos = listOf(
                DescuentoItem(1, 2, 1, "Asesoría", 10),
                DescuentoItem(2, 2, 2, "Caja", 0),
                DescuentoItem(3, 2, 3, "Polera", 20),
            ),
        )
        val j2 = jornada(
            id = 1,
            fecha = "2026-05-01",
            bruto = 280,
            descuentos = listOf(DescuentoItem(4, 1, 1, "Asesoría", 10)),
        )

        val snapshot = StatsCalculator.compute(listOf(j1, j2), topLimit = 5)

        assertEquals(2, snapshot.descuentosPorConcepto.size)
        assertEquals("Asesoría", snapshot.descuentosPorConcepto[0].concepto)
        assertEquals(2, snapshot.descuentosPorConcepto[0].veces)
        assertEquals(20, snapshot.descuentosPorConcepto[0].total)
        assertEquals("Polera", snapshot.descuentosPorConcepto[1].concepto)
        assertEquals(1, snapshot.descuentosPorConcepto[1].veces)
        assertEquals(20, snapshot.descuentosPorConcepto[1].total)

        assertEquals(listOf(1L, 2L), snapshot.mejoresJornadas.map { it.id })
    }

    @Test
    fun summarizeIgnoresNullBrutoInCountAndByDayGroupsChronologically() {
        val j1 = jornada(id = 1, fecha = "2026-05-12", bruto = 200)
        val j2 = jornada(id = 2, fecha = "2026-05-05", bruto = 150)
        val jNull = jornada(id = 3, fecha = "2026-05-06", bruto = null)

        val summary = StatsCalculator.summarize(listOf(j1, j2, jNull))
        assertEquals(2, summary.jornadas)
        assertEquals(350, summary.neto)
        assertEquals(175, summary.promedioPorJornada)

        val daily = StatsCalculator.byDay(StatsCalculator.filterValidMonetary(listOf(j1, j2, jNull)))
        assertEquals(listOf("2026-05-05", "2026-05-12"), daily.map { it.periodo })
        assertEquals(listOf(150, 200), daily.map { it.neto })
    }
}
