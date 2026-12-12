package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.data.db.ArbitrajeRepository
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.domain.DescuentoDraft
import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaDraft
import java.io.File
import java.io.InputStream
import java.util.Locale

class ImportCoordinator(
    private val repository: ArbitrajeRepository,
    private val backupManager: BackupManager,
    private val dbRestorer: SqliteDbRestorer,
    private val onDatabaseReplaced: () -> Unit,
) {
    fun previewJson(sourceName: String, input: InputStream): ImportPreview.BundlePreview {
        val bundle = JsonCodec.decode(input)
        return buildBundlePreview(ImportSourceType.JSON, sourceName, bundle)
    }

    fun previewXlsx(sourceName: String, input: InputStream): ImportPreview.BundlePreview {
        val bundle = XlsxImporter.parse(input)
        return buildBundlePreview(ImportSourceType.XLSX, sourceName, bundle)
    }

    fun previewDatabase(sourceName: String, input: InputStream): ImportPreview.DatabasePreview {
        val details = dbRestorer.prepareRestore(input)
        return ImportPreview.DatabasePreview(
            sourceName = sourceName,
            details = details,
        )
    }

    fun applyBundle(
        preview: ImportPreview.BundlePreview,
        mode: ImportMode,
    ): ImportApplyResult {
        val backupFile = backupManager.createLocalBackup()

        var insertedJornadas = 0
        var skippedDuplicates = 0
        var createdConceptos = 0

        repository.inTransaction { db ->
            val existingKeys = if (mode == ImportMode.MERGE) {
                repository.listJornadas(ascending = true).mapTo(HashSet()) { naturalKey(it) }
            } else {
                db.delete("descuentos", null, null)
                db.delete("jornadas", null, null)
                emptySet()
            }

            val conceptoIds = repository.listConceptos(onlyActive = false)
                .associate { it.nombre.trim().lowercase(Locale.ROOT) to it.id }
                .toMutableMap()

            for (item in preview.bundle.jornadas) {
                if (mode == ImportMode.MERGE && naturalKey(item) in existingKeys) {
                    skippedDuplicates++
                    continue
                }

                val descuentoDrafts = if (item.estado == Estado.ARBITRADO) {
                    item.descuentos.map { d ->
                        val trimmed = d.concepto.trim()
                        val lowerKey = trimmed.lowercase(Locale.ROOT)
                        val conceptoId = conceptoIds[lowerKey] ?: run {
                            val createdId = repository.getOrCreateConceptoId(
                                db = db,
                                nombre = trimmed,
                                defaultMonto = 0,
                            )
                            conceptoIds[lowerKey] = createdId
                            createdConceptos++
                            createdId
                        }
                        DescuentoDraft(
                            conceptoId = conceptoId,
                            monto = d.monto,
                            nota = d.nota,
                        )
                    }
                } else {
                    emptyList()
                }

                repository.insertJornadaRow(
                    db = db,
                    draft = JornadaDraft(
                        fecha = item.fecha,
                        estado = item.estado,
                        partidosTotal = item.partidosTotal,
                        rolesDetalle = item.rolesDetalle,
                        bruto = item.bruto,
                        certeza = item.certeza,
                        nota = item.nota,
                        descuentos = descuentoDrafts,
                    ),
                )
                insertedJornadas++
            }
        }

        return ImportApplyResult(
            insertedJornadas = insertedJornadas,
            skippedDuplicates = skippedDuplicates,
            createdConceptos = createdConceptos,
            backupFile = backupFile,
        )
    }

    fun applyDatabaseRestore(preview: ImportPreview.DatabasePreview): File {
        val backupFile = dbRestorer.applyRestore(
            preview = preview.details,
            backupManager = backupManager,
            closeCurrentDb = { repository.close() },
        )
        onDatabaseReplaced()
        return backupFile
    }

    private fun buildBundlePreview(
        sourceType: ImportSourceType,
        sourceName: String,
        bundle: ParsedImportBundle,
    ): ImportPreview.BundlePreview {
        val existingKeys = repository.listJornadas(ascending = true)
            .mapTo(HashSet()) { naturalKey(it) }
        val existingConceptos = repository.listConceptos(onlyActive = false)
            .mapTo(HashSet()) { it.nombre.trim().lowercase(Locale.ROOT) }

        var duplicateCount = 0
        var validDescuentos = 0
        val newConceptos = LinkedHashMap<String, String>()

        for (j in bundle.jornadas) {
            if (naturalKey(j) in existingKeys) {
                duplicateCount++
            }
            validDescuentos += j.descuentos.size
            for (d in j.descuentos) {
                val trimmed = d.concepto.trim()
                val lower = trimmed.lowercase(Locale.ROOT)
                if (lower.isNotEmpty() && lower !in existingConceptos && !newConceptos.containsKey(lower)) {
                    newConceptos[lower] = trimmed
                }
            }
        }

        return ImportPreview.BundlePreview(
            sourceType = sourceType,
            sourceName = sourceName,
            bundle = bundle,
            validJornadas = bundle.jornadas.size,
            validDescuentos = validDescuentos,
            duplicateCount = duplicateCount,
            newConceptos = newConceptos.values.toList(),
            warnings = bundle.warnings,
        )
    }

    private fun naturalKey(j: Jornada): NaturalKey = NaturalKey(
        fecha = j.fecha,
        estado = j.estado,
        partidosTotal = j.partidosTotal,
        bruto = j.bruto,
        notaNormalized = j.nota?.trim()?.lowercase(Locale.ROOT).orEmpty(),
    )

    private fun naturalKey(j: ImportedJornada): NaturalKey = NaturalKey(
        fecha = j.fecha,
        estado = j.estado,
        partidosTotal = j.partidosTotal,
        bruto = j.bruto,
        notaNormalized = j.nota?.trim()?.lowercase(Locale.ROOT).orEmpty(),
    )

    private data class NaturalKey(
        val fecha: String,
        val estado: Estado,
        val partidosTotal: Double?,
        val bruto: Int?,
        val notaNormalized: String,
    )
}
