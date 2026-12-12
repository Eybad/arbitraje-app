package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Certeza
import dev.eybad.arbitraje.domain.Estado
import java.io.File

enum class ImportSourceType {
    SQLITE_DB,
    JSON,
    XLSX,
}

enum class ImportMode {
    MERGE,
    REPLACE,
}

data class ImportedDescuento(
    val concepto: String,
    val monto: Int,
    val nota: String? = null,
)

data class ImportedJornada(
    val sourceId: Long? = null,
    val fecha: String,
    val estado: Estado,
    val partidosTotal: Double? = null,
    val rolesDetalle: String? = null,
    val bruto: Int? = null,
    val certeza: Certeza = Certeza.CONFIRMADO,
    val nota: String? = null,
    val descuentos: List<ImportedDescuento> = emptyList(),
)

data class ImportWarning(
    val rowRef: String,
    val message: String,
)

data class ParsedImportBundle(
    val jornadas: List<ImportedJornada>,
    val warnings: List<ImportWarning>,
)

data class DbRestorePreview(
    val tempFile: File,
    val schemaVersionFound: Int,
    val migratedFromV1: Boolean,
    val jornadasCount: Int,
    val descuentosCount: Int,
    val conceptosCount: Int,
)

sealed class ImportPreview {
    data class BundlePreview(
        val sourceType: ImportSourceType,
        val sourceName: String,
        val bundle: ParsedImportBundle,
        val validJornadas: Int,
        val validDescuentos: Int,
        val duplicateCount: Int,
        val newConceptos: List<String>,
        val warnings: List<ImportWarning>,
    ) : ImportPreview()

    data class DatabasePreview(
        val sourceName: String,
        val details: DbRestorePreview,
    ) : ImportPreview()
}

data class ImportApplyResult(
    val insertedJornadas: Int,
    val skippedDuplicates: Int,
    val createdConceptos: Int,
    val backupFile: File,
)
