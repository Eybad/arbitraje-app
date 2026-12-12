package dev.eybad.arbitraje.domain

enum class Certeza(val label: String) {
    CONFIRMADO("Confirmado"),
    PROBABLE("Probable"),
    DUDOSO("Dudoso");

    companion object {
        fun fromStorage(raw: String?): Certeza? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.name == normalized }
        }
    }
}
