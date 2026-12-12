package dev.eybad.arbitraje.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import dev.eybad.arbitraje.domain.ConceptosSeed
import dev.eybad.arbitraje.domain.Estado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 36])
class SchemaV2ContractTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun opensCliSampleV2FixtureWithoutAlteringTablesOrData() {
        val dbName = "test_cli_v2_${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val stream = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("fixtures/cli_sample_v2.db"),
        ) { "Missing test fixture fixtures/cli_sample_v2.db" }
        stream.use { input ->
            dbFile.outputStream().use { output -> input.copyTo(output) }
        }

        val helper = ArbitrajeDatabaseHelper(context, dbName)
        try {
            val repo = ArbitrajeRepository(helper)
            val jornadas = repo.listJornadas(ascending = true)
            assertTrue("Expected at least one jornada in cli_sample_v2.db", jornadas.isNotEmpty())
            val first = jornadas.first()
            assertEquals("2026-05-01", first.fecha)
            assertEquals(Estado.ARBITRADO, first.estado)
            assertEquals(250, first.bruto)
            assertEquals(2.5, first.partidosTotal!!, 1e-6)
            assertEquals("Liga Municipal", first.nota)

            val db = helper.readableDatabase
            db.rawQuery("SELECT version FROM schema_version LIMIT 1", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
            db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='import_issues'",
                null,
            ).use { c ->
                assertTrue("import_issues table must remain intact", c.moveToFirst())
            }
            assertEquals(ConceptosSeed.items.size, repo.listConceptos().size)
        } finally {
            helper.close()
            deleteDbFiles(dbFile)
        }
    }

    @Test
    fun preservesImportIssuesAndDescuentosOnExistingV2Database() {
        val dbName = "test_v2_full_${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { raw ->
            SchemaV2.initialize(raw)
            raw.execSQL(
                """
                INSERT INTO jornadas (id, fecha, estado, partidos_total, bruto, certeza, nota, created_at, updated_at)
                VALUES
                    (1, '2026-05-01', 'ARBITRADO', 2.0, 200, 'CONFIRMADO', 'Jornada 1', '2026-05-01T12:00:00Z', '2026-05-01T12:00:00Z'),
                    (2, '2026-05-02', 'LLUVIA', NULL, NULL, 'CONFIRMADO', 'Lluvia fuerte', '2026-05-02T12:00:00Z', '2026-05-02T12:00:00Z'),
                    (3, '2026-05-03', 'ARBITRADO', 3.0, 300, 'PROBABLE', 'Jornada 3', '2026-05-03T12:00:00Z', '2026-05-03T12:00:00Z')
                """.trimIndent(),
            )
            raw.execSQL(
                "INSERT INTO descuentos (jornada_id, concepto_id, monto, nota) VALUES (1, 1, 10, 'Normal')",
            )
            raw.execSQL(
                """
                INSERT INTO import_issues (linea, problema, sugerencia, payload, resuelto, created_at)
                VALUES ('linea cruda', 'formato raro', 'revisar', '{}', 0, '2026-05-01T12:00:00Z')
                """.trimIndent(),
            )
        }

        val helper = ArbitrajeDatabaseHelper(context, dbName)
        try {
            val repo = ArbitrajeRepository(helper)
            val jornadas = repo.listJornadas(ascending = true)
            assertEquals(3, jornadas.size)
            assertEquals(1, jornadas[0].descuentos.size)
            assertEquals(10, jornadas[0].descuentos[0].monto)
            assertEquals(190, jornadas[0].neto)

            helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM import_issues", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        } finally {
            helper.close()
            deleteDbFiles(dbFile)
        }
    }

    @Test
    fun doesNotReseedWhenUserRenamesExistingConcept() {
        val dbName = "test_no_reseed_${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)

        val helper1 = ArbitrajeDatabaseHelper(context, dbName)
        try {
            val repo = ArbitrajeRepository(helper1)
            val asesoria = repo.listConceptos().first { it.nombre == "Asesoría" }
            repo.updateConcepto(
                id = asesoria.id,
                nombre = "Asesoría Liga",
                defaultMonto = 15,
                activo = true,
                aliases = asesoria.aliases,
            )
        } finally {
            helper1.close()
        }

        val helper2 = ArbitrajeDatabaseHelper(context, dbName)
        try {
            val conceptos = ArbitrajeRepository(helper2).listConceptos()
            assertEquals(ConceptosSeed.items.size, conceptos.size)
            assertTrue(conceptos.any { it.nombre == "Asesoría Liga" })
            assertFalse(conceptos.any { it.nombre == "Asesoría" })
        } finally {
            helper2.close()
            deleteDbFiles(dbFile)
        }
    }

    @Test
    fun rejectsUnsupportedSchemaVersion3() {
        val dbName = "test_v3_${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { raw ->
            raw.execSQL("CREATE TABLE schema_version (version INTEGER NOT NULL)")
            raw.execSQL("INSERT INTO schema_version (version) VALUES (3)")
        }

        val helper = ArbitrajeDatabaseHelper(context, dbName)
        try {
            helper.writableDatabase
            fail("Expected UnsupportedSchemaException for schema_version = 3")
        } catch (ex: UnsupportedSchemaException) {
            assertTrue(ex.message.orEmpty().contains("3"))
        } finally {
            helper.close()
            deleteDbFiles(dbFile)
        }
    }

    @Test
    fun migratesV1ToV2FoldingTorneosPreservingDescuentosAndForeignKeys() {
        val dbName = "test_v1_migrate_${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val fixtureStream = javaClass.classLoader?.getResourceAsStream("fixtures/cli_sample_v1.db")
        if (fixtureStream != null) {
            fixtureStream.use { input ->
                dbFile.outputStream().use { output -> input.copyTo(output) }
            }
        } else {
            createSyntheticV1Database(dbFile)
        }

        val helper = ArbitrajeDatabaseHelper(context, dbName)
        try {
            val db = helper.writableDatabase
            db.rawQuery("SELECT version FROM schema_version LIMIT 1", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
            db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='torneos'",
                null,
            ).use { c ->
                assertFalse("torneos table must be dropped after v1→v2 migration", c.moveToFirst())
            }
            val jornadaColumns = mutableSetOf<String>()
            db.rawQuery("PRAGMA table_info(jornadas)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    jornadaColumns.add(c.getString(nameIdx))
                }
            }
            assertFalse("torneo_id column must be removed", "torneo_id" in jornadaColumns)

            db.rawQuery("PRAGMA foreign_key_check", null).use { c ->
                assertFalse("PRAGMA foreign_key_check must be empty", c.moveToFirst())
            }

            val repo = ArbitrajeRepository(helper)
            val jornadas = repo.listJornadas(ascending = true)
            val riberena = jornadas.firstOrNull { it.nota == "[Torneo: Ribereña] ; Cancha norte" }
            assertNotNull("Expected folded torneo note '[Torneo: Ribereña] ; Cancha norte'", riberena)
            assertTrue("Expected descuentos preserved after migration", riberena!!.descuentos.isNotEmpty())
        } finally {
            helper.close()
            deleteDbFiles(dbFile)
        }
    }

    private fun createSyntheticV1Database(dbFile: File) {
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("CREATE TABLE schema_version (version INTEGER NOT NULL)")
            db.execSQL("INSERT INTO schema_version (version) VALUES (1)")
            db.execSQL(
                """
                CREATE TABLE torneos (
                    id     INTEGER PRIMARY KEY,
                    nombre TEXT NOT NULL UNIQUE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE conceptos_descuento (
                    id            INTEGER PRIMARY KEY,
                    nombre        TEXT NOT NULL UNIQUE,
                    activo        INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0, 1)),
                    default_monto INTEGER NOT NULL DEFAULT 0 CHECK (default_monto >= 0),
                    orden         INTEGER,
                    aliases       TEXT
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE jornadas (
                    id             INTEGER PRIMARY KEY,
                    fecha          TEXT NOT NULL,
                    estado         TEXT NOT NULL CHECK (estado IN (
                        'ARBITRADO', 'NO_DESIGNADO', 'NO_HUBO', 'LLUVIA', 'ELECCIONES',
                        'VIAJE', 'DESCANSO', 'RECHAZADO', 'SIN_DATOS', 'OTRO', 'FERIADO')),
                    partidos_total REAL CHECK (partidos_total IS NULL OR partidos_total >= 0),
                    roles_detalle  TEXT,
                    bruto          INTEGER CHECK (bruto IS NULL OR bruto >= 0),
                    torneo_id      INTEGER REFERENCES torneos(id),
                    certeza        TEXT NOT NULL DEFAULT 'CONFIRMADO'
                                    CHECK (certeza IN ('CONFIRMADO', 'PROBABLE', 'DUDOSO')),
                    nota           TEXT,
                    created_at     TEXT NOT NULL,
                    updated_at     TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE descuentos (
                    id          INTEGER PRIMARY KEY,
                    jornada_id  INTEGER NOT NULL REFERENCES jornadas(id) ON DELETE CASCADE,
                    concepto_id INTEGER NOT NULL REFERENCES conceptos_descuento(id),
                    monto       INTEGER NOT NULL CHECK (monto >= 0),
                    nota        TEXT,
                    UNIQUE (jornada_id, concepto_id)
                )
                """.trimIndent(),
            )

            SchemaV2.seedConceptos(db)
            db.execSQL("INSERT INTO torneos (id, nombre) VALUES (1, 'Ribereña')")
            db.execSQL(
                """
                INSERT INTO jornadas (id, fecha, estado, partidos_total, bruto, torneo_id, certeza, nota, created_at, updated_at)
                VALUES
                    (1, '2026-04-10', 'ARBITRADO', 2.0, 200, 1, 'CONFIRMADO', 'Cancha norte', '2026-04-10T10:00:00Z', '2026-04-10T10:00:00Z'),
                    (2, '2026-04-11', 'ARBITRADO', 1.0, 100, 1, 'CONFIRMADO', NULL, '2026-04-11T10:00:00Z', '2026-04-11T10:00:00Z'),
                    (3, '2026-04-12', 'ARBITRADO', 1.0, 120, 1, 'CONFIRMADO', '[Torneo: Manual] ; Existente', '2026-04-12T10:00:00Z', '2026-04-12T10:00:00Z')
                """.trimIndent(),
            )
            db.execSQL(
                "INSERT INTO descuentos (jornada_id, concepto_id, monto, nota) VALUES (1, 1, 10, 'Asesoría')",
            )
        }
    }

    private fun deleteDbFiles(dbFile: File) {
        dbFile.delete()
        File("${dbFile.path}-wal").delete()
        File("${dbFile.path}-shm").delete()
        File("${dbFile.path}-journal").delete()
    }
}
