package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.Validation
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.UUID

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
) {
    PDF("pdf", "application/pdf", "Imprimir / PDF"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
    JSON("json", "application/json", "JSON (.json)"),
    MARKDOWN("md", "text/markdown", "Markdown (.md)"),
    DB("db", "application/octet-stream", "Respaldo SQLite (.db)"),
}

data class ExportRequest(
    val filter: JornadaFilter = JornadaFilter(),
    val prefijo: String? = null,
    val etiquetaPeriodo: String? = null,
    val currencySymbol: String = "Bs",
)

object ExportNaming {

    fun buildBaseName(prefijo: String?, etiquetaPeriodo: String?): String {
        if (!prefijo.isNullOrBlank()) {
            return Validation.sanitizeFilePrefix(prefijo)
        }
        if (!etiquetaPeriodo.isNullOrBlank()) {
            return "arbitraje_${Validation.sanitizeFilePrefix(etiquetaPeriodo)}"
        }
        return "arbitraje"
    }

    fun suggestPeriodLabel(filter: JornadaFilter): String? {
        val desde = filter.fechaDesde?.trim()?.takeIf { it.isNotEmpty() }
        val hasta = filter.fechaHasta?.trim()?.takeIf { it.isNotEmpty() }

        if (desde != null && hasta != null) {
            if (desde == hasta) return desde
            val d1 = parseDateOrNull(desde)
            val d2 = parseDateOrNull(hasta)
            if (d1 != null && d2 != null) {
                if (
                    d1.year == d2.year &&
                    d1.monthValue == 1 &&
                    d1.dayOfMonth == 1 &&
                    d2.monthValue == 12 &&
                    d2.dayOfMonth == 31
                ) {
                    return String.format(Locale.ROOT, "%04d", d1.year)
                }
                if (
                    d1.year == d2.year &&
                    d1.monthValue == d2.monthValue &&
                    d1.dayOfMonth == 1 &&
                    d2.dayOfMonth == d2.lengthOfMonth()
                ) {
                    return String.format(Locale.ROOT, "%04d-%02d", d1.year, d1.monthValue)
                }
            }
            return "${desde}_a_${hasta}"
        }
        if (desde != null) return "desde_$desde"
        if (hasta != null) return "hasta_$hasta"
        return null
    }

    fun buildSubtitle(filter: JornadaFilter): String {
        val parts = mutableListOf<String>()
        val desde = filter.fechaDesde?.trim()?.takeIf { it.isNotEmpty() }
        val hasta = filter.fechaHasta?.trim()?.takeIf { it.isNotEmpty() }

        when {
            desde != null && hasta != null -> parts.add("Período: $desde a $hasta")
            desde != null -> parts.add("Desde: $desde")
            hasta != null -> parts.add("Hasta: $hasta")
        }
        filter.estado?.let { parts.add("Estado: ${it.name}") }
        filter.textoNota?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add("Nota: $it") }

        return if (parts.isEmpty()) "Historial completo" else parts.joinToString(" · ")
    }

    fun writeAtomically(destFile: File, writer: (OutputStream) -> Unit) {
        val parentDir = destFile.absoluteFile.parentFile
            ?: throw IOException("No se pudo determinar el directorio destino para ${destFile.name}")
        if (!parentDir.exists() && !parentDir.mkdirs()) {
            throw IOException("No se pudo crear el directorio destino: ${parentDir.name}")
        }

        val tempFile = File(parentDir, ".${destFile.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                writer(fos)
                fos.flush()
                fos.fd.sync()
            }
            if (!tempFile.renameTo(destFile)) {
                if (destFile.exists() && !destFile.delete()) {
                    throw IOException("No se pudo reemplazar el archivo destino: ${destFile.name}")
                }
                if (!tempFile.renameTo(destFile)) {
                    throw IOException("No se pudo mover el archivo temporal a ${destFile.name}")
                }
            }
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    private fun parseDateOrNull(raw: String): LocalDate? =
        try {
            Validation.validateIsoDate(raw)
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }
}
