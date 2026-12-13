package dev.eybad.arbitraje.data.db

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.ConceptoDescuento
import dev.eybad.arbitraje.domain.DescuentoDraft
import dev.eybad.arbitraje.domain.DescuentoItem
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaDraft
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.Validation
import dev.eybad.arbitraje.domain.ValidationException
import java.time.Instant
import java.time.temporal.ChronoUnit

class ArbitrajeRepository(
    private val helper: ArbitrajeDatabaseHelper,
) {
    fun listJornadas(
        filter: JornadaFilter = JornadaFilter(),
        ascending: Boolean = false,
    ): List<Jornada> {
        val db = helper.readableDatabase
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()

        filter.fechaDesde?.trim()?.takeIf { it.isNotEmpty() }?.let {
            clauses.add("fecha >= ?")
            args.add(it)
        }
        filter.fechaHasta?.trim()?.takeIf { it.isNotEmpty() }?.let {
            clauses.add("fecha <= ?")
            args.add(it)
        }
        filter.estado?.let {
            clauses.add("estado = ?")
            args.add(it.name)
        }
        filter.textoNota?.trim()?.takeIf { it.isNotEmpty() }?.let {
            clauses.add("nota LIKE ? ESCAPE '\\'")
            args.add("%${Validation.escapeSqlLike(it)}%")
        }

        val whereClause = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
        val orderClause = if (ascending) "fecha ASC, id ASC" else "fecha DESC, id DESC"

        val baseRows = mutableListOf<Jornada>()
        db.rawQuery(
            """
            SELECT id, fecha, estado, partidos_total, roles_detalle,
                   bruto, certeza, nota, created_at, updated_at
            FROM jornadas
            $whereClause
            ORDER BY $orderClause
            """.trimIndent(),
            args.toTypedArray(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                baseRows.add(readJornadaRow(cursor))
            }
        }

        if (baseRows.isEmpty()) return emptyList()

        val descuentosByJornada = loadDescuentosForJornadas(db, baseRows.map { it.id })
        return baseRows.map { row ->
            val items = descuentosByJornada[row.id]
            if (items.isNullOrEmpty()) row else row.copy(descuentos = items)
        }
    }

    fun getJornadaById(id: Long): Jornada? {
        val db = helper.readableDatabase
        val row = db.rawQuery(
            """
            SELECT id, fecha, estado, partidos_total, roles_detalle,
                   bruto, certeza, nota, created_at, updated_at
            FROM jornadas
            WHERE id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(id.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) readJornadaRow(cursor) else null
        } ?: return null

        val descuentos = loadDescuentosForJornadas(db, listOf(id))[id].orEmpty()
        return row.copy(descuentos = descuentos)
    }

    fun countAllJornadas(): Int =
        helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM jornadas", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    fun createJornada(draft: JornadaDraft): Long {
        val clean = Validation.validateJornadaDraft(draft)
        return inTransaction { db ->
            insertJornadaRow(db, clean)
        }
    }

    fun updateJornada(id: Long, draft: JornadaDraft) {
        val clean = Validation.validateJornadaDraft(draft)
        val now = nowUtcIso()
        inTransaction { db ->
            val values = ContentValues().apply {
                put("fecha", clean.fecha)
                put("estado", clean.estado.name)
                putNullableDouble("partidos_total", clean.partidosTotal)
                putNullableString("roles_detalle", clean.rolesDetalle)
                putNullableInt("bruto", clean.bruto)
                put("certeza", clean.certeza.name)
                putNullableString("nota", clean.nota)
                put("updated_at", now)
            }
            val affected = db.update("jornadas", values, "id = ?", arrayOf(id.toString()))
            if (affected == 0) {
                throw IllegalArgumentException("Jornada no encontrada: $id")
            }

            db.delete("descuentos", "jornada_id = ?", arrayOf(id.toString()))
            if (clean.estado == Estado.ARBITRADO) {
                insertDescuentos(db, id, clean.descuentos)
            }
        }
    }

    fun deleteJornada(id: Long): Boolean =
        inTransaction { db ->
            db.delete("jornadas", "id = ?", arrayOf(id.toString())) > 0
        }

    fun restoreJornada(jornada: Jornada): Long {
        val draft = JornadaDraft(
            fecha = jornada.fecha,
            estado = jornada.estado,
            partidosTotal = jornada.partidosTotal,
            rolesDetalle = jornada.rolesDetalle,
            bruto = jornada.bruto,
            certeza = jornada.certeza,
            nota = jornada.nota,
            descuentos = jornada.descuentos.map {
                DescuentoDraft(
                    conceptoId = it.conceptoId,
                    monto = it.monto,
                    nota = it.nota,
                )
            },
        )
        val clean = Validation.validateJornadaDraft(draft)
        val now = nowUtcIso()
        return inTransaction { db ->
            val values = ContentValues().apply {
                put("fecha", clean.fecha)
                put("estado", clean.estado.name)
                putNullableDouble("partidos_total", clean.partidosTotal)
                putNullableString("roles_detalle", clean.rolesDetalle)
                putNullableInt("bruto", clean.bruto)
                put("certeza", clean.certeza.name)
                putNullableString("nota", clean.nota)
                put("created_at", jornada.createdAt.ifBlank { now })
                put("updated_at", now)
            }
            val jornadaId = db.insertOrThrow("jornadas", null, values)
            if (clean.estado == Estado.ARBITRADO) {
                insertDescuentos(db, jornadaId, clean.descuentos)
            }
            jornadaId
        }
    }

    fun listConceptos(onlyActive: Boolean = false): List<ConceptoDescuento> {
        val whereClause = if (onlyActive) "WHERE activo = 1" else ""
        val result = mutableListOf<ConceptoDescuento>()
        helper.readableDatabase.rawQuery(
            """
            SELECT id, nombre, activo, default_monto, orden, aliases
            FROM conceptos_descuento
            $whereClause
            ORDER BY COALESCE(orden, 999999) ASC, id ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(readConceptoRow(cursor))
            }
        }
        return result
    }

    fun getOrCreateConceptoByName(
        nombre: String,
        defaultMonto: Int = 0,
        aliases: String? = null,
    ): ConceptoDescuento {
        val trimmed = validateConceptoNombre(nombre)
        val cleanMonto = Validation.validateMonto(
            defaultMonto,
            allowNull = false,
            fieldLabel = "Monto por defecto",
        )!!
        return inTransaction { db ->
            findConceptoByNameIgnoreCase(db, trimmed) ?: run {
                val orden = nextConceptoOrden(db)
                val cleanAliases = aliases?.trim()?.takeIf { it.isNotEmpty() }
                val values = ContentValues().apply {
                    put("nombre", trimmed)
                    put("activo", 1)
                    put("default_monto", cleanMonto)
                    put("orden", orden)
                    putNullableString("aliases", cleanAliases)
                }
                val id = db.insertOrThrow("conceptos_descuento", null, values)
                ConceptoDescuento(
                    id = id,
                    nombre = trimmed,
                    activo = true,
                    defaultMonto = cleanMonto,
                    orden = orden,
                    aliases = cleanAliases,
                )
            }
        }
    }

    fun createConcepto(
        nombre: String,
        defaultMonto: Int = 0,
        aliases: String? = null,
    ): Long {
        val trimmed = validateConceptoNombre(nombre)
        val cleanMonto = Validation.validateMonto(
            defaultMonto,
            allowNull = false,
            fieldLabel = "Monto por defecto",
        )!!
        val cleanAliases = aliases?.trim()?.takeIf { it.isNotEmpty() }
        return inTransaction { db ->
            if (findConceptoByNameIgnoreCase(db, trimmed) != null) {
                throw ValidationException("Ya existe un concepto con el nombre \"$trimmed\"")
            }
            val values = ContentValues().apply {
                put("nombre", trimmed)
                put("activo", 1)
                put("default_monto", cleanMonto)
                put("orden", nextConceptoOrden(db))
                putNullableString("aliases", cleanAliases)
            }
            db.insertOrThrow("conceptos_descuento", null, values)
        }
    }

    fun updateConcepto(
        id: Long,
        nombre: String,
        defaultMonto: Int,
        activo: Boolean,
        aliases: String?,
    ) {
        val trimmed = validateConceptoNombre(nombre)
        val cleanMonto = Validation.validateMonto(
            defaultMonto,
            allowNull = false,
            fieldLabel = "Monto por defecto",
        )!!
        val cleanAliases = aliases?.trim()?.takeIf { it.isNotEmpty() }
        inTransaction { db ->
            val conflict = findConceptoByNameIgnoreCase(db, trimmed)
            if (conflict != null && conflict.id != id) {
                throw ValidationException("Ya existe un concepto con el nombre \"$trimmed\"")
            }
            val values = ContentValues().apply {
                put("nombre", trimmed)
                put("default_monto", cleanMonto)
                put("activo", if (activo) 1 else 0)
                putNullableString("aliases", cleanAliases)
            }
            val affected = db.update("conceptos_descuento", values, "id = ?", arrayOf(id.toString()))
            if (affected == 0) {
                throw IllegalArgumentException("Concepto no encontrado: $id")
            }
        }
    }

    fun swapConceptoOrder(idA: Long, idB: Long) {
        if (idA == idB) return
        inTransaction { db ->
            val all = mutableListOf<Pair<Long, Int?>>()
            db.rawQuery(
                "SELECT id, orden FROM conceptos_descuento ORDER BY COALESCE(orden, 999999) ASC, id ASC",
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val cid = cursor.getLong(0)
                    val orden = if (cursor.isNull(1)) null else cursor.getInt(1)
                    all.add(cid to orden)
                }
            }

            val indexA = all.indexOfFirst { it.first == idA }
            val indexB = all.indexOfFirst { it.first == idB }
            if (indexA < 0 || indexB < 0) {
                throw IllegalArgumentException("Concepto no encontrado para reordenar")
            }

            val needsNormalization = all.any { it.second == null } || all[indexA].second == all[indexB].second
            if (needsNormalization) {
                val reordered = all.map { it.first }.toMutableList()
                val tmp = reordered[indexA]
                reordered[indexA] = reordered[indexB]
                reordered[indexB] = tmp
                reordered.forEachIndexed { idx, cid ->
                    db.execSQL(
                        "UPDATE conceptos_descuento SET orden = ? WHERE id = ?",
                        arrayOf<Any>(idx + 1, cid),
                    )
                }
            } else {
                val ordenA = all[indexA].second!!
                val ordenB = all[indexB].second!!
                db.execSQL(
                    "UPDATE conceptos_descuento SET orden = ? WHERE id = ?",
                    arrayOf<Any>(ordenB, idA),
                )
                db.execSQL(
                    "UPDATE conceptos_descuento SET orden = ? WHERE id = ?",
                    arrayOf<Any>(ordenA, idB),
                )
            }
        }
    }

    fun <T> inTransaction(block: (SQLiteDatabase) -> T): T {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    fun getOrCreateConceptoId(
        db: SQLiteDatabase,
        nombre: String,
        defaultMonto: Int = 0,
        aliases: String? = null,
    ): Long {
        val trimmed = validateConceptoNombre(nombre)
        val existing = findConceptoByNameIgnoreCase(db, trimmed)
        if (existing != null) return existing.id

        val cleanMonto = Validation.validateMonto(
            defaultMonto,
            allowNull = false,
            fieldLabel = "Monto por defecto",
        )!!
        val values = ContentValues().apply {
            put("nombre", trimmed)
            put("activo", 1)
            put("default_monto", cleanMonto)
            put("orden", nextConceptoOrden(db))
            putNullableString("aliases", aliases?.trim()?.takeIf { it.isNotEmpty() })
        }
        return db.insertOrThrow("conceptos_descuento", null, values)
    }

    fun insertJornadaRow(db: SQLiteDatabase, draft: JornadaDraft): Long {
        val clean = Validation.validateJornadaDraft(draft)
        val now = nowUtcIso()
        val values = ContentValues().apply {
            put("fecha", clean.fecha)
            put("estado", clean.estado.name)
            putNullableDouble("partidos_total", clean.partidosTotal)
            putNullableString("roles_detalle", clean.rolesDetalle)
            putNullableInt("bruto", clean.bruto)
            put("certeza", clean.certeza.name)
            putNullableString("nota", clean.nota)
            put("created_at", now)
            put("updated_at", now)
        }
        val jornadaId = db.insertOrThrow("jornadas", null, values)
        if (clean.estado == Estado.ARBITRADO) {
            insertDescuentos(db, jornadaId, clean.descuentos)
        }
        return jornadaId
    }

    fun checkpointWal() {
        helper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
    }

    fun close() {
        helper.close()
    }

    private fun insertDescuentos(
        db: SQLiteDatabase,
        jornadaId: Long,
        descuentos: List<DescuentoDraft>,
    ) {
        for (d in descuentos) {
            val values = ContentValues().apply {
                put("jornada_id", jornadaId)
                put("concepto_id", d.conceptoId)
                put("monto", d.monto)
                putNullableString("nota", d.nota)
            }
            db.insertOrThrow("descuentos", null, values)
        }
    }

    private fun loadDescuentosForJornadas(
        db: SQLiteDatabase,
        jornadaIds: List<Long>,
    ): Map<Long, List<DescuentoItem>> {
        if (jornadaIds.isEmpty()) return emptyMap()
        val map = LinkedHashMap<Long, MutableList<DescuentoItem>>(jornadaIds.size)
        for (chunk in jornadaIds.chunked(SQLITE_IN_CHUNK_SIZE)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            db.rawQuery(
                """
                SELECT d.id, d.jornada_id, d.concepto_id, c.nombre, d.monto, d.nota
                FROM descuentos d
                INNER JOIN conceptos_descuento c ON c.id = d.concepto_id
                WHERE d.jornada_id IN ($placeholders)
                ORDER BY COALESCE(c.orden, 999999) ASC, c.id ASC, d.id ASC
                """.trimIndent(),
                args,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val item = DescuentoItem(
                        id = cursor.getLong(0),
                        jornadaId = cursor.getLong(1),
                        conceptoId = cursor.getLong(2),
                        conceptoNombre = cursor.getString(3),
                        monto = cursor.getInt(4),
                        nota = if (cursor.isNull(5)) null else cursor.getString(5),
                    )
                    map.getOrPut(item.jornadaId) { mutableListOf() }.add(item)
                }
            }
        }
        return map
    }

    private fun findConceptoByNameIgnoreCase(
        db: SQLiteDatabase,
        trimmedName: String,
    ): ConceptoDescuento? =
        db.rawQuery(
            """
            SELECT id, nombre, activo, default_monto, orden, aliases
            FROM conceptos_descuento
            WHERE LOWER(TRIM(nombre)) = LOWER(?)
            LIMIT 1
            """.trimIndent(),
            arrayOf(trimmedName),
        ).use { cursor ->
            if (cursor.moveToFirst()) readConceptoRow(cursor) else null
        }

    private fun nextConceptoOrden(db: SQLiteDatabase): Int =
        db.rawQuery("SELECT COALESCE(MAX(orden), 0) + 1 FROM conceptos_descuento", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 1
        }

    private fun validateConceptoNombre(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            throw ValidationException("El nombre del concepto es obligatorio")
        }
        return trimmed
    }

    private fun readJornadaRow(cursor: Cursor): Jornada {
        val estadoRaw = cursor.getString(2)
        val estado = Estado.fromStorage(estadoRaw)
            ?: throw IllegalStateException("Estado desconocido en base de datos: $estadoRaw")
        val certezaRaw = cursor.getString(6)
        val certeza = Certeza.fromStorage(certezaRaw)
            ?: throw IllegalStateException("Certeza desconocida en base de datos: $certezaRaw")
        return Jornada(
            id = cursor.getLong(0),
            fecha = cursor.getString(1),
            estado = estado,
            partidosTotal = if (cursor.isNull(3)) null else cursor.getDouble(3),
            rolesDetalle = if (cursor.isNull(4)) null else cursor.getString(4),
            bruto = if (cursor.isNull(5)) null else cursor.getInt(5),
            certeza = certeza,
            nota = if (cursor.isNull(7)) null else cursor.getString(7),
            createdAt = cursor.getString(8),
            updatedAt = cursor.getString(9),
        )
    }

    private fun readConceptoRow(cursor: Cursor): ConceptoDescuento =
        ConceptoDescuento(
            id = cursor.getLong(0),
            nombre = cursor.getString(1),
            activo = cursor.getInt(2) != 0,
            defaultMonto = cursor.getInt(3),
            orden = if (cursor.isNull(4)) null else cursor.getInt(4),
            aliases = if (cursor.isNull(5)) null else cursor.getString(5),
        )

    private fun nowUtcIso(): String =
        Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()

    private fun ContentValues.putNullableString(key: String, value: String?) {
        if (value == null) putNull(key) else put(key, value)
    }

    private fun ContentValues.putNullableInt(key: String, value: Int?) {
        if (value == null) putNull(key) else put(key, value)
    }

    private fun ContentValues.putNullableDouble(key: String, value: Double?) {
        if (value == null) putNull(key) else put(key, value)
    }

    companion object {
        private const val SQLITE_IN_CHUNK_SIZE = 500
    }
}
