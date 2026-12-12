package dev.eybad.arbitraje.domain

enum class EstadoColorGroup {
    OK,
    WARN,
    INFO,
    NEUTRAL,
    MUTED,
}

enum class Estado(
    val label: String,
    val colorGroup: EstadoColorGroup,
) {
    ARBITRADO("Arbitrado", EstadoColorGroup.OK),
    NO_DESIGNADO("No designado", EstadoColorGroup.WARN),
    NO_HUBO("No hubo", EstadoColorGroup.INFO),
    LLUVIA("Lluvia", EstadoColorGroup.INFO),
    ELECCIONES("Elecciones", EstadoColorGroup.NEUTRAL),
    VIAJE("Viaje", EstadoColorGroup.NEUTRAL),
    DESCANSO("Descanso", EstadoColorGroup.NEUTRAL),
    RECHAZADO("Rechazado", EstadoColorGroup.WARN),
    SIN_DATOS("Sin datos", EstadoColorGroup.MUTED),
    OTRO("Otro", EstadoColorGroup.MUTED),
    FERIADO("Feriado", EstadoColorGroup.INFO);

    companion object {
        fun fromStorage(raw: String?): Estado? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.name == normalized }
        }
    }
}
