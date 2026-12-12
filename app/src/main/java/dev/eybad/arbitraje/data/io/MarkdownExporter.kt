package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.StatsSnapshot
import dev.eybad.arbitraje.domain.Validation

object MarkdownExporter {

    fun render(
        jornadas: List<Jornada>,
        stats: StatsSnapshot,
        filter: JornadaFilter,
        currencySymbol: String = "Bs",
    ): String {
        val lines = mutableListOf<String>()
        val subtitle = ExportNaming.buildSubtitle(filter)
        val currency = escapeCell(currencySymbol)

        lines.add("# Reporte de Arbitraje")
        lines.add("")
        lines.add("_${escapeCell(subtitle)}_")
        lines.add("")

        val resumen = stats.resumen
        val descStr = if (resumen.descuentos != 0) "-${resumen.descuentos} $currency" else "0 $currency"
        lines.add("## Resumen")
        lines.add("")
        lines.add("| Métrica | Valor |")
        lines.add("| --- | ---: |")
        lines.add("| Jornadas arbitradas | ${resumen.jornadas} |")
        lines.add("| Partidos | ${Validation.formatPartidos(resumen.partidos)} |")
        lines.add("| Bruto | ${resumen.bruto} $currency |")
        lines.add("| Descuentos | $descStr |")
        lines.add("| **Neto** | **${resumen.neto} $currency** |")
        resumen.promedioPorJornada?.let {
            lines.add("| Promedio / jornada | $it $currency |")
        }
        resumen.promedioPorPartido?.let {
            lines.add("| Promedio / partido | $it $currency |")
        }
        lines.add("")

        if (stats.porMes.isNotEmpty()) {
            lines.add("## Por mes")
            lines.add("")
            lines.add("| Periodo | Jornadas | Partidos | Bruto | Descuentos | Neto |")
            lines.add("| --- | ---: | ---: | ---: | ---: | ---: |")
            for (row in stats.porMes) {
                val pStr = Validation.formatPartidos(row.partidos)
                val dStr = if (row.descuentos != 0) "-${row.descuentos}" else "0"
                lines.add(
                    "| ${escapeCell(row.periodo)} | ${row.jornadas} | $pStr | ${row.bruto} | $dStr | ${row.neto} |",
                )
            }
            lines.add("")
        }

        if (stats.descuentosPorConcepto.isNotEmpty()) {
            lines.add("## Descuentos por concepto")
            lines.add("")
            lines.add("| Concepto | Veces | Total $currency |")
            lines.add("| --- | ---: | ---: |")
            for (row in stats.descuentosPorConcepto) {
                lines.add("| ${escapeCell(row.concepto)} | ${row.veces} | -${row.total} |")
            }
            lines.add("")
        }

        lines.add("## Jornadas")
        lines.add("")
        lines.add("| ID | Fecha | Estado | Part | Bruto | Desc | Neto | Nota |")
        lines.add("| ---: | --- | --- | ---: | ---: | ---: | ---: | --- |")
        for (j in jornadas) {
            val pStr = Validation.formatPartidos(j.partidosTotal)
            val bStr = j.bruto?.toString() ?: "-"
            val dStr = if (j.totalDescuentos != 0) "-${j.totalDescuentos}" else "0"
            val nStr = j.neto?.toString() ?: "-"
            lines.add(
                "| ${j.id} | ${escapeCell(j.fecha)} | ${escapeCell(j.estado.name)} | $pStr " +
                    "| $bStr | $dStr | $nStr | ${escapeCell(j.nota)} |",
            )
        }
        lines.add("")

        return lines.joinToString("\n")
    }

    fun escapeCell(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\r', '\n' -> sb.append(' ')
                '\\' -> sb.append("\\\\")
                '|' -> sb.append("\\|")
                '[' -> sb.append("\\[")
                ']' -> sb.append("\\]")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
