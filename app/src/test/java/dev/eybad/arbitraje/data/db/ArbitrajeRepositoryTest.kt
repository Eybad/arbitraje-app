package dev.eybad.arbitraje.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.DescuentoDraft
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.JornadaDraft
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.ValidationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 36])
class ArbitrajeRepositoryTest {

    private lateinit var dbFile: File
    private lateinit var helper: ArbitrajeDatabaseHelper
    private lateinit var repository: ArbitrajeRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_repo_${UUID.randomUUID()}.db"
        dbFile = context.getDatabasePath(dbName)
        helper = ArbitrajeDatabaseHelper(context, dbName)
        repository = ArbitrajeRepository(helper)
    }

    @After
    fun tearDown() {
        repository.close()
        dbFile.delete()
        File("${dbFile.path}-wal").delete()
        File("${dbFile.path}-shm").delete()
    }

    @Test
    fun crudAndDoubleJornadaSameDate() {
        val conceptos = repository.listConceptos(onlyActive = true)
        val asesoria = conceptos.first { it.nombre == "Asesoría" }
        val caja = conceptos.first { it.nombre == "Caja" }

        val id1 = repository.createJornada(
            JornadaDraft(
                fecha = "2026-05-10",
                estado = Estado.ARBITRADO,
                partidosTotal = 2.0,
                rolesDetalle = "2c",
                bruto = 200,
                certeza = Certeza.CONFIRMADO,
                nota = "Mañana",
                descuentos = listOf(
                    DescuentoDraft(asesoria.id, 10, "Normal"),
                    DescuentoDraft(caja.id, 5, null),
                ),
            ),
        )
        val id2 = repository.createJornada(
            JornadaDraft(
                fecha = "2026-05-10",
                estado = Estado.ARBITRADO,
                partidosTotal = 1.5,
                bruto = 150,
                nota = "Tarde",
                descuentos = listOf(DescuentoDraft(asesoria.id, 10)),
            ),
        )

        assertEquals(2, repository.countAllJornadas())

        val descList = repository.listJornadas(ascending = false)
        assertEquals(listOf(id2, id1), descList.map { it.id })

        val ascList = repository.listJornadas(ascending = true)
        assertEquals(listOf(id1, id2), ascList.map { it.id })

        val loaded = repository.getJornadaById(id1)
        assertNotNull(loaded)
        assertEquals(15, loaded!!.totalDescuentos)
        assertEquals(185, loaded.neto)
        assertEquals(2, loaded.descuentos.size)
        assertTrue(loaded.createdAt.endsWith("Z"))

        assertTrue(repository.deleteJornada(id2))
        assertFalse(repository.deleteJornada(id2))
        assertNull(repository.getJornadaById(id2))
        assertEquals(1, repository.countAllJornadas())
    }

    @Test
    fun changingArbitradoToLluviaClearsDescuentosAtomically() {
        val asesoria = repository.listConceptos().first { it.nombre == "Asesoría" }
        val id = repository.createJornada(
            JornadaDraft(
                fecha = "2026-06-01",
                estado = Estado.ARBITRADO,
                partidosTotal = 2.0,
                bruto = 220,
                descuentos = listOf(DescuentoDraft(asesoria.id, 10)),
            ),
        )
        assertEquals(1, repository.getJornadaById(id)!!.descuentos.size)

        repository.updateJornada(
            id,
            JornadaDraft(
                fecha = "2026-06-01",
                estado = Estado.LLUVIA,
                partidosTotal = null,
                bruto = null,
                nota = "Suspendido por lluvia",
                descuentos = emptyList(),
            ),
        )

        val updated = repository.getJornadaById(id)!!
        assertEquals(Estado.LLUVIA, updated.estado)
        assertNull(updated.bruto)
        assertNull(updated.neto)
        assertTrue(updated.descuentos.isEmpty())

        helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM descuentos WHERE jornada_id = ?",
            arrayOf(id.toString()),
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
    }

    @Test
    fun rejectsNonArbitradoWithBrutoOrDescuentos() {
        val asesoria = repository.listConceptos().first { it.nombre == "Asesoría" }
        try {
            repository.createJornada(
                JornadaDraft(
                    fecha = "2026-06-02",
                    estado = Estado.LLUVIA,
                    bruto = 100,
                ),
            )
            fail("Expected ValidationException")
        } catch (_: ValidationException) {
            // Expected
        }

        try {
            repository.createJornada(
                JornadaDraft(
                    fecha = "2026-06-02",
                    estado = Estado.DESCANSO,
                    descuentos = listOf(DescuentoDraft(asesoria.id, 10)),
                ),
            )
            fail("Expected ValidationException")
        } catch (_: ValidationException) {
            // Expected
        }
    }

    @Test
    fun escapesSqlLikeWildcardsInNotaFilter() {
        repository.createJornada(
            JornadaDraft(fecha = "2026-07-01", estado = Estado.OTRO, nota = "Descuento 50% especial"),
        )
        repository.createJornada(
            JornadaDraft(fecha = "2026-07-02", estado = Estado.OTRO, nota = "Descuento 500 especial"),
        )
        repository.createJornada(
            JornadaDraft(fecha = "2026-07-03", estado = Estado.OTRO, nota = "Cancha_1"),
        )
        repository.createJornada(
            JornadaDraft(fecha = "2026-07-04", estado = Estado.OTRO, nota = "CanchaX1"),
        )
        repository.createJornada(
            JornadaDraft(fecha = "2026-07-05", estado = Estado.OTRO, nota = "Ruta A\\B"),
        )

        val percentMatches = repository.listJornadas(JornadaFilter(textoNota = "50%"))
        assertEquals(listOf("Descuento 50% especial"), percentMatches.map { it.nota })

        val underscoreMatches = repository.listJornadas(JornadaFilter(textoNota = "Cancha_1"))
        assertEquals(listOf("Cancha_1"), underscoreMatches.map { it.nota })

        val backslashMatches = repository.listJornadas(JornadaFilter(textoNota = "A\\B"))
        assertEquals(listOf("Ruta A\\B"), backslashMatches.map { it.nota })
    }

    @Test
    fun conceptoCreateUpdateAndSwapOrder() {
        val idA = repository.createConcepto("Arbitraje Extra", defaultMonto = 20, aliases = "extra")
        val existing = repository.getOrCreateConceptoByName("  arbitraje extra  ")
        assertEquals(idA, existing.id)

        val idB = repository.createConcepto("Transporte", defaultMonto = 5)
        repository.updateConcepto(
            id = idB,
            nombre = "Pasaje",
            defaultMonto = 8,
            activo = false,
            aliases = "bus",
        )

        val activeIds = repository.listConceptos(onlyActive = true).map { it.id }
        assertTrue(idA in activeIds)
        assertFalse(idB in activeIds)

        val beforeSwap = repository.listConceptos()
        val posABefore = beforeSwap.indexOfFirst { it.id == idA }
        val posBBefore = beforeSwap.indexOfFirst { it.id == idB }
        assertTrue(posABefore < posBBefore)

        repository.swapConceptoOrder(idA, idB)

        val afterSwap = repository.listConceptos()
        val posAAfter = afterSwap.indexOfFirst { it.id == idA }
        val posBAfter = afterSwap.indexOfFirst { it.id == idB }
        assertTrue(posBAfter < posAAfter)
    }
}
