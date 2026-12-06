package com.jeremysu0818.orbis.domain.format

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Locale-aware date/number formatting built strictly from java.time /
 * java.text CLDR data, so zh-TW, ja, ko and en all render natively.
 */
class L10nFormatters(val locale: Locale) {

    val shortDate: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)

    val mediumDate: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

    val longDate: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)

    /** e.g. en "Dec 2026", ja "2026年12月", zh-TW "2026年12月", ko "2026년 12월". */
    val monthYear: DateTimeFormatter = localizedMonthYear("MMM y", locale)

    val fullMonthYear: DateTimeFormatter = localizedMonthYear("MMMM y", locale)

    private val dayNumberOnly: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d", locale)

    private val weekdayOnly: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEEE", locale)

    fun formatDayOfMonth(epochDay: Long): String =
        dayNumberOnly.format(LocalDate.ofEpochDay(epochDay))

    fun formatWeekdayNarrow(epochDay: Long): String =
        weekdayOnly.format(LocalDate.ofEpochDay(epochDay))

    fun formatMonthYear(yearMonth: YearMonth): String =
        monthYear.format(LocalDate.of(yearMonth.year, yearMonth.monthValue, 1))

    fun weekdayName(day: DayOfWeek, style: TextStyle = TextStyle.FULL): String =
        day.getDisplayName(style, locale)

    fun integer(value: Long): String =
        java.text.NumberFormat.getIntegerInstance(locale).format(value)

    fun decimal(value: Number): String =
        java.text.NumberFormat.getNumberInstance(locale).format(value)

    fun percent(fraction: Number): String =
        java.text.NumberFormat.getPercentInstance(locale).format(fraction)

    fun currency(minor: Long, currencyCode: String, showSymbol: Boolean = true): String =
        Money.format(minor, currencyCode, locale, showSymbol)

    /**
     * Compact currency amount for chart axes, e.g. "$1.6M" (en), "1.6萬"
     * (zh-TW), "1600万" (ja) or "1600만" (ko). Uses the active locale's
     * compact notation, number grouping and currency symbol position, plus
     * the currency's minor-unit exponent. Pure JVM so it is unit-testable
     * (NumberFormat's compact API is only available from API 30).
     */
    fun compactCurrency(minor: Long, currencyCode: String): String {
        val exponent = Money.exponentFor(currencyCode)
        val major = Money.toBigDecimal(minor, exponent).toDouble()
        val currency = java.util.Currency.getInstance(currencyCode)
        val currencyFormat = java.text.NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
        }
        val prefix = (currencyFormat as? java.text.DecimalFormat)?.positivePrefix
            ?: currency.getSymbol(locale)
        val suffix = (currencyFormat as? java.text.DecimalFormat)?.positiveSuffix.orEmpty()
        return prefix + compactNumber(major, exponent) + suffix
    }

    /** Locale-native compact notation (萬/万/億/억/K/M) for an axis value. */
    private fun compactNumber(value: Double, exponent: Int): String {
        val units: List<Pair<Double, String>> = when (locale.language) {
            "zh" -> if (locale.country in setOf("TW", "HK", "MO")) {
                listOf(1e8 to "億", 1e4 to "萬")
            } else {
                listOf(1e8 to "亿", 1e4 to "万")
            }
            "ja" -> listOf(1e8 to "億", 1e4 to "万")
            "ko" -> listOf(1e12 to "조", 1e8 to "억", 1e4 to "만")
            else -> listOf(1e12 to "T", 1e9 to "B", 1e6 to "M", 1e3 to "K")
        }
        val unit = units.firstOrNull { kotlin.math.abs(value) >= it.first }
        val scaled = if (unit == null) value else value / unit.first
        val number = java.text.NumberFormat.getNumberInstance(locale).apply {
            // With a compact unit one decimal keeps labels short while
            // distinguishing ticks. Without one, keep the currency's own
            // precision so sub-unit ticks (e.g. "$0.02") stay truthful.
            maximumFractionDigits = if (unit != null) {
                if (kotlin.math.abs(scaled) < 100) 1 else 0
            } else {
                exponent
            }
            minimumFractionDigits = 0
        }
        return number.format(scaled) + (unit?.second ?: "")
    }
}

/**
 * East-Asian locales put the year before the month and use native era
 * characters ("2026年12月", "2026년 12월"); most other locales put the
 * month first ("Dec 2026").
 */
private fun localizedMonthYear(monthFirstPattern: String, locale: Locale): DateTimeFormatter {
    val pattern = when (monthFirstPattern) {
        "MMM y" -> when (locale.language) {
            "zh", "ja" -> "y年MMM"
            "ko" -> "y년 MMM"
            else -> "MMM y"
        }
        "MMMM y" -> when (locale.language) {
            "zh", "ja" -> "y年MMMM"
            "ko" -> "y년 MMMM"
            else -> "MMMM y"
        }
        else -> monthFirstPattern
    }
    return DateTimeFormatter.ofPattern(pattern, locale)
}

/** Epoch-day helpers (timezone independent). */
object DayUtil {

    fun today(): Long = LocalDate.now().toEpochDay()

    fun ofEpochDay(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    fun yearMonthOf(epochDay: Long): YearMonth = YearMonth.from(LocalDate.ofEpochDay(epochDay))

    fun startOfMonth(yearMonth: YearMonth): Long = yearMonth.atDay(1).toEpochDay()

    fun endOfMonth(yearMonth: YearMonth): Long = yearMonth.atEndOfMonth().toEpochDay()

    /** ISO week (Monday start) containing the given epoch day. */
    fun startOfWeek(epochDay: Long): Long {
        val date = LocalDate.ofEpochDay(epochDay)
        return date.minusDays((date.dayOfWeek.value - 1).toLong()).toEpochDay()
    }

    fun endOfWeek(epochDay: Long): Long = startOfWeek(epochDay) + 6

    /** ISO-8601 date used for CSV interchange. */
    fun parseIsoDate(text: String): Long? = try {
        LocalDate.parse(text.trim()).toEpochDay()
    } catch (e: Exception) {
        try {
            val slash = DateTimeFormatter.ofPattern("yyyy/MM/dd")
            LocalDate.parse(text.trim(), slash).toEpochDay()
        } catch (e2: Exception) {
            null
        }
    }

    fun formatIsoDate(epochDay: Long): String =
        DateTimeFormatter.ISO_LOCAL_DATE.format(LocalDate.ofEpochDay(epochDay))
}
