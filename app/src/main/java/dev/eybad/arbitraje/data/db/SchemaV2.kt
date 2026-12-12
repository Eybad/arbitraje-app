package dev.eybad.arbitraje.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import dev.eybad.arbitraje.domain.ConceptosSeed

class UnsupportedSchemaException(message: String) : IllegalStateException(message)

object SchemaV2 {
    const val SCHEMA_VERSION = 2

    private val DDL_STATEMENTS = listOf(
        """
        CREATE TABLE IF NOT EXISTS schema_version (
            version INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS conceptos_descuento (
            id            INTEGER PRIMARY KEY,
            nombre        TEXT NOT NULL UNIQUE,
            activo        INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0, 1)),
            default_monto INTEGER NOT NULL DEFAULT 0 CHECK (default_monto >= 0),
            orden         INTEGER,
            aliases       TEXT
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS jornadas (
            id             INTEGER PRIMARY KEY,
            fecha          TEXT NOT NULL,
            estado         TEXT NOT NULL CHECK (estado IN (
                'ARBITRADO', 'NO_DESIGNADO', 'NO_HUBO', 'LLUVIA', 'ELECCIONES',
                'VIAJE', 'DESCANSO', 'RECHAZADO', 'SIN_DATOS', 'OTRO', 'FERIADO')),
            partidos_total REAL CHECK (partidos_total IS NULL OR partidos_total >= 0),
            roles_detalle  TEXT,
            bruto          INTEGER CHECK (bruto IS NULL OR bruto >= 0),
            certeza        TEXT NOT NULL DEFAULT 'CONFIRMADO'
                            CHECK (certeza IN ('CONFIRMADO', 'PROBABLE', 'DUDOSO')),
            nota           TEXT,
            created_at     TEXT NOT NULL,
            updated_at     TEXT NOT NULL
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_jornadas_fecha ON jornadas(fecha)",
        """
        CREATE TABLE IF NOT EXISTS descuentos (
            id          INTEGER PRIMARY KEY,
            jornada_id  INTEGER NOT NULL REFERENCES jornadas(id) ON DELETE CASCADE,
            concepto_id INTEGER NOT NULL REFERENCES conceptos_descuento(id),
            monto       INTEGER NOT NULL CHECK (monto >= 0),
            nota        TEXT,
            UNIQUE (jornada_id, concepto_id)
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS import_issues (
            id         INTEGER PRIMARY KEY,
            linea      TEXT NOT NULL,
            problema   TEXT NOT NULL,
            sugerencia TEXT,
            payload    TEXT,
            resuelto   INTEGER NOT NULL DEFAULT 0 CHECK (resuelto IN (0, 1)),
            created_at TEXT NOT NULL
        )
        """.trimIndent(),
    )

    private val CREATE_JORNADAS_NEW = """
        CREATE TABLE jornadas_new (
            id             INTEGER PRIMARY KEY,
            fecha          TEXT NOT NULL,
            estado         TEXT NOT NULL CHECK (estado IN (
                'ARBITRADO', 'NO_DESIGNADO', 'NO_HUBO', 'LLUVIA', 'ELECCIONES',
                'VIAJE', 'DESCANSO', 'RECHAZADO', 'SIN_DATOS', 'OTRO', 'FERIADO')),
            partidos_total REAL CHECK (partidos_total IS NULL OR partidos_total >= 0),
            roles_detalle  TEXT,
            bruto          INTEGER CHECK (bruto IS NULL OR bruto >= 0),
            certeza        TEXT NOT NULL DEFAULT 'CONFIRMADO'
                            CHECK (certeza IN ('CONFIRMADO', 'PROBABLE', 'DUDOSO')),
            nota           TEXT,
            created_at     TEXT NOT NULL,
            updated_at     TEXT NOT NULL
        )
    """.trimIndent()

    fun needsV1Migration(db: SQLiteDatabase): Boolean {
        if (!tableExists(db, "schema_version")) return false
        val version = readSchemaVersion(db) ?: return false
        return version < SCHEMA_VERSION
    }

    fun initialize(db: SQLiteDatabase) {
        for (sql in DDL_STATEMENTS) {
            db.execSQL(sql)
        }

        val currentVersion = readSchemaVersion(db)
        var isNew = false
        when {
            currentVersion == null -> {
                isNew = true
                val values = ContentValues().apply { put("version", SCHEMA_VERSION) }
                db.insertOrThrow("schema_version", null, values)
            }
            currentVersion > SCHEMA_VERSION -> {
                throw UnsupportedSchemaException(
                    "Versión de esquema no soportada: $currentVersion (máxima: $SCHEMA_VERSION)",
                )
            }
            currentVersion < SCHEMA_VERSION -> {
                migrateV1ToV2(db)
            }
        }

        if (isNew || countConceptos(db) == 0L) {
            seedConceptos(db)
        }
    }

    fun migrateV1ToV2(db: SQLiteDatabase) {
        val hasTorneos = tableExists(db, "torneos")
        val hasTorneoId = columnExists(db, "jornadas", "torneo_id")

        if (!hasTorneos && !hasTorneoId) {
            db.execSQL("UPDATE schema_version SET version = ?", arrayOf<Any>(SCHEMA_VERSION))
            return
        }

        // PRAGMA foreign_keys only takes effect outside an active transaction.
        check(!db.inTransaction()) {
            "La migración v1 a v2 debe ejecutarse fuera de una transacción"
        }

        db.execSQL("PRAGMA foreign_keys = OFF")
        try {
            db.beginTransaction()
            try {
                if (hasTorneoId && hasTorneos) {
                    val noteUpdates = mutableListOf<Pair<Long, String>>()
                    db.rawQuery(
                        """
                        SELECT j.id, j.nota, t.nombre
                        FROM jornadas j
                        LEFT JOIN torneos t ON t.id = j.torneo_id
                        WHERE t.nombre IS NOT NULL
                        """.trimIndent(),
                        null,
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(0)
                            val nota = if (cursor.isNull(1)) null else cursor.getString(1)
                            val torneoNombre = cursor.getString(2)
                            if (nota != null && nota.contains("[Torneo:")) {
                                continue
                            }
                            val prefix = "[Torneo: $torneoNombre]"
                            val merged = if (nota.isNullOrEmpty()) prefix else "$prefix ; $nota"
                            noteUpdates.add(id to merged)
                        }
                    }
                    for ((id, mergedNota) in noteUpdates) {
                        db.execSQL(
                            "UPDATE jornadas SET nota = ? WHERE id = ?",
                            arrayOf<Any>(mergedNota, id),
                        )
                    }
                }

                if (hasTorneoId) {
                    db.execSQL(CREATE_JORNADAS_NEW)
                    db.execSQL(
                        """
                        INSERT INTO jornadas_new (
                            id, fecha, estado, partidos_total, roles_detalle,
                            bruto, certeza, nota, created_at, updated_at
                        )
                        SELECT id, fecha, estado, partidos_total, roles_detalle,
                               bruto, certeza, nota, created_at, updated_at
                        FROM jornadas
                        """.trimIndent(),
                    )
                    db.execSQL("DROP TABLE jornadas")
                    db.execSQL("ALTER TABLE jornadas_new RENAME TO jornadas")
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_jornadas_fecha ON jornadas(fecha)")
                }

                if (hasTorneos) {
                    db.execSQL("DROP TABLE IF EXISTS torneos")
                }

                db.execSQL("UPDATE schema_version SET version = ?", arrayOf<Any>(SCHEMA_VERSION))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.execSQL("PRAGMA foreign_keys = ON")
        }

        db.rawQuery("PRAGMA foreign_key_check", null).use { cursor ->
            if (cursor.moveToFirst()) {
                throw IllegalStateException("Violación de integridad referencial tras migración v1→v2")
            }
        }
    }

    fun seedConceptos(db: SQLiteDatabase) {
        val stmt = db.compileStatement(
            """
            INSERT OR IGNORE INTO conceptos_descuento (nombre, activo, default_monto, orden, aliases)
            VALUES (?, 1, ?, ?, ?)
            """.trimIndent(),
        )
        try {
            for (item in ConceptosSeed.items) {
                stmt.clearBindings()
                stmt.bindString(1, item.nombre)
                stmt.bindLong(2, item.defaultMonto.toLong())
                stmt.bindLong(3, item.orden.toLong())
                stmt.bindString(4, item.aliases)
                stmt.executeInsert()
            }
        } finally {
            stmt.close()
        }
    }

    private fun readSchemaVersion(db: SQLiteDatabase): Int? =
        db.rawQuery("SELECT version FROM schema_version LIMIT 1", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else null
        }

    private fun countConceptos(db: SQLiteDatabase): Long =
        db.rawQuery("SELECT COUNT(*) FROM conceptos_descuento", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }

    private fun tableExists(db: SQLiteDatabase, tableName: String): Boolean =
        db.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
            arrayOf(tableName),
        ).use { cursor -> cursor.moveToFirst() }

    private fun columnExists(db: SQLiteDatabase, tableName: String, columnName: String): Boolean =
        db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx) == columnName) {
                    return true
                }
            }
            false
        }
}
