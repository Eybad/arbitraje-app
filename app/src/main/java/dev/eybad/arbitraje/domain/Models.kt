package dev.eybad.arbitraje.domain

data class ConceptoDescuento(
    val id: Long,
    val nombre: String,
    val activo: Boolean,
    val defaultMonto: Int,
    val orden: Int?,
    val aliases: String?,
)

data class DescuentoItem(
    val id: Long = 0L,
    val jornadaId: Long = 0L,
    val conceptoId: Long,
    val conceptoNombre: String,
    val monto: Int,
    val nota: String? = null,
)

data class DescuentoDraft(
    val conceptoId: Long,
    val monto: Int,
    val nota: String? = null,
)

data class Jornada(
    val id: Long,
    val fecha: String,
    val estado: Estado,
    val partidosTotal: Double?,
    val rolesDetalle: String?,
    val bruto: Int?,
    val certeza: Certeza,
    val nota: String?,
    val createdAt: String,
    val updatedAt: String,
    val descuentos: List<DescuentoItem> = emptyList(),
) {
    val totalDescuentos: Int
        get() = descuentos.sumOf { it.monto }

    val neto: Int?
        get() = bruto?.let { it - totalDescuentos }
}

data class JornadaDraft(
    val fecha: String,
    val estado: Estado,
    val partidosTotal: Double? = null,
    val rolesDetalle: String? = null,
    val bruto: Int? = null,
    val certeza: Certeza = Certeza.CONFIRMADO,
    val nota: String? = null,
    val descuentos: List<DescuentoDraft> = emptyList(),
)

data class JornadaFilter(
    val fechaDesde: String? = null,
    val fechaHasta: String? = null,
    val estado: Estado? = null,
    val textoNota: String? = null,
) {
    val isEmpty: Boolean
        get() = fechaDesde.isNullOrBlank() &&
            fechaHasta.isNullOrBlank() &&
            estado == null &&
            textoNota.isNullOrBlank()
}

data class StatsSummary(
    val jornadas: Int,
    val partidos: Double?,
    val bruto: Int,
    val descuentos: Int,
    val neto: Int,
    val netoConPartidos: Int,
    val promedioPorJornada: Int?,
    val promedioPorPartido: Int?,
)

data class PeriodStats(
    val periodo: String,
    val jornadas: Int,
    val partidos: Double?,
    val bruto: Int,
    val descuentos: Int,
    val neto: Int,
)

data class ConceptoTotal(
    val concepto: String,
    val veces: Int,
    val total: Int,
)

data class EstadoCount(
    val estado: Estado,
    val cantidad: Int,
)

data class StatsSnapshot(
    val resumen: StatsSummary,
    val porMes: List<PeriodStats>,
    val porAnio: List<PeriodStats>,
    val descuentosPorConcepto: List<ConceptoTotal>,
    val mejoresJornadas: List<Jornada>,
    val conteoPorEstado: List<EstadoCount>,
)
