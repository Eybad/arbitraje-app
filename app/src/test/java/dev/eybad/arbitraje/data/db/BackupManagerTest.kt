package dev.eybad.arbitraje.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.JornadaDraft
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 36])
class BackupManagerTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var helper: ArbitrajeDatabaseHelper
    private lateinit var repository: ArbitrajeRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val dbName = "test_backup_${UUID.randomUUID()}.db"
        dbFile = context.getDatabasePath(dbName)
        helper = ArbitrajeDatabaseHelper(context, dbName)
        repository = ArbitrajeRepository(helper)
        backupManager = BackupManager(context, helper)
        backupManager.backupsDir.deleteRecursively()
        backupManager.exportCacheDir.deleteRecursively()
        backupManager.importTempDir.deleteRecursively()
    }

    @After
    fun tearDown() {
        repository.close()
        dbFile.delete()
        File("${dbFile.path}-wal").delete()
        File("${dbFile.path}-shm").delete()
        backupManager.backupsDir.deleteRecursively()
        backupManager.exportCacheDir.deleteRecursively()
        backupManager.importTempDir.deleteRecursively()
    }

    @Test
    fun backupCheckpointsWalAndProducesReadableStandaloneDatabase() {
        repository.createJornada(
            JornadaDraft(
                fecha = "2026-08-15",
                estado = Estado.ARBITRADO,
                partidosTotal = 3.0,
                bruto = 300,
                nota = "Final campeonato",
            ),
        )

        val backupFile = backupManager.createLocalBackup(maxKeep = 5)
        assertTrue(backupFile.isFile)
        assertTrue(backupFile.length() > 0L)

        SQLiteDatabase.openDatabase(backupFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("PRAGMA integrity_check", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ok", c.getString(0).lowercase())
            }
            db.rawQuery("SELECT fecha, bruto, nota FROM jornadas", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("2026-08-15", c.getString(0))
                assertEquals(300, c.getInt(1))
                assertEquals("Final campeonato", c.getString(2))
            }
        }
    }

    @Test
    fun prunesOldBackupsToMaxKeep() {
        repository.createJornada(
            JornadaDraft(fecha = "2026-08-16", estado = Estado.DESCANSO),
        )

        val created = mutableListOf<File>()
        val baseTime = System.currentTimeMillis() - 10_000L
        for (i in 1..5) {
            val file = backupManager.createLocalBackup(maxKeep = 10)
            file.setLastModified(baseTime + i * 1_000L)
            created.add(file)
        }

        val newest = backupManager.createLocalBackup(maxKeep = 3)
        newest.setLastModified(baseTime + 6_000L)

        val remaining = backupManager.listLocalBackups()
        assertEquals(3, remaining.size)
        assertEquals(newest.name, remaining.first().name)
        assertFalse(created[0].exists())
        assertFalse(created[1].exists())
        assertFalse(created[2].exists())
    }

    @Test
    fun exportDatabaseToAndCleanupOldExportCache() {
        repository.createJornada(
            JornadaDraft(fecha = "2026-08-17", estado = Estado.VIAJE, nota = "Viaje"),
        )

        val exportTarget = File(backupManager.exportCacheDir, "export_test.db")
        backupManager.exportDatabaseTo(exportTarget)
        assertTrue(exportTarget.isFile)

        val staleFile = File(backupManager.exportCacheDir, "stale_export.json")
        staleFile.writeText("{}")
        val twoDaysAgo = System.currentTimeMillis() - 48L * 60L * 60L * 1000L
        staleFile.setLastModified(twoDaysAgo)

        backupManager.importTempDir.mkdirs()
        val staleImportTmp = File(backupManager.importTempDir, "restore_stale.db")
        staleImportTmp.writeBytes(byteArrayOf(1, 2, 3))
        staleImportTmp.setLastModified(twoDaysAgo)
        val freshImportTmp = File(backupManager.importTempDir, "restore_fresh.db")
        freshImportTmp.writeBytes(byteArrayOf(4, 5, 6))

        backupManager.cleanupOldExportCache()

        assertFalse("Expired cache file should be deleted", staleFile.exists())
        assertTrue("Fresh export file should remain", exportTarget.exists())
        assertFalse("Expired import temp file should be deleted", staleImportTmp.exists())
        assertTrue("Fresh import temp file should remain", freshImportTmp.exists())
    }
}
