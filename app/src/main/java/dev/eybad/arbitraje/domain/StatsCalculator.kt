package dev.eybad.arbitraje.domain

import kotlin.math.roundToInt

object StatsCalculator {

    fun compute(jornadas: List<Jornada>, topLimit: Int = 5): StatsSnapshot {
        val valid = filterValidMonetary(jornadas)
        return StatsSnapshot(
            resumen = summarize(valid),
            porMes = byMonth(valid),
            porAnio = byYear(valid),
            descuentosPorConcepto = discountsByConcept(valid),
            mejoresJornadas = topJornadas(valid, topLimit),
            conteoPorEstado = countByEstado(jornadas),
        )
    }

    fun filterValidMonetary(jornadas: List<Jornada>): List<Jornada> =
        jornadas.filter { it.estado == Estado.ARBITRADO && it.bruto != null }

    fun summarize(validJornadas: List<Jornada>): StatsSummary {
        var count = 0
        var partidosSum = 0.0
        var hasPartidos = false
        var brutoSum = 0
        var descuentosSum = 0
        var netoConPartidosSum = 0

        for (j in validJornadas) {
            val b = j.bruto ?: continue
            count++
            val d = j.totalDescuentos
            brutoSum += b
            descuentosSum += d
            val p = j.partidosTotal
            if (p != null) {
                hasPartidos = true
                partidosSum += p
                netoConPartidosSum += (b - d)
            }
        }

        val netoSum = brutoSum - descuentosSum
        val partidos = if (hasPartidos) partidosSum else null
        val promJornada = if (count > 0) (netoSum.toDouble() / count).roundToInt() else null
        val promPartido = if (partidos != null && partidos > 0.0) {
            (netoConPartidosSum.toDouble() / partidos).roundToInt()
        } else {
            null
        }

        return StatsSummary(
            jornadas = count,
            partidos = partidos,
            bruto = brutoSum,
            descuentos = descuentosSum,
            neto = netoSum,
            netoConPartidos = netoConPartidosSum,
            promedioPorJornada = promJornada,
            promedioPorPartido = promPartido,
        )
    }

    fun byDay(validJornadas: List<Jornada>): List<PeriodStats> =
        groupByPeriod(validJornadas) { it.fecha }

    fun byMonth(validJornadas: List<Jornada>): List<PeriodStats> =
        groupByPeriod(validJornadas) { it.fecha.take(7) }

    fun byYear(validJornadas: List<Jornada>): List<PeriodStats> =
        groupByPeriod(validJornadas) { it.fecha.take(4) }

    private fun groupByPeriod(
        validJornadas: List<Jornada>,
        periodSelector: (Jornada) -> String,
    ): List<PeriodStats> {
        return validJornadas
            .groupBy(periodSelector)
            .toSortedMap()
            .map { (periodo, items) ->
                val summary = summarize(items)
                PeriodStats(
                    periodo = periodo,
                    jornadas = summary.jornadas,
                    partidos = summary.partidos,
                    bruto = summary.bruto,
                    descuentos = summary.descuentos,
                    neto = summary.neto,
                )
            }
    }

    fun discountsByConcept(validJornadas: List<Jornada>): List<ConceptoTotal> {
        val counts = HashMap<String, Int>()
        val totals = HashMap<String, Int>()
        for (j in validJornadas) {
            for (d in j.descuentos) {
                if (d.monto > 0) {
                    counts[d.conceptoNombre] = (counts[d.conceptoNombre] ?: 0) + 1
                    totals[d.conceptoNombre] = (totals[d.conceptoNombre] ?: 0) + d.monto
                }
            }
        }
        return totals.entries
            .map { (concepto, total) ->
                ConceptoTotal(
                    concepto = concepto,
                    veces = counts[concepto] ?: 0,
                    total = total,
                )
            }
            .sortedWith(compareByDescending<ConceptoTotal> { it.total }.thenBy { it.concepto })
    }

    fun topJornadas(validJornadas: List<Jornada>, limit: Int = 5): List<Jornada> {
        if (limit <= 0) return emptyList()
        return validJornadas
            .sortedWith(
                compareByDescending<Jornada> { it.neto ?: Int.MIN_VALUE }
                    .thenBy { it.fecha }
                    .thenBy { it.id },
            )
            .take(limit)
    }

    fun countByEstado(allJornadas: List<Jornada>): List<EstadoCount> {
        return allJornadas
            .groupingBy { it.estado }
            .eachCount()
            .entries
            .map { (estado, cantidad) -> EstadoCount(estado = estado, cantidad = cantidad) }
            .sortedWith(compareByDescending<EstadoCount> { it.cantidad }.thenBy { it.estado.name })
    }
}
