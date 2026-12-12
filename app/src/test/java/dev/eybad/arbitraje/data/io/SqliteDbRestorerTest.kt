package dev.eybad.arbitraje.data.io

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import dev.eybad.arbitraje.data.db.ArbitrajeDatabaseHelper
import dev.eybad.arbitraje.data.db.ArbitrajeRepository
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.data.db.UnsupportedSchemaException
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.JornadaDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SqliteDbRestorerTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun preparesValidV2FixtureAndAppliesRestoreWithBackup() {
        val dbName = "test_restore_target_${UUID.randomUUID()}.db"
        val helper = ArbitrajeDatabaseHelper(context, dbName)
        val repo = ArbitrajeRepository(helper)
        val backupManager = BackupManager(context, helper)
        val restorer = SqliteDbRestorer(context, dbName)

        try {
            repo.createJornada(
                JornadaDraft(
                    fecha = "2026-01-01",
                    estado = Estado.DESCANSO,
                    nota = "Original",
                ),
            )
            assertEquals(1, repo.countAllJornadas())

            val v2Stream = requireNotNull(
                javaClass.classLoader?.getResourceAsStream("fixtures/cli_sample_v2.db"),
            ) { "Missing fixtures/cli_sample_v2.db" }

            val preview = v2Stream.use { restorer.prepareRestore(it) }
            assertEquals(2, preview.schemaVersionFound)
            assertFalse(preview.migratedFromV1)
            assertTrue(preview.jornadasCount >= 1)
            assertTrue(preview.conceptosCount >= 16)

            val backupFile = restorer.applyRestore(preview, backupManager) { repo.close() }
            assertTrue(backupFile.isFile)
            assertTrue(backupFile.length() > 0L)

            val reopenedHelper = ArbitrajeDatabaseHelper(context, dbName)
            try {
                val reopenedRepo = ArbitrajeRepository(reopenedHelper)
                assertEquals(preview.jornadasCount, reopenedRepo.countAllJornadas())
            } finally {
                reopenedHelper.close()
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun migratesV1FixtureDuringPrepareRestore() {
        val restorer = SqliteDbRestorer(context, "unused_${UUID.randomUUID()}.db")
        val v1Stream = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("fixtures/cli_sample_v1.db"),
        ) { "Missing fixtures/cli_sample_v1.db" }

        val preview = v1Stream.use { restorer.prepareRestore(it) }
        try {
            assertEquals(1, preview.schemaVersionFound)
            assertTrue(preview.migratedFromV1)
            assertTrue(preview.jornadasCount >= 1)
            assertTrue(preview.tempFile.isFile)
        } finally {
            preview.tempFile.delete()
        }
    }

    @Test
    fun rejectsNonSqliteBytes() {
        val restorer = SqliteDbRestorer(context, "unused_${UUID.randomUUID()}.db")
        val garbage = "not a sqlite database file".toByteArray(StandardCharsets.UTF_8)

        assertThrows(IllegalArgumentException::class.java) {
            restorer.prepareRestore(ByteArrayInputStream(garbage))
        }
    }

    @Test
    fun rejectsUnsupportedSchemaVersion3() {
        val restorer = SqliteDbRestorer(context, "unused_${UUID.randomUUID()}.db")
        val tmpSource = File(context.cacheDir, "v3_source_${UUID.randomUUID()}.db")
        try {
            val db = SQLiteDatabase.openOrCreateDatabase(tmpSource, null)
            try {
                db.execSQL("CREATE TABLE schema_version (version INTEGER NOT NULL)")
                db.execSQL("INSERT INTO schema_version (version) VALUES (3)")
            } finally {
                db.close()
            }

            assertThrows(UnsupportedSchemaException::class.java) {
                FileInputStream(tmpSource).use { restorer.prepareRestore(it) }
            }
        } finally {
            tmpSource.delete()
        }
    }
}
