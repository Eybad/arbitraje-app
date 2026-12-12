package dev.eybad.arbitraje.data.io

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import dev.eybad.arbitraje.data.db.ArbitrajeDatabaseHelper
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.data.db.SchemaV2
import dev.eybad.arbitraje.data.db.UnsupportedSchemaException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

class SqliteDbRestorer(
    private val context: Context,
    private val dbName: String = ArbitrajeDatabaseHelper.DEFAULT_DB_NAME,
) {
    fun prepareRestore(input: InputStream): DbRestorePreview {
        val tmpDir = File(context.cacheDir, "import_tmp")
        if (!tmpDir.exists() && !tmpDir.mkdirs()) {
            throw IOException("No se pudo crear el directorio temporal de importación")
        }

        val tempFile = File(tmpDir, "restore_${UUID.randomUUID()}.db")
        try {
            copyBounded(input, tempFile, MAX_DB_BYTES)
            verifySqliteMagic(tempFile)

            var schemaVersionFound: Int
            var migratedFromV1 = false
            var jornadasCount: Int
            var descuentosCount: Int
            var conceptosCount: Int

            val tmpDb = SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE,
            )
            try {
                checkIntegrity(tmpDb)

                if (!tableExists(tmpDb, "schema_version")) {
                    throw IllegalArgumentException("La base de datos no contiene la tabla schema_version")
                }
                schemaVersionFound = readSchemaVersion(tmpDb)
                    ?: throw IllegalArgumentException("La tabla schema_version está vacía")

                if (schemaVersionFound > SchemaV2.SCHEMA_VERSION) {
                    throw UnsupportedSchemaException(
                        "Versión de esquema no soportada: $schemaVersionFound (máxima: ${SchemaV2.SCHEMA_VERSION})",
                    )
                }

                for (table in REQUIRED_TABLES) {
                    if (!tableExists(tmpDb, table)) {
                        throw IllegalArgumentException("Falta la tabla requerida '$table' en la base de datos")
                    }
                }

                if (schemaVersionFound < SchemaV2.SCHEMA_VERSION) {
                    SchemaV2.migrateV1ToV2(tmpDb)
                    migratedFromV1 = true
                }

                tmpDb.execSQL(CREATE_IMPORT_ISSUES_SQL)
                checkForeignKeys(tmpDb)

                jornadasCount = countTable(tmpDb, "jornadas")
                descuentosCount = countTable(tmpDb, "descuentos")
                conceptosCount = countTable(tmpDb, "conceptos_descuento")

                tmpDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            } finally {
                tmpDb.close()
            }

            deleteWalSidecars(tempFile)

            return DbRestorePreview(
                tempFile = tempFile,
                schemaVersionFound = schemaVersionFound,
                migratedFromV1 = migratedFromV1,
                jornadasCount = jornadasCount,
                descuentosCount = descuentosCount,
                conceptosCount = conceptosCount,
            )
        } catch (t: Throwable) {
            deleteTempArtifacts(tempFile)
            throw t
        }
    }

    fun applyRestore(
        preview: DbRestorePreview,
        backupManager: BackupManager,
        closeCurrentDb: () -> Unit,
    ): File {
        if (!preview.tempFile.isFile) {
            throw IllegalStateException("El archivo temporal de restauración ya no existe")
        }

        val backupFile = backupManager.createLocalBackup()
        closeCurrentDb()

        val destFile = context.getDatabasePath(dbName)
        destFile.parentFile?.let { parent ->
            if (!parent.exists() && !parent.mkdirs()) {
                throw IOException("No se pudo crear el directorio de base de datos")
            }
        }

        deleteWalSidecars(destFile)
        moveFileAtomically(preview.tempFile, destFile)
        deleteWalSidecars(destFile)

        return backupFile
    }

    private fun copyBounded(input: InputStream, dest: File, maxBytes: Long) {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        FileOutputStream(dest).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException(
                        "El archivo de base de datos supera el límite máximo permitido (50 MB)",
                    )
                }
                out.write(buffer, 0, read)
            }
            out.flush()
            out.fd.sync()
        }
    }

    private fun verifySqliteMagic(file: File) {
        if (file.length() < SQLITE_MAGIC.size) {
            throw IllegalArgumentException("El archivo no es una base de datos SQLite válida")
        }
        val header = ByteArray(SQLITE_MAGIC.size)
        FileInputStream(file).use { fis ->
            var offset = 0
            while (offset < header.size) {
                val read = fis.read(header, offset, header.size - offset)
                if (read <= 0) break
                offset += read
            }
        }
        if (!header.contentEquals(SQLITE_MAGIC)) {
            throw IllegalArgumentException("El archivo no tiene una cabecera SQLite 3 válida")
        }
    }

    private fun checkIntegrity(db: SQLiteDatabase) {
        db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
            if (!cursor.moveToFirst() || !cursor.getString(0).equals("ok", ignoreCase = true)) {
                throw IllegalArgumentException("La base de datos está corrupta (falló PRAGMA integrity_check)")
            }
        }
    }

    private fun checkForeignKeys(db: SQLiteDatabase) {
        db.rawQuery("PRAGMA foreign_key_check", null).use { cursor ->
            if (cursor.moveToFirst()) {
                throw IllegalArgumentException("La base de datos contiene violaciones de claves foráneas")
            }
        }
    }

    private fun readSchemaVersion(db: SQLiteDatabase): Int? =
        db.rawQuery("SELECT version FROM schema_version LIMIT 1", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else null
        }

    private fun tableExists(db: SQLiteDatabase, tableName: String): Boolean =
        db.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
            arrayOf(tableName),
        ).use { cursor -> cursor.moveToFirst() }

    private fun countTable(db: SQLiteDatabase, tableName: String): Int =
        db.rawQuery("SELECT COUNT(*) FROM $tableName", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    private fun moveFileAtomically(source: File, dest: File) {
        if (source.renameTo(dest)) return
        // Cross-directory or existing-file fallback: stage inside dest's parent dir, then replace.
        val parent = dest.parentFile ?: throw IOException("Directorio destino inválido")
        val staged = File(parent, ".${dest.name}.restore.tmp")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(staged).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                    output.flush()
                    output.fd.sync()
                }
            }
            if (!staged.renameTo(dest)) {
                if (dest.exists() && !dest.delete()) {
                    throw IOException("No se pudo reemplazar la base de datos actual")
                }
                if (!staged.renameTo(dest)) {
                    throw IOException("No se pudo finalizar el reemplazo de la base de datos")
                }
            }
            source.delete()
        } catch (t: Throwable) {
            staged.delete()
            throw t
        }
    }

    private fun deleteWalSidecars(dbFile: File) {
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
    }

    private fun deleteTempArtifacts(tempFile: File) {
        tempFile.delete()
        deleteWalSidecars(tempFile)
    }

    companion object {
        const val MAX_DB_BYTES: Long = 50L * 1024 * 1024

        private val SQLITE_MAGIC: ByteArray =
            "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)

        private val REQUIRED_TABLES = listOf(
            "jornadas",
            "descuentos",
            "conceptos_descuento",
            "schema_version",
        )

        private val CREATE_IMPORT_ISSUES_SQL = """
            CREATE TABLE IF NOT EXISTS import_issues (
                id         INTEGER PRIMARY KEY,
                linea      TEXT NOT NULL,
                problema   TEXT NOT NULL,
                sugerencia TEXT,
                payload    TEXT,
                resuelto   INTEGER NOT NULL DEFAULT 0 CHECK (resuelto IN (0, 1)),
                created_at TEXT NOT NULL
            )
        """.trimIndent()
    }
}
