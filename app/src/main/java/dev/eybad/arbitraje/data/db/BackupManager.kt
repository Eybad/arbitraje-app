package dev.eybad.arbitraje.data.db

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class LocalBackupInfo(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
)

class BackupManager(
    private val context: Context,
    private val dbName: String = ArbitrajeDatabaseHelper.DEFAULT_DB_NAME,
    private val onBeforeCopy: () -> Unit = {},
) {
    constructor(
        context: Context,
        helper: ArbitrajeDatabaseHelper,
    ) : this(
        context = context,
        dbName = helper.dbName,
        onBeforeCopy = {
            helper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        },
    )

    val backupsDir: File
        get() = File(context.filesDir, "backups")

    val exportCacheDir: File
        get() = File(context.cacheDir, "exports")

    val importTempDir: File
        get() = File(context.cacheDir, "import_tmp")

    fun createLocalBackup(maxKeep: Int = 10): File {
        require(maxKeep >= 1) { "La cantidad máxima de respaldos debe ser al menos 1" }
        onBeforeCopy()

        val source = context.getDatabasePath(dbName)
        if (!source.isFile) {
            throw IllegalStateException("No se encontró la base de datos para respaldar")
        }

        if (!backupsDir.exists() && !backupsDir.mkdirs()) {
            throw IOException("No se pudo crear el directorio de respaldos")
        }

        val target = nextUniqueBackupFile()
        atomicCopy(source, target)
        pruneOldBackups(maxKeep)
        return target
    }

    fun listLocalBackups(): List<LocalBackupInfo> {
        if (!backupsDir.isDirectory) return emptyList()
        val files = backupsDir.listFiles { file ->
            file.isFile && !file.name.startsWith(".") && file.name.endsWith(".db")
        } ?: return emptyList()

        return files
            .map { file ->
                LocalBackupInfo(
                    file = file,
                    name = file.name,
                    sizeBytes = file.length(),
                    lastModifiedMillis = file.lastModified(),
                )
            }
            .sortedWith(
                compareByDescending<LocalBackupInfo> { it.lastModifiedMillis }
                    .thenByDescending { it.name },
            )
    }

    fun exportDatabaseTo(destFile: File) {
        onBeforeCopy()
        val source = context.getDatabasePath(dbName)
        if (!source.isFile) {
            throw IllegalStateException("No se encontró la base de datos para exportar")
        }
        val parent = destFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("No se pudo crear el directorio destino")
        }
        atomicCopy(source, destFile)
    }

    fun cleanupOldExportCache(maxAgeMillis: Long = DEFAULT_EXPORT_CACHE_MAX_AGE_MILLIS) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        pruneExpiredFiles(exportCacheDir, cutoff)
        pruneExpiredFiles(importTempDir, cutoff)
    }

    private fun pruneExpiredFiles(dir: File, cutoffMillis: Long) {
        if (!dir.isDirectory) return
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.isFile && file.lastModified() < cutoffMillis) {
                file.delete()
            }
        }
    }

    private fun nextUniqueBackupFile(): File {
        val stamp = BACKUP_TIMESTAMP_FORMAT.format(Instant.now().atOffset(ZoneOffset.UTC))
        val baseName = "arbitraje_backup_$stamp"
        var candidate = File(backupsDir, "$baseName.db")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(backupsDir, "${baseName}_$counter.db")
            counter++
        }
        return candidate
    }

    private fun pruneOldBackups(maxKeep: Int) {
        val backups = listLocalBackups()
        if (backups.size <= maxKeep) return
        for (stale in backups.drop(maxKeep)) {
            stale.file.delete()
        }
    }

    private fun atomicCopy(source: File, dest: File) {
        val tempDir = dest.parentFile ?: backupsDir
        val tempFile = File(tempDir, ".${dest.name}.tmp")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }
            if (!tempFile.renameTo(dest)) {
                if (dest.exists() && !dest.delete()) {
                    throw IOException("No se pudo reemplazar el archivo destino: ${dest.name}")
                }
                if (!tempFile.renameTo(dest)) {
                    throw IOException("No se pudo mover el respaldo temporal a ${dest.name}")
                }
            }
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    companion object {
        const val DEFAULT_EXPORT_CACHE_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L
        private const val COPY_BUFFER_BYTES = 16 * 1024
        private val BACKUP_TIMESTAMP_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.ROOT)
    }
}
