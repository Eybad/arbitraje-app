package dev.eybad.arbitraje.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

open class ArbitrajeDatabaseHelper(
    context: Context,
    val dbName: String = DEFAULT_DB_NAME,
) : SQLiteOpenHelper(context, dbName, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
        db.rawQuery("PRAGMA busy_timeout = 5000", null).use { it.moveToFirst() }
        db.execSQL("PRAGMA synchronous = NORMAL")
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Defer v1→v2 migration to onOpen because onCreate runs inside a transaction,
        // where PRAGMA foreign_keys = OFF cannot take effect.
        if (!SchemaV2.needsV1Migration(db)) {
            SchemaV2.initialize(db)
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly) {
            SchemaV2.initialize(db)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        const val DATABASE_VERSION = 1
        const val DEFAULT_DB_NAME = "arbitraje.db"
    }
}
