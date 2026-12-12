package dev.eybad.arbitraje.domain

data class SeedConcepto(
    val orden: Int,
    val nombre: String,
    val defaultMonto: Int,
    val aliases: String,
)

object ConceptosSeed {
    val items: List<SeedConcepto> = listOf(
        SeedConcepto(1, "Asesoría", 10, "a,asesor,asesoria"),
        SeedConcepto(2, "Caja", 0, "c"),
        SeedConcepto(3, "Polera", 0, "pol,polera"),
        SeedConcepto(4, "Fondo", 0, "f"),
        SeedConcepto(5, "Multa", 0, ""),
        SeedConcepto(6, "Soda", 0, "soda"),
        SeedConcepto(7, "Rifa", 0, "rifa"),
        SeedConcepto(8, "Aporte", 0, "aporte"),
        SeedConcepto(9, "Cena", 0, "cena"),
        SeedConcepto(10, "Preste", 0, "pres,preste"),
        SeedConcepto(11, "Ali", 0, "ali"),
        SeedConcepto(12, "Rider", 0, "rider,perdida rider"),
        SeedConcepto(13, "Reemplazo", 0, "rplzo,reemplazo"),
        SeedConcepto(14, "1ro M", 0, "1ro m"),
        SeedConcepto(15, "Otros", 0, "otros"),
        SeedConcepto(16, "Deuda", 0, "deuda"),
    )
}
