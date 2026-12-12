package dev.eybad.arbitraje.data.io

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.eybad.arbitraje.data.db.ArbitrajeDatabaseHelper
import dev.eybad.arbitraje.data.db.ArbitrajeRepository
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.JornadaDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ImportCoordinatorTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun previewAndMergeDeduplicatesAndCreatesMissingConceptos() {
        val dbName = "test_coord_merge_${UUID.randomUUID()}.db"
        val helper = ArbitrajeDatabaseHelper(context, dbName)
        val repo = ArbitrajeRepository(helper)
        val backupManager = BackupManager(context, helper)
        val restorer = SqliteDbRestorer(context, dbName)
        val coordinator = ImportCoordinator(repo, backupManager, restorer, onDatabaseReplaced = {})

        try {
            repo.createJornada(
                JornadaDraft(
                    fecha = "2026-05-01",
                    estado = Estado.ARBITRADO,
                    partidosTotal = 2.0,
                    bruto = 200,
                    nota = "Liga Municipal",
                ),
            )

            val json = """
                {
                  "jornadas": [
                    {
                      "id": 1,
                      "fecha": "2026-05-01",
                      "estado": "ARBITRADO",
                      "partidos_total": 2.0,
                      "bruto": 200,
                      "nota": "  liga municipal  "
                    },
                    {
                      "id": 2,
                      "fecha": "2026-05-02",
                      "estado": "ARBITRADO",
                      "partidos_total": 1.0,
                      "bruto": 120,
                      "nota": "Nueva jornada"
                    }
                  ],
                  "descuentos": [
                    {"jornada_id": 2, "concepto": "Asesoría", "monto": 10},
                    {"jornada_id": 2, "concepto": "ConceptoNuevo", "monto": 25, "nota": "extra"}
                  ]
                }
            """.trimIndent()

            val preview = coordinator.previewJson(
                "import.json",
                ByteArrayInputStream(json.toByteArray(StandardCharsets.UTF_8)),
            )
            assertEquals(2, preview.validJornadas)
            assertEquals(2, preview.validDescuentos)
            assertEquals(1, preview.duplicateCount)
            assertEquals(listOf("ConceptoNuevo"), preview.newConceptos)
            assertTrue(preview.warnings.isEmpty())

            val result = coordinator.applyBundle(preview, ImportMode.MERGE)
            assertEquals(1, result.insertedJornadas)
            assertEquals(1, result.skippedDuplicates)
            assertEquals(1, result.createdConceptos)
            assertTrue(result.backupFile.isFile)

            assertEquals(2, repo.countAllJornadas())
            val conceptos = repo.listConceptos(onlyActive = false)
            val created = conceptos.firstOrNull { it.nombre == "ConceptoNuevo" }
            assertTrue(created != null)
            assertEquals(0, created!!.defaultMonto)
            assertTrue(created.activo)
        } finally {
            helper.close()
        }
    }

    @Test
    fun replaceClearsExistingJornadasAtomicallyAndCreatesBackup() {
        val dbName = "test_coord_replace_${UUID.randomUUID()}.db"
        val helper = ArbitrajeDatabaseHelper(context, dbName)
        val repo = ArbitrajeRepository(helper)
        val backupManager = BackupManager(context, helper)
        val restorer = SqliteDbRestorer(context, dbName)
        val coordinator = ImportCoordinator(repo, backupManager, restorer, onDatabaseReplaced = {})

        try {
            repo.createJornada(
                JornadaDraft(
                    fecha = "2026-04-01",
                    estado = Estado.DESCANSO,
                    nota = "Preexistente",
                ),
            )
            assertEquals(1, repo.countAllJornadas())

            val json = """
                {
                  "jornadas": [
                    {
                      "id": 10,
                      "fecha": "2026-05-10",
                      "estado": "ARBITRADO",
                      "partidos_total": 3.0,
                      "bruto": 300,
                      "nota": "Reemplazo"
                    }
                  ],
                  "descuentos": [
                    {"jornada_id": 10, "concepto": "Asesoría", "monto": 10}
                  ]
                }
            """.trimIndent()

            val preview = coordinator.previewJson(
                "replace.json",
                ByteArrayInputStream(json.toByteArray(StandardCharsets.UTF_8)),
            )
            val result = coordinator.applyBundle(preview, ImportMode.REPLACE)
            assertEquals(1, result.insertedJornadas)
            assertEquals(0, result.skippedDuplicates)
            assertEquals(0, result.createdConceptos)
            assertTrue(result.backupFile.isFile)

            val all = repo.listJornadas(ascending = true)
            assertEquals(1, all.size)
            assertEquals("2026-05-10", all[0].fecha)
            assertEquals(1, all[0].descuentos.size)
            assertEquals(10, all[0].descuentos[0].monto)
        } finally {
            helper.close()
        }
    }
}
