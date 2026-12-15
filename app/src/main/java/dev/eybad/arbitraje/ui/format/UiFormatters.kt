package dev.eybad.arbitraje.ui.format

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object UiFormatters {

    private const val MINUS_SIGN = "\u2212"

    private val MONTH_SHORT_LOWER = listOf(
        "ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic",
    )

    private val MONTH_SHORT_TITLE = listOf(
        "Ene", "Feb", "Mar", "Abr", "May", "Jun",
        "Jul", "Ago", "Sep", "Oct", "Nov", "Dic",
    )

    private val MONTH_LONG_TITLE = listOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre",
    )

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun formatInt(value: Int): String {
        val negative = value < 0
        val digits = abs(value.toLong()).toString()
        val grouped = buildString(digits.length + digits.length / 3) {
            val len = digits.length
            for (i in 0 until len) {
                if (i > 0 && (len - i) % 3 == 0) {
                    append('.')
                }
                append(digits[i])
            }
        }
        return if (negative) "$MINUS_SIGN$grouped" else grouped
    }

    fun formatMoney(amount: Int, currencySymbol: String): String =
        "${formatInt(amount)} $currencySymbol"

    fun formatDiscount(amount: Int, currencySymbol: String): String =
        if (amount > 0) {
            "$MINUS_SIGN${formatInt(amount)} $currencySymbol"
        } else {
            "0 $currencySymbol"
        }

    fun formatDiscountCompact(amount: Int): String =
        if (amount > 0) "$MINUS_SIGN${formatInt(amount)}" else "0"

    fun formatDeltaPercent(current: Int, baseline: Int): String? {
        if (baseline <= 0) return null
        val pct = (((current - baseline).toDouble() / baseline.toDouble()) * 100.0).roundToInt()
        return when {
            pct > 0 -> "+$pct%"
            pct < 0 -> "$MINUS_SIGN${abs(pct)}%"
            else -> "0%"
        }
    }

    fun formatJornadaDate(
        isoDate: String,
        includeYear: Boolean = false,
        referenceYear: Int? = null,
    ): String {
        val date = parseIsoDateOrNull(isoDate) ?: return isoDate
        val dayShort = dayOfWeekShort(date.dayOfWeek)
        val monthShort = MONTH_SHORT_LOWER[date.monthValue - 1]
        val showYear = includeYear || (referenceYear != null && date.year != referenceYear)
        return if (showYear) {
            "$dayShort ${date.dayOfMonth} $monthShort ${date.year}"
        } else {
            "$dayShort ${date.dayOfMonth} $monthShort"
        }
    }

    fun formatJornadaDateLong(isoDate: String): String {
        val date = parseIsoDateOrNull(isoDate) ?: return isoDate
        val dayLong = dayOfWeekLong(date.dayOfWeek)
        val monthShort = MONTH_SHORT_LOWER[date.monthValue - 1]
        return "$dayLong ${date.dayOfMonth} $monthShort ${date.year}"
    }

    fun formatDayShort(isoDate: String): String {
        val date = parseIsoDateOrNull(isoDate) ?: return isoDate
        val monthShort = MONTH_SHORT_LOWER[date.monthValue - 1]
        return "${date.dayOfMonth} $monthShort"
    }

    fun formatWeekdayShort(date: LocalDate): String =
        dayOfWeekShort(date.dayOfWeek).uppercase(Locale.ROOT)

    fun formatMonthYearLong(yearMonth: String): String {
        if (yearMonth.length == 7 && yearMonth[4] == '-') {
            val year = yearMonth.substring(0, 4)
            val month = yearMonth.substring(5).toIntOrNull()
            if (month != null && month in 1..12) {
                return "${MONTH_LONG_TITLE[month - 1]} $year"
            }
        }
        return yearMonth
    }

    fun formatPeriodShort(periodo: String): String {
        if (periodo.length == 7 && periodo[4] == '-') {
            val month = periodo.substring(5).toIntOrNull()
            if (month != null && month in 1..12) {
                return MONTH_SHORT_TITLE[month - 1]
            }
        }
        if (periodo.length == 10 && periodo[4] == '-' && periodo[7] == '-') {
            val date = parseIsoDateOrNull(periodo)
            if (date != null) {
                return date.dayOfMonth.toString()
            }
        }
        return periodo
    }

    fun formatPeriodFull(periodo: String): String {
        if (periodo.length == 7 && periodo[4] == '-') {
            val year = periodo.substring(0, 4)
            val month = periodo.substring(5).toIntOrNull()
            if (month != null && month in 1..12) {
                return "${MONTH_SHORT_TITLE[month - 1]} $year"
            }
        }
        if (periodo.length == 10 && periodo[4] == '-' && periodo[7] == '-') {
            return formatJornadaDate(periodo, includeYear = true)
        }
        return periodo
    }

    fun formatBackupTimestamp(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(zoneId)
        val monthShort = MONTH_SHORT_LOWER[zdt.monthValue - 1]
        return "${zdt.dayOfMonth} $monthShort ${zdt.year} · ${TIME_FORMATTER.format(zdt)}"
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1)} KB"
        else -> String.format(Locale.ROOT, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }

    private fun parseIsoDateOrNull(raw: String): LocalDate? = try {
        LocalDate.parse(raw.trim())
    } catch (_: DateTimeParseException) {
        null
    }

    private fun dayOfWeekShort(dow: DayOfWeek): String = when (dow) {
        DayOfWeek.MONDAY -> "Lun"
        DayOfWeek.TUESDAY -> "Mar"
        DayOfWeek.WEDNESDAY -> "Mié"
        DayOfWeek.THURSDAY -> "Jue"
        DayOfWeek.FRIDAY -> "Vie"
        DayOfWeek.SATURDAY -> "Sáb"
        DayOfWeek.SUNDAY -> "Dom"
    }

    private fun dayOfWeekLong(dow: DayOfWeek): String = when (dow) {
        DayOfWeek.MONDAY -> "Lunes"
        DayOfWeek.TUESDAY -> "Martes"
        DayOfWeek.WEDNESDAY -> "Miércoles"
        DayOfWeek.THURSDAY -> "Jueves"
        DayOfWeek.FRIDAY -> "Viernes"
        DayOfWeek.SATURDAY -> "Sábado"
        DayOfWeek.SUNDAY -> "Domingo"
    }
}
