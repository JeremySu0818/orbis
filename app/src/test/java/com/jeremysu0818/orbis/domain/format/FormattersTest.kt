package com.jeremysu0818.orbis.domain.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class FormattersTest {

    private val tw = L10nFormatters(Locale.TAIWAN)
    private val ja = L10nFormatters(Locale.JAPAN)
    private val ko = L10nFormatters(Locale.KOREA)
    private val en = L10nFormatters(Locale.US)

    @Test
    fun mediumDatePerLocale() {
        val date = LocalDate.of(2026, 12, 5)
        assertTrue("en: ${en.mediumDate.format(date)}", en.mediumDate.format(date).contains("2026"))
        assertTrue("en month name", en.mediumDate.format(date).contains("Dec"))
        val twOut = tw.mediumDate.format(date)
        assertTrue("zh-TW: $twOut", twOut.contains("2026") && twOut.contains("12") && twOut.contains("5"))
        val jaOut = ja.mediumDate.format(date)
        assertTrue("ja: $jaOut", jaOut.contains("2026") && jaOut.contains("12"))
        val koOut = ko.mediumDate.format(date)
        assertTrue("ko: $koOut", koOut.contains("2026") && koOut.contains("12"))
    }

    @Test
    fun monthYearPerLocale() {
        val ym = YearMonth.of(2026, 12)
        assertEquals("Dec 2026", en.formatMonthYear(ym))
        assertEquals("2026年12月", tw.formatMonthYear(ym))
        assertEquals("2026年12月", ja.formatMonthYear(ym))
        assertEquals("2026년 12월", ko.formatMonthYear(ym))
    }

    @Test
    fun weekdayNamesLocalized() {
        val monday = java.time.DayOfWeek.MONDAY
        assertEquals("Monday", en.weekdayName(monday))
        assertEquals("星期一", tw.weekdayName(monday))
        assertEquals("月曜日", ja.weekdayName(monday))
        assertEquals("월요일", ko.weekdayName(monday))
    }

    @Test
    fun dayUtilConversions() {
        val epochDay = LocalDate.of(2026, 3, 15).toEpochDay()
        assertEquals(LocalDate.of(2026, 3, 15), DayUtil.ofEpochDay(epochDay))
        assertEquals(YearMonth.of(2026, 3), DayUtil.yearMonthOf(epochDay))
        assertEquals(LocalDate.of(2026, 3, 1).toEpochDay(), DayUtil.startOfMonth(YearMonth.of(2026, 3)))
        assertEquals(LocalDate.of(2026, 3, 31).toEpochDay(), DayUtil.endOfMonth(YearMonth.of(2026, 3)))
        // 2026-03-15 is a Sunday; ISO week starts Monday 2026-03-09.
        assertEquals(LocalDate.of(2026, 3, 9).toEpochDay(), DayUtil.startOfWeek(epochDay))
        assertEquals(LocalDate.of(2026, 3, 15).toEpochDay(), DayUtil.endOfWeek(epochDay))
    }

    @Test
    fun isoDateRoundTrip() {
        val d = LocalDate.of(2026, 12, 5)
        assertEquals("2026-12-05", DayUtil.formatIsoDate(d.toEpochDay()))
        assertEquals(d.toEpochDay(), DayUtil.parseIsoDate("2026-12-05"))
        assertEquals(d.toEpochDay(), DayUtil.parseIsoDate("2026/12/05"))
        assertEquals(null, DayUtil.parseIsoDate("yesterday"))
    }

    @Test
    fun integerAndPercentLocalized() {
        assertEquals("1,234", en.integer(1234))
        assertNotNull(tw.integer(1234))
        assertTrue(en.percent(0.5).contains("50"))
        assertTrue(tw.percent(0.5).contains("50"))
    }

    @Test
    fun currencyDelegatesToMoney() {
        val out = en.currency(123_456L, "USD")
        assertEquals("$1,234.56", out)
        assertTrue(tw.currency(123_456L, "TWD").contains("1,234.56"))
    }

    @Test
    fun compactCurrencyUsesLocaleNumberingAndCurrency() {
        // 1,600,000 minor units of TWD (2 decimals) = NT$16,000 -> "1.6萬".
        val twd = tw.compactCurrency(1_600_000L, "TWD")
        assertTrue("zh-TW: $twd", twd.contains("1.6") && twd.contains("萬"))
        // 160,000,000 minor units of USD = $1,600,000 -> "$1.6M".
        val usd = en.compactCurrency(160_000_000L, "USD")
        assertTrue("en: $usd", usd.contains("$") && usd.contains("1.6") && usd.contains("M"))
        // JPY/KRW have no minor digits, so 16,000,000 units compacts natively.
        assertTrue("ja: ${ja.compactCurrency(16_000_000L, "JPY")}",
            ja.compactCurrency(16_000_000L, "JPY").contains("万"))
        assertTrue("ko: ${ko.compactCurrency(16_000_000L, "KRW")}",
            ko.compactCurrency(16_000_000L, "KRW").contains("만"))
        assertEquals("\$0", en.compactCurrency(0L, "USD"))
        // Sub-unit ticks keep the currency's precision instead of collapsing
        // to a duplicate "$0".
        assertEquals("\$0.02", en.compactCurrency(2L, "USD"))
        assertEquals("\$1.5", en.compactCurrency(150L, "USD"))
    }

    @Test
    fun dayOfMonthAndNarrowWeekday() {
        val epochDay = LocalDate.of(2026, 3, 15).toEpochDay() // Sunday
        assertEquals("15", en.formatDayOfMonth(epochDay))
        assertEquals("5", en.formatDayOfMonth(LocalDate.of(2026, 3, 5).toEpochDay()))
        // Narrow weekday: en "S" for Sunday; ja/ko/zh have distinct narrow forms.
        assertNotNull(en.formatWeekdayNarrow(epochDay))
        assertNotNull(ja.formatWeekdayNarrow(epochDay))
    }
}
