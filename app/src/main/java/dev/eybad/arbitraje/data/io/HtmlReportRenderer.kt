package dev.eybad.arbitraje.data.io

import dev.eybad.arbitraje.domain.Estado
import dev.eybad.arbitraje.domain.EstadoColorGroup
import dev.eybad.arbitraje.domain.Jornada
import dev.eybad.arbitraje.domain.JornadaFilter
import dev.eybad.arbitraje.domain.StatsSnapshot
import dev.eybad.arbitraje.domain.Validation

object HtmlReportRenderer {

    const val CSP_POLICY = "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'"

    fun render(
        jornadas: List<Jornada>,
        stats: StatsSnapshot,
        filter: JornadaFilter,
        currencySymbol: String = "Bs",
    ): String {
        val subtitle = ExportNaming.buildSubtitle(filter)
        val resumen = stats.resumen
        val promJornada = resumen.promedioPorJornada?.let { "$it $currencySymbol" } ?: "-"
        val promPartido = resumen.promedioPorPartido?.let { "$it $currencySymbol" } ?: "-"
        val descLabel = if (resumen.descuentos != 0) "-${resumen.descuentos} $currencySymbol" else "0 $currencySymbol"

        val cards = listOf(
            Triple("Jornadas", resumen.jornadas.toString(), ""),
            Triple("Partidos", Validation.formatPartidos(resumen.partidos), ""),
            Triple("Bruto", "${resumen.bruto} $currencySymbol", "kpi-green"),
            Triple("Descuentos", descLabel, "kpi-red"),
            Triple("Neto", "${resumen.neto} $currencySymbol", "kpi-neto"),
            Triple("Prom / jornada", promJornada, ""),
            Triple("Prom / partido", promPartido, ""),
        )

        val cardsHtml = buildString {
            for ((label, value, cssClass) in cards) {
                append("<div class=\"kpi ")
                append(cssClass)
                append("\"><div class=\"kpi-label\">")
                append(escapeHtml(label))
                append("</div><div class=\"kpi-val\">")
                append(escapeHtml(value))
                append("</div></div>")
            }
        }

        val mesSection = if (stats.porMes.isEmpty()) {
            ""
        } else {
            buildString {
                append("<section><h2>Por mes</h2><table>")
                append("<thead><tr><th>Periodo</th><th class=\"num\">Jornadas</th><th class=\"num\">Partidos</th>")
                append("<th class=\"num\">Bruto</th><th class=\"num\">Desc</th><th class=\"num\">Neto</th></tr></thead>")
                append("<tbody>")
                for (row in stats.porMes) {
                    val dStr = if (row.descuentos != 0) "-${row.descuentos}" else "0"
                    append("<tr>")
                    append("<td>").append(escapeHtml(row.periodo)).append("</td>")
                    append("<td class=\"num\">").append(row.jornadas).append("</td>")
                    append("<td class=\"num\">").append(escapeHtml(Validation.formatPartidos(row.partidos))).append("</td>")
                    append("<td class=\"num pos\">").append(row.bruto).append("</td>")
                    append("<td class=\"num neg\">").append(dStr).append("</td>")
                    append("<td class=\"num neto\">").append(row.neto).append("</td>")
                    append("</tr>")
                }
                append("</tbody></table></section>")
            }
        }

        val conceptoSection = if (stats.descuentosPorConcepto.isEmpty()) {
            ""
        } else {
            buildString {
                append("<section><h2>Descuentos por concepto</h2><table>")
                append("<thead><tr><th>Concepto</th><th class=\"num\">Veces</th><th class=\"num\">Total</th></tr></thead>")
                append("<tbody>")
                for (row in stats.descuentosPorConcepto) {
                    append("<tr>")
                    append("<td>").append(escapeHtml(row.concepto)).append("</td>")
                    append("<td class=\"num\">").append(row.veces).append("</td>")
                    append("<td class=\"num neg\">-").append(row.total).append(' ').append(escapeHtml(currencySymbol)).append("</td>")
                    append("</tr>")
                }
                append("</tbody></table></section>")
            }
        }

        val jornadasRows = buildString {
            for (j in jornadas) {
                val pStr = Validation.formatPartidos(j.partidosTotal)
                val bStr = j.bruto?.toString() ?: "-"
                val dStr = if (j.totalDescuentos != 0) "-${j.totalDescuentos}" else "0"
                val nStr = j.neto?.toString() ?: "-"
                append("<tr>")
                append("<td class=\"num muted\">").append(j.id).append("</td>")
                append("<td class=\"nowrap\">").append(escapeHtml(j.fecha)).append("</td>")
                append("<td><span class=\"badge ").append(estadoBadgeClass(j.estado)).append("\">")
                append(escapeHtml(j.estado.name)).append("</span></td>")
                append("<td class=\"num\">").append(escapeHtml(pStr)).append("</td>")
                append("<td class=\"num pos\">").append(escapeHtml(bStr)).append("</td>")
                append("<td class=\"num neg\">").append(escapeHtml(dStr)).append("</td>")
                append("<td class=\"num neto\">").append(escapeHtml(nStr)).append("</td>")
                append("<td class=\"nota\">").append(escapeHtml(j.nota)).append("</td>")
                append("</tr>")
            }
        }

        return """<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8">
<meta http-equiv="Content-Security-Policy" content="$CSP_POLICY">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Reporte de Arbitraje</title>
<style>
  :root { --bg:#f8fafc; --card:#ffffff; --fg:#0f172a; --muted:#64748b; --border:#e2e8f0;
          --green:#15803d; --red:#b91c1c; --blue:#1d4ed8; --amber:#b45309; --cyan:#0e7490; }
  * { box-sizing:border-box; }
  body { margin:0; padding:24px 16px; background:var(--bg); color:var(--fg);
         font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif; line-height:1.45; }
  .wrap { max-width:980px; margin:0 auto; }
  h1 { margin:0 0 4px; font-size:1.5rem; }
  .sub { margin:0 0 20px; color:var(--muted); font-size:.95rem; }
  h2 { margin:24px 0 10px; font-size:1.1rem; }
  .kpis { display:grid; grid-template-columns:repeat(auto-fit,minmax(125px,1fr)); gap:10px; margin-bottom:20px; }
  .kpi { background:var(--card); border:1px solid var(--border); border-radius:10px; padding:12px 14px; }
  .kpi-label { font-size:.78rem; color:var(--muted); text-transform:uppercase; letter-spacing:.03em; }
  .kpi-val { font-size:1.2rem; font-weight:700; margin-top:4px; }
  .kpi-green .kpi-val { color:var(--green); }
  .kpi-red .kpi-val { color:var(--red); }
  .kpi-neto { border-color:#bbf7d0; background:#f0fdf4; }
  .kpi-neto .kpi-val { color:var(--green); }
  section { background:var(--card); border:1px solid var(--border); border-radius:10px;
            padding:14px 16px; margin-bottom:18px; overflow-x:auto; }
  section h2 { margin-top:0; }
  table { width:100%; border-collapse:collapse; font-size:.92rem; }
  th, td { padding:8px 10px; border-bottom:1px solid var(--border); text-align:left; vertical-align:top; }
  th { font-size:.8rem; text-transform:uppercase; letter-spacing:.03em; color:var(--muted); background:#f8fafc; }
  tr:last-child td { border-bottom:none; }
  .num { text-align:right; font-variant-numeric:tabular-nums; white-space:nowrap; }
  .nowrap { white-space:nowrap; }
  .muted { color:var(--muted); }
  .pos { color:var(--green); }
  .neg { color:var(--red); }
  .neto { color:var(--green); font-weight:700; }
  .nota { max-width:340px; word-break:break-word; }
  .badge { display:inline-block; padding:2px 8px; border-radius:999px; font-size:.76rem; font-weight:600; white-space:nowrap; }
  .st-ok { background:#dcfce7; color:var(--green); }
  .st-warn { background:#fef3c7; color:var(--amber); }
  .st-info { background:#dbeafe; color:var(--blue); }
  .st-neutral { background:#cffafe; color:var(--cyan); }
  .st-muted { background:#f1f5f9; color:var(--muted); }
  @media print {
    body { background:#fff; padding:0; }
    section, .kpi { break-inside:avoid; border-color:#cbd5e1; }
  }
</style>
</head>
<body>
<div class="wrap">
  <h1>Reporte de Arbitraje</h1>
  <p class="sub">${escapeHtml(subtitle)}</p>
  <div class="kpis">$cardsHtml</div>
  $mesSection
  $conceptoSection
  <section>
    <h2>Jornadas (${jornadas.size})</h2>
    <table>
      <thead>
        <tr>
          <th class="num">ID</th><th>Fecha</th><th>Estado</th><th class="num">Part</th>
          <th class="num">Bruto</th><th class="num">Desc</th><th class="num">Neto</th><th>Nota</th>
        </tr>
      </thead>
      <tbody>$jornadasRows</tbody>
    </table>
  </section>
</div>
</body>
</html>
"""
    }

    fun escapeHtml(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun estadoBadgeClass(estado: Estado): String = when (estado.colorGroup) {
        EstadoColorGroup.OK -> "st-ok"
        EstadoColorGroup.WARN -> "st-warn"
        EstadoColorGroup.INFO -> "st-info"
        EstadoColorGroup.NEUTRAL -> "st-neutral"
        EstadoColorGroup.MUTED -> "st-muted"
    }
}
