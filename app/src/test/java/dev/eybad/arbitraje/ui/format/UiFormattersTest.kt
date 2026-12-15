package dev.eybad.arbitraje.ui.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class UiFormattersTest {

    @Test
    fun formatIntAddsThousandsSeparatorsAndUnicodeMinus() {
        assertEquals("0", UiFormatters.formatInt(0))
        assertEquals("200", UiFormatters.formatInt(200))
        assertEquals("1.250", UiFormatters.formatInt(1250))
        assertEquals("1.000.000", UiFormatters.formatInt(1_000_000))
        assertEquals("\u22121.250", UiFormatters.formatInt(-1250))
    }

    @Test
    fun formatMoneyAndDiscountNeverEmitNegativeZero() {
        assertEquals("1.250 Bs", UiFormatters.formatMoney(1250, "Bs"))
        assertEquals("\u221210 Bs", UiFormatters.formatDiscount(10, "Bs"))
        assertEquals("0 Bs", UiFormatters.formatDiscount(0, "Bs"))
        assertEquals("0", UiFormatters.formatDiscountCompact(0))
        assertEquals("\u22121.200", UiFormatters.formatDiscountCompact(1200))
    }

    @Test
    fun formatJornadaDateShowsWeekdayAndOptionalYear() {
        assertEquals(
            "Dom 6 dic",
            UiFormatters.formatJornadaDate("2026-12-06", includeYear = false, referenceYear = 2026),
        )
        assertEquals(
            "Dom 6 dic 2026",
            UiFormatters.formatJornadaDate("2026-12-06", includeYear = false, referenceYear = 2025),
        )
        assertEquals(
            "Domingo 6 dic 2026",
            UiFormatters.formatJornadaDateLong("2026-12-06"),
        )
        assertEquals("6 dic", UiFormatters.formatDayShort("2026-12-06"))
        assertEquals("invalid", UiFormatters.formatJornadaDate("invalid"))
    }

    @Test
    fun formatPeriodHandlesMonthYearAndDay() {
        assertEquals("Dic", UiFormatters.formatPeriodShort("2026-12"))
        assertEquals("Dic 2026", UiFormatters.formatPeriodFull("2026-12"))
        assertEquals("2026", UiFormatters.formatPeriodShort("2026"))
        assertEquals("6", UiFormatters.formatPeriodShort("2026-12-06"))
        assertEquals("Dom 6 dic 2026", UiFormatters.formatPeriodFull("2026-12-06"))
        assertEquals("DOM", UiFormatters.formatWeekdayShort(LocalDate.of(2026, 12, 6)))
        assertEquals("Diciembre 2026", UiFormatters.formatMonthYearLong("2026-12"))
        assertEquals("invalid", UiFormatters.formatMonthYearLong("invalid"))
    }

    @Test
    fun formatDeltaPercentComputesSignedPercentage() {
        assertEquals("+25%", UiFormatters.formatDeltaPercent(250, 200))
        assertEquals("\u221250%", UiFormatters.formatDeltaPercent(100, 200))
        assertEquals("0%", UiFormatters.formatDeltaPercent(200, 200))
        assertNull(UiFormatters.formatDeltaPercent(200, 0))
    }

    @Test
    fun formatBackupTimestampAndFileSize() {
        val millis = Instant.parse("2026-12-12T19:30:00Z").toEpochMilli()
        assertEquals(
            "12 dic 2026 · 19:30",
            UiFormatters.formatBackupTimestamp(millis, ZoneOffset.UTC),
        )
        assertEquals("512 B", UiFormatters.formatFileSize(512))
        assertEquals("80 KB", UiFormatters.formatFileSize(80 * 1024L))
        assertEquals("1.5 MB", UiFormatters.formatFileSize((1.5 * 1024 * 1024).toLong()))
    }
}
