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
