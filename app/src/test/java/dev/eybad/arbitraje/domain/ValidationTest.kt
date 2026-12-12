package dev.eybad.arbitraje.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class ValidationTest {

    @Test
    fun validateIsoDateAcceptsValidAndRejectsInvalidDates() {
        assertEquals(LocalDate.of(2026, 5, 1), Validation.validateIsoDate("2026-05-01"))
        assertThrows(ValidationException::class.java) { Validation.validateIsoDate("2026-02-30") }
        assertThrows(ValidationException::class.java) { Validation.validateIsoDate("01/05/2026") }
        assertThrows(ValidationException::class.java) { Validation.validateIsoDate("2026-5-1") }
    }

    @Test
    fun parsePartidosAcceptsCommaDecimalAndRejectsOutOfRangeOrNonFinite() {
        assertNull(Validation.parsePartidos(""))
        assertNull(Validation.parsePartidos("   "))
        assertEquals(2.5, Validation.parsePartidos("2,5")!!, 1e-9)
        assertEquals(0.0, Validation.parsePartidos("0")!!, 1e-9)
        assertEquals(30.0, Validation.parsePartidos("30")!!, 1e-9)

        assertThrows(ValidationException::class.java) { Validation.parsePartidos("-1") }
        assertThrows(ValidationException::class.java) { Validation.parsePartidos("30.1") }
        assertThrows(ValidationException::class.java) { Validation.validatePartidos(Double.NaN) }
        assertThrows(ValidationException::class.java) { Validation.validatePartidos(Double.POSITIVE_INFINITY) }
    }

    @Test
    fun validateMontoEnforcesBoundsAndNullability() {
        assertNull(Validation.validateMonto(null, allowNull = true))
        assertEquals(0, Validation.validateMonto(0, allowNull = false))
        assertEquals(Validation.MAX_MONTO_BS, Validation.validateMonto(Validation.MAX_MONTO_BS, allowNull = false))

        assertThrows(ValidationException::class.java) { Validation.validateMonto(null, allowNull = false) }
        assertThrows(ValidationException::class.java) { Validation.validateMonto(-1, allowNull = false) }
        assertThrows(ValidationException::class.java) { Validation.validateMonto(Validation.MAX_MONTO_BS + 1, allowNull = false) }
    }

    @Test
    fun validateJornadaDraftRejectsBrutoOrDescuentosForNonArbitrado() {
        assertThrows(ValidationException::class.java) {
            Validation.validateJornadaDraft(
                JornadaDraft(
                    fecha = "2026-05-01",
                    estado = Estado.LLUVIA,
                    bruto = 100,
                ),
            )
        }
        assertThrows(ValidationException::class.java) {
            Validation.validateJornadaDraft(
                JornadaDraft(
                    fecha = "2026-05-01",
                    estado = Estado.DESCANSO,
                    descuentos = listOf(DescuentoDraft(conceptoId = 1L, monto = 10)),
                ),
            )
        }
    }

    @Test
    fun validateJornadaDraftRejectsDuplicateConceptos() {
        assertThrows(ValidationException::class.java) {
            Validation.validateJornadaDraft(
                JornadaDraft(
                    fecha = "2026-05-01",
                    estado = Estado.ARBITRADO,
                    bruto = 200,
                    descuentos = listOf(
                        DescuentoDraft(conceptoId = 1L, monto = 10),
                        DescuentoDraft(conceptoId = 1L, monto = 5),
                    ),
                ),
            )
        }
    }

    @Test
    fun sanitizeFilePrefixRejectsPathTraversalAndCleansCharacters() {
        assertEquals("mayo_2026", Validation.sanitizeFilePrefix("  mayo 2026! "))
        assertEquals("arbitraje_2026-05", Validation.sanitizeFilePrefix("arbitraje_2026-05"))

        assertThrows(ValidationException::class.java) { Validation.sanitizeFilePrefix("../secret") }
        assertThrows(ValidationException::class.java) { Validation.sanitizeFilePrefix("a/b") }
        assertThrows(ValidationException::class.java) { Validation.sanitizeFilePrefix("a\\b") }
        assertThrows(ValidationException::class.java) { Validation.sanitizeFilePrefix("___") }
    }

    @Test
    fun escapeSqlLikeEscapesWildcardsAndBackslash() {
        assertEquals("100\\%\\_\\\\test", Validation.escapeSqlLike("100%_\\test"))
    }
}
